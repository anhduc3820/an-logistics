# ADR-08: Vị trí liên tục lấy từ API thiết bị giám sát hành trình; điện thoại chỉ ghi tại thao tác và khi ứng dụng đang mở

- **Ngày:** 2026-11-25
- **Trạng thái:** Chờ thử nghiệm (kết luận ở M2, sau khi thử API của nhà cung cấp tuần 2–4)
- **Thay thế:** –
- **Liên quan:** ADR-05, ADR-12 · Đ-24 · BR-14, BR-28 · tab 5, tab 6

## Bối cảnh

- Xe kinh doanh vận tải đã bắt buộc lắp thiết bị giám sát hành trình (GSHT), nên mỗi xe đã có sẵn một nguồn vị trí liên tục.
- PWA không chạy nền khi tắt màn hình hoặc chuyển ứng dụng (ADR-05), nên điện thoại không làm nguồn vị trí liên tục được.
- Vị trí của tài xế là dữ liệu cá nhân, chỉ được thu khi tài xế đồng ý và đang trong ca (BR-28).
- Chưa biết nhà cung cấp thiết bị có API không, API dạng gì, giới hạn ra sao. Đây là tích hợp rủi ro cao nhất của giai đoạn 1.

## Quyết định

- **Nguồn liên tục:** API của nhà cung cấp GSHT, sau interface `VehiclePositionProvider` trong phân hệ `tracking`.
  - Hỏi định kỳ [tracking.poll_interval_s = 30] giây; ghi theo lô vào `location_points` (phân vùng theo tháng).
  - Ghép thiết bị với xe theo biển số đã chuẩn hoá (`device_mappings`).
  - Resilience4j retry và circuit breaker; tôn trọng giới hạn gọi của nhà cung cấp.
- **Điện thoại:**
  - ghi vị trí tại mỗi thao tác;
  - khi ứng dụng đang mở trong ca thì lấy tối đa 1 điểm mỗi 60 giây, gửi bằng `LOCATION_SAMPLES`;
  - ngoài ca hoặc chưa đồng ý thì không gọi API vị trí.
- **Ranh giới phân hệ (Đ-24):**
  - `execution` chuyển mẫu vị trí điện thoại sang `tracking` qua `PhoneLocationsRecorded`;
  - `tracking` đo quãng đường chuyến khi nhận `TripCompleted` và phát `TripDistanceMeasured`;
  - xe đang chạy mà mất vị trí quá [tracking.stale_alert_min = 10] phút thì phát `VehiclePositionStale`.
- **Không có API:** `tracking.provider=none`. Bản đồ chỉ hiện vị trí điện thoại tại thao tác gần nhất; km có hàng / rỗng để trống và gắn cờ.

## Phương án đã xem xét

- **Theo dõi nền bằng điện thoại:** không phụ thuộc nhà cung cấp. Nhưng PWA không làm được; ứng dụng cài đặt làm được nhưng hao pin, tài xế tắt được, và nhạy cảm về dữ liệu cá nhân.
- **Mua thiết bị định vị riêng:** dữ liệu đúng ý. Nhưng chi phí phần cứng và lắp đặt, trùng với thiết bị đã bắt buộc.

## Tiêu chí chọn

Nhà cung cấp phải trả lời trước M2 (danh sách đầy đủ ở tab 6):
- dạng API (REST hỏi định kỳ, webhook, WebSocket), có môi trường thử;
- xác thực, giới hạn số lần gọi;
- chu kỳ dữ liệu và độ trễ từ xe tới API;
- trường trả về: biển số hoặc mã thiết bị, toạ độ, tốc độ, số km tích luỹ;
- truy vấn lịch sử và quãng đường theo khoảng thời gian;
- phí API và cam kết hoạt động.

Ngưỡng đạt (độ trễ tối đa chấp nhận được, số ngày chạy thử liên tục trên `staging`) chưa có trong đặc tả; chốt cùng khách trước khi thử ở M2.

## Kết quả

*(Chưa có. Điền sau khi thử ở M2: tên nhà cung cấp, dạng API, chu kỳ thực tế, kết luận.)*

## Hệ quả

- Đợt 0 có `SimulatedPositionProvider` (xe giả chạy theo tuyến mẫu), để làm bản đồ và đo quãng đường trước khi có API thật.
- WireMock dùng phản hồi thật đã ghi lại ở M2 (bỏ thông tin nhạy cảm) cho kiểm thử tích hợp.
- Lưu 1% phản hồi gốc trong 7 ngày để đối chiếu khi có sai lệch.

## Xem lại khi

- Kết quả thử ở M2 không đạt; hoặc nhà cung cấp đổi API hoặc tăng phí.
- Cần vị trí của xe thuê ngoài (không cùng nhà cung cấp).

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Chờ M2.
- 2026-11-26: thêm các sự kiện giữa `execution` và `tracking` để giữ ranh giới phân hệ (Đ-24).
