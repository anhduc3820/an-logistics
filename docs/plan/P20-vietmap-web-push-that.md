# P20 · Vietmap (định vị và tìm địa chỉ) và thông báo đẩy thật

> Sau khảo sát · Chức năng: TRK-02, MDM-06 (tìm địa chỉ), PLT-03 · Cần xong trước: P14-T01 (interface), P05-T04 (interface), P09 (notification) · Nhánh gợi ý: `feat/TRK-02-vietmap`, `feat/MDM-06-vietmap-geocoding`, `feat/PLT-03-web-push`

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Vietmap và Web Push giữ nguyên; không đổi theo Đ-46.

## Mục tiêu

Thay ba adapter giả còn lại bằng bản thật, vì khi phát hành mà thiếu chúng thì bản đồ đội xe, km rỗng/km có hàng (báo cáo Ban giám đốc cần, câu 57), tìm địa chỉ và báo chuyến mới cho tài xế đều không dùng được. Khách đã trả lời Vietmap cho cả thiết bị GSHT (câu 46) lẫn bản đồ đang dùng (câu 9), và đồng ý giới thiệu đầu mối kỹ thuật.

## Đọc trước (bắt buộc)

- `docs/06-tich-hop-ben-ngoai.md` § Thiết bị giám sát hành trình (danh sách câu hỏi cho nhà cung cấp), § Tìm địa chỉ, § Thông báo đẩy, § Kiểm thử tích hợp.
- `docs/adr/ADR-08-vi-tri-tu-thiet-bi-gsht.md`, `ADR-15-tim-dia-chi-qua-may-chu.md`, `ADR-16-thu-vien-web-push.md`.
- `docs/05-ung-dung-tai-xe.md` § Thông báo (giới hạn trên iPhone), § Thử trên thiết bị.
- `docs/plan/P14-gsht-thue-ngoai-nhap-bu-chung-tu.md` T01 (việc nền hỏi vị trí đã viết với `SimulatedPositionProvider`).
- `docs/08-ha-tang-van-hanh.md` (khoá bí mật trong SSM, cảnh báo nguồn vị trí).

## Task

### P20-T01 · Chốt ADR-15 và adapter tìm địa chỉ Vietmap

- Thử 50 địa chỉ thật của khách (lấy từ điểm lấy/giao trong file Excel ban đầu hoặc tin nhắn đặt xe) theo cách ADR-15 đã định; so sánh với ít nhất một nhà cung cấp khác. Ghi kết quả và giá vào ADR-15, đổi trạng thái thành "Đã chốt".
- `VietmapGeocodingProvider` sau `GeocodingProvider`: `RestClient` + Resilience4j (hết giờ, ngắt mạch), session token nếu có, đệm theo quy định cache (không chứa dữ liệu cá nhân). Khoá API trong SSM, không vào log.
- Chọn adapter theo cấu hình; `FakeGeocodingProvider` chỉ nạp khi bật profile thử (đánh giá 13/12, mục 2.1: adapter giả đang luôn được nạp).
- Kiểm thử: WireMock với phản hồi thật đã ghi (thành công, rỗng, 429, 5xx, hết giờ).

### P20-T02 · Chốt ADR-08 và adapter GSHT Vietmap (phần còn lại của P14-T01)

- Chủ dự án xin tài liệu API và tài khoản thử qua đầu mối khách giới thiệu. Agent điền danh sách câu hỏi ở tab 6 (kiểu API, tần suất, giới hạn gọi, mã thiết bị, quãng đường) và ghi vào ADR-08.
- `VietmapPositionProvider` sau `VehiclePositionProvider`: lấy vị trí theo lô, `distanceKm` cho `TripDistanceMeasured`; ghép biển số qua `tracking.device_mappings`.
- Nếu Vietmap không có API: làm theo nhánh "Nếu khác thì" ở tab 00 và báo chủ dự án; km rỗng sẽ không có.
- Kiểm thử: WireMock với mẫu phản hồi thật; IT việc nền ghi `location_points`, cảnh báo vị trí cũ (`VehiclePositionStale`).

### P20-T03 · Chốt ADR-16 và gửi Web Push thật

- Chọn thư viện theo tiêu chí ADR-16 (tình trạng bảo trì lúc này), ghi quyết định.
- `WebPushSender` thay `InMemoryPushSender` (bản nhớ chỉ nạp trong kiểm thử): VAPID trong SSM, TTL và `Urgency` theo tab 6, xoá đăng ký khi nhận 404/410.
- Kiểm thử: IT với máy chủ push giả (WireMock) kiểm định dạng mã hoá RFC 8291 và xử lý 410; thử tay trên Samsung (Chrome) và iPhone (PWA đã thêm vào màn hình chính, iOS 16.4+).

### P20-T04 · Thử trên đúng máy của tài xế (câu 48)

- Lấy danh sách mẫu máy của 7 tài xế; chạy kịch bản thử ở tab 5 § Thử trên thiết bị (camera, ảnh < 2 giây, mất sóng, thông báo, cài vào màn hình chính).
- Kết quả thành "danh sách máy hỗ trợ chính thức" trong tab 5; máy không đạt thì báo chủ dự án (tab 00: công ty cấp máy).
- Ghi kèm lỗi camera trống đã thấy trên CI (README, ghi chú P17) nếu tái hiện trên máy thật.

## Tiêu chí ra phase

- [ ] ADR-08, ADR-15, ADR-16 ở trạng thái "Đã chốt" trong `docs/11-adr.md`.
- [ ] Trên `staging`: tìm địa chỉ Vietmap, xe thật hiện trên bản đồ, tài xế nhận thông báo chuyến mới trên Android và iPhone.
- [ ] Không adapter giả nào được nạp ở profile `prod` (môi trường `prod` là `tms.env=prod`, mã không có profile `prod`: `FakeAdapterGuard` chặn khởi động).

## Điểm chặn / câu hỏi

- Đầu mối kỹ thuật Vietmap và tài khoản thử (chủ dự án xin qua khách).
- P03: cần `staging` thật để thử thông báo và vị trí từ xe thật.
