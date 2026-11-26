# ADR-24: Sự kiện giữa phân hệ đặt trong `shared.events`, để phụ thuộc giữa phân hệ không thành vòng

- **Ngày:** 2026-11-27
- **Trạng thái:** Đã chốt
- **Thay thế:** một phần **ADR-01** (package `events/` công khai trong từng phân hệ); câu "sự kiện là record trong `events/` của phân hệ phát" ở ADR-04 và tab 4
- **Liên quan:** ADR-01, ADR-04, ADR-22 · Đ-24, Đ-28 · tab 1, tab 4, tab 9

## Bối cảnh

- Spring Modulith coi mọi tham chiếu kiểu giữa phân hệ là phụ thuộc, kể cả khi một phân hệ **nghe** sự kiện của phân hệ khác (loại `EVENT_LISTENER`). `ApplicationModules.verify()` bắt buộc phụ thuộc giữa phân hệ là đồ thị **không có vòng**.
- Bảng phụ thuộc ở tab 1 (Đ-24) chỉ tính lời gọi trực tiếp. Khi cộng thêm chiều nghe sự kiện ở tab 4, rà soát ngày 2026-11-27 đếm được **18 vòng** (Đ-28). Ví dụ:
  - `dispatch` gọi `order`, còn `order` nghe `StopTaskCompleted` của `dispatch`;
  - `execution` gọi `dispatch`, còn `dispatch` nghe `StopIssueReported`, `SosRaised` của `execution`;
  - `settlement` nghe `OrderCompleted`, còn `order` và `dispatch` nghe `PeriodClosed` của `settlement`;
  - `execution` và `tracking` nghe sự kiện của nhau (`TripDistanceMeasured`, `PhoneLocationsRecorded`).
- Viết mã đúng như tài liệu thì build lỗi ngay ở Đợt 0. Nhiều vòng là có chủ đích nghiệp vụ, ví dụ khoá kỳ đã chốt cần hai chiều, nên không gỡ hết bằng cách đổi chiều từng luồng được.

## Quyết định

- **Mọi sự kiện đi giữa phân hệ** là `record` thuần trong package `vn.anlogistics.tms.shared.events.<phân hệ phát>`, ví dụ `shared.events.dispatch.TripCompleted`, `shared.events.settlement.PeriodClosed`.
  - Record chỉ dùng kiểu Java chuẩn và kiểu trong `shared` (ID, tiền, số đo, thời gian). Không tham chiếu kiểu của phân hệ nào.
  - Không có logic, không có annotation Spring.
- **Phân hệ nghe** chỉ phụ thuộc `shared`. Nhờ vậy chiều nghe sự kiện không còn tạo phụ thuộc giữa các phân hệ nghiệp vụ, và đồ thị phụ thuộc chỉ còn các lời gọi trực tiếp ở tab 1. Đồ thị này đã không có vòng.
- **Quyền phát thuộc về phân hệ chủ:** chỉ mã trong phân hệ `X` được tạo và phát sự kiện thuộc `shared.events.X`. ArchUnit kiểm: lớp ngoài `vn.anlogistics.tms.X..` không được gọi constructor của kiểu trong `shared.events.X..`.
- Sự kiện chỉ dùng trong nội bộ một phân hệ thì vẫn đặt trong phân hệ đó, không đưa vào `shared.events`.
- Mỗi phân hệ chỉ còn `<Module>Api.java` là phần công khai.
- Bảng phụ thuộc ở tab 1 vẫn là luật cho lời gọi trực tiếp. Thêm kiểm thử kiến trúc: đồ thị phụ thuộc giữa phân hệ (theo Modulith) khớp đúng bảng đó.

## Phương án đã xem xét

- **Thêm phân hệ thứ 15 `contracts` chỉ chứa sự kiện:** tách bạch hơn `shared`. Nhưng phải sửa "14 phân hệ" ở mọi tài liệu, mà lợi ích so với một package con của `shared` là nhỏ.
- **Đổi chiều từng luồng** (thay chiều nghe ngược bằng lời gọi trực tiếp hoặc chép dữ liệu): giữ được `events/` trong từng phân hệ. Nhưng có luồng cần hai chiều thật (khoá kỳ đã chốt); bảng phụ thuộc và nhiều luồng ở tab 1, tab 4 phải viết lại; mỗi lần thêm sự kiện lại có nguy cơ tạo vòng mới.
- **Lọc bỏ vi phạm loại `EVENT_LISTENER` khi verify:** ít sửa nhất. Nhưng mất một phần tác dụng của Modulith và đi ngược khuyến nghị của thư viện.

## Hệ quả

- Sơ đồ phân hệ do Modulith Documenter sinh ra không còn vẽ cạnh "nghe sự kiện" giữa các phân hệ. Bảng sự kiện ở tab 4 (cột "Phát bởi", "Nơi nhận") là nguồn duy nhất cho các luồng sự kiện.
- `shared.events` là hợp đồng giữa phân hệ (published language). Đổi cấu trúc sự kiện mang dữ liệu thì tăng `schemaVersion` (ADR-22).
- Về sau đẩy sự kiện sang SQS (ADR-04) thì chỉ cần tuần tự hoá đúng các record này.
- Đợt 0 dựng quy tắc ArchUnit về quyền phát, và kiểm thử Modulith cho đồ thị phụ thuộc, **trước** khi có sự kiện đầu tiên.

## Xem lại khi

- `shared.events` vượt vài chục kiểu, hoặc hay có người sửa nhầm sự kiện của phân hệ khác: cân nhắc tách thành phân hệ `contracts` riêng.
- Tách một phân hệ thành dịch vụ riêng: các record của nó trở thành schema sự kiện công bố ra ngoài.

## Lịch sử

- 2026-11-27: tạo sau rà soát toàn bộ tài liệu (Đ-28); chủ dự án chọn phương án đặt sự kiện trong `shared`, trạng thái Đã chốt.
