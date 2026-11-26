# ADR-22: Dữ liệu xuyên phân hệ: chép lúc xảy ra hoặc mang theo sự kiện

- **Ngày:** 2026-11-26
- **Trạng thái:** Đã chốt (theo Đ-07, Đ-24)
- **Thay thế:** bảng "được gọi trực tiếp" của tab 1 bản gốc; câu "nơi nhận cần thêm thì gọi API của phân hệ phát" ở tab 4 (thêm điều kiện)
- **Liên quan:** ADR-01, ADR-04, ADR-08, ADR-13 · Đ-07, Đ-08, Đ-14, Đ-24 · tab 1, tab 4

## Bối cảnh

- Rà chéo từng luồng với bảng phụ thuộc ở tab 1 tìm ra 8 chỗ một phân hệ phải lấy dữ liệu của phân hệ mà nó không được gọi (Đ-24). Ví dụ:
  - `execution` kiểm bằng chứng theo yêu cầu của khách, mà yêu cầu nằm ở `masterdata`;
  - `settlement` dựng dòng bảng kê từ dữ liệu của `order`, `dispatch`, `execution`;
  - `execution` cần quãng đường đo ở `tracking`.
- Viết đúng như tài liệu cũ thì `ApplicationModules.verify()` làm build lỗi. "Lách" bằng JOIN sang bảng khác thì vi phạm quy tắc ở tab 3.
- Tab 4 bản gốc ghi "sự kiện mang ít dữ liệu; nơi nhận cần thêm thì gọi API của phân hệ phát". Câu này không làm được khi nơi nhận không được gọi phân hệ phát.

## Quyết định

**Bảng phụ thuộc** ở tab 1 (bản đã sửa theo Đ-24) là nguồn duy nhất cho câu hỏi "phân hệ nào được gọi phân hệ nào":
- `settings` là phân hệ nền: mọi phân hệ được gọi `SettingsApi` để đọc.
- `fleet` được đọc `identity`.
- Chỉ có các chiều gọi ghi trong bảng; thêm chiều mới là thay đổi kiến trúc, cần ADR.

Khi phân hệ A cần dữ liệu của phân hệ B mà A không được gọi B, dùng một trong ba cách theo thứ tự ưu tiên:

1. **Chép lúc xảy ra.** Phân hệ được phép đọc B chép dữ liệu vào bản ghi của mình tại thời điểm nghiệp vụ, rồi A đọc bản ghi đó qua API được phép.
   - `dispatch` chép yêu cầu bằng chứng của khách vào từng `StopTask` lúc gửi chuyến.
   - `order` chép `paperwork_return_required` vào đơn lúc tạo.
   - Hệ quả nghiệp vụ có chủ đích: khách đổi yêu cầu sau đó thì bản ghi cũ vẫn theo yêu cầu cũ.
2. **Mang theo sự kiện (event-carried state transfer).** B phát sự kiện mang đủ dữ liệu A cần.
   - Áp dụng cho mọi sự kiện mà `settlement` nhận (Đ-07).
   - Áp dụng cho các sự kiện giữa `execution`, `tracking`, `identity`: `TripCompleted` có mốc từng điểm, `TripDistanceMeasured`, `PhoneLocationsRecorded`, `ConsentGranted`/`ConsentWithdrawn`.
3. **Đảo chiều trách nhiệm.** Đặt việc ở đúng phân hệ chủ dữ liệu, rồi phát sự kiện cho nơi cần.
   - Leo thang SOS nằm ở `dispatch` (chủ `work_items`) và phát `SosEscalated`.
   - `tracking` phát `VehiclePositionStale` để `dispatch` tạo việc cần xử lý.
   - Nhập bù thuộc lớp web của `execution`.

**Sự kiện mang dữ liệu:**
- Có thêm trường `schemaVersion`.
- Thêm trường mới thì tăng `schemaVersion` và giữ nơi nhận đọc được bản cũ.
- Nơi nhận giữ bản sao của riêng mình (bảng tra cứu đồng ý, dòng bảng kê), cập nhật idempotent; nếu sự kiện có `revision` thì bỏ qua bản cũ hơn (Đ-08).

**Giao diện ghép, không ghép ở máy chủ:** khi một màn hình cần dữ liệu của hai phân hệ ngang hàng, giao diện gọi hai API rồi ghép theo ID. Ví dụ `/fleet-map` và `/dispatch-board` ghép theo `vehicleId`.

## Phương án đã xem xét

- **Thêm chiều gọi cho từng chỗ cần:** ít mã nhất. Nhưng sinh vòng phụ thuộc (`execution` ↔ `tracking`, `dispatch` ↔ `execution`); `settlement` gọi ngược lại làm bảng kê phụ thuộc dữ liệu sống, trái ADR-13.
- **View đọc chung xuyên schema:** nhanh. Nhưng phá ranh giới phân hệ trong cơ sở dữ liệu (ADR-03); tách phân hệ sau này vướng.
- **Sự kiện chỉ mang ID, nơi nhận gọi lại API:** sự kiện gọn. Nhưng không làm được khi nơi nhận không được gọi; và dữ liệu đọc lúc xử lý có thể đã khác lúc xảy ra.

## Hệ quả

- Một số dữ liệu bị lặp có chủ đích (yêu cầu bằng chứng trên `StopTask`, dòng bảng kê, bảng tra cứu đồng ý). Nơi chép phải ghi rõ "chép lúc nào".
- Sự kiện mang dữ liệu là hợp đồng giữa phân hệ: đổi cấu trúc phải có kiểm thử cho cả bản cũ lẫn bản mới.
- Rà soát tài liệu và mã phải đối chiếu **từng luồng** với bảng phụ thuộc, không chỉ đọc câu chữ.
- `ApplicationModules.verify()` là chốt chặn cuối cùng trong build.

## Xem lại khi

- Một phân hệ được tách thành dịch vụ riêng: sự kiện mang dữ liệu chuyển sang SQS mà không đổi nội dung.
- Số chỗ phải chép dữ liệu tăng nhanh. Đó là dấu hiệu ranh giới phân hệ đặt sai; xem lại bảng phụ thuộc.

## Lịch sử

- 2026-11-26: tạo, ghi lại quyết định ở Đ-07 và Đ-24 vốn chỉ có trong file đính chính.
- 2026-11-27: thêm `driver_user_id` chép vào chuyến (Đ-27) theo quy tắc "chép lúc xảy ra"; sự kiện mang dữ liệu đặt trong `shared.events` (ADR-24).
