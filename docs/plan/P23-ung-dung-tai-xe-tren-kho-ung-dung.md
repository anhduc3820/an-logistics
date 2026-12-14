# P23 · Ứng dụng tài xế trên Google Play và App Store

> Sau khảo sát · Chức năng: DRV-01 (cài đặt ứng dụng), PLT-03 (thông báo trên iOS) · Cần xong trước: P18-T03 (ADR-27 "Đã chốt"), P20-T03, P03 (tên miền `prod` có HTTPS) · Nhánh gợi ý: `feat/DRV-01-android-twa`, `feat/DRV-01-ios-shell`
>
> Chỉ làm nếu khách xác nhận ứng dụng trên kho là bắt buộc (P18-T01). Nếu khách chấp nhận PWA ở bản đầu, phase này dời sau phát hành.

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** ADR-27: làm sau bản phát hành đầu, Android trước.

## Mục tiêu

Tài xế tải ứng dụng từ Google Play/App Store (câu 56), dùng Samsung và iPhone (câu 48). Giữ **một mã nguồn** là PWA `apps/driver` hiện có (ADR-05), cùng bộ đồng bộ Dexie và sự kiện chỉ ghi thêm; chỉ thêm vỏ native.

## Đọc trước (bắt buộc)

- ADR-27 (P18-T03), ADR-05, ADR-06.
- `docs/05-ung-dung-tai-xe.md` toàn bộ, nhất là § Cài đặt, § Thông báo, § Lưu trữ cục bộ, § Thử trên thiết bị.
- `docs/07-bao-mat.md` § Phiên (cookie cho tài xế 30 ngày, gắn thiết bị): vỏ native phải giữ cookie `SESSION` ổn định.
- `docs/08-ha-tang-van-hanh.md` § Caddy (thêm `/.well-known/assetlinks.json`, `apple-app-site-association`).

## Task

### P23-T01 · Android: Trusted Web Activity

- Tạo dự án Bubblewrap trong `mobile/android/` (thư mục mới, ghi vào README), trỏ tới `https://<tên miền>/driver/`; khoá ký lưu ngoài repo (chủ dự án giữ, bản sao trong SSM hoặc kho bí mật của CI).
- Caddy phục vụ `/.well-known/assetlinks.json` (dấu vân tay khoá ký) để TWA chạy toàn màn hình không thanh địa chỉ.
- Thông báo dùng Web Push sẵn có (Chrome trong TWA hỗ trợ), không đổi máy chủ.
- CI: job build `.aab` khi có tag `driver-android-v*`; tải lên kênh thử nội bộ của Google Play.
- Kiểm thử: chạy trên máy Samsung của tài xế; camera, mất sóng, thông báo, cập nhật phiên bản web không cần phát hành lại app.

### P23-T02 · iOS: vỏ Capacitor

- Dự án Capacitor trong `mobile/ios/` dùng bản build của `apps/driver` (đóng gói sẵn hoặc tải từ máy chủ, chọn theo ADR-27) với `server.url` cho API cùng tên miền để cookie phiên hoạt động.
- Tính năng native để qua xét duyệt: camera native (plugin Camera, vẫn chỉ chụp trực tiếp, không cho chọn ảnh có sẵn như DRV-05), thông báo APNs (plugin Push Notifications), mở bản đồ dẫn đường.
- Lớp `platform` trong `apps/driver` chọn đường camera/thông báo theo môi trường (web hay native); phần đồng bộ, IndexedDB, sự kiện không đổi.
- Kiểm thử: Vitest cho lớp `platform`; thử tay trên iPhone của tài xế; xác nhận dữ liệu IndexedDB không bị iOS xoá (khác với Safari thường).

### P23-T03 · Máy chủ: gửi thông báo qua APNs

- `PushSender` thêm kênh APNs (khoá `.p8` trong SSM); bảng đăng ký thiết bị ghi loại kênh (Web Push hay APNs) — migration mới trên `identity.push_subscriptions`, cập nhật tab 3, tab 4 (`/driver/push-subscriptions` nhận thêm loại).
- Kiểm thử: IT với APNs giả; một tài xế có cả hai loại đăng ký nhận đúng một lần mỗi kênh.

### P23-T04 · Phát hành lên kho

- Tài khoản Google Play Console và Apple Developer do công ty đứng tên (câu 67: công ty tự trả); chủ dự án tạo, agent không tạo tài khoản.
- Trang chính sách quyền riêng tư công khai (dựa trên tab 7 và màn đồng ý PLT-06), mô tả quyền vị trí và camera bằng tiếng Việt.
- Runbook `docs/runbooks/phat-hanh-app-tai-xe.md`: tăng phiên bản, build, TestFlight/kênh thử nội bộ, nộp duyệt, xử lý bị từ chối; khớp khoá `driver.min_app_version`.
- Cập nhật tab 5 (cài từ kho, hướng dẫn mới trong `docs/huong-dan/`), tab 8 (bí mật mới, job CI mới).

## Tiêu chí ra phase

- [ ] 7 tài xế cài được từ kho (kênh thử nội bộ là đủ cho nghiệm thu), đăng nhập một lần, nhận thông báo chuyến mới.
- [ ] Luồng 3, 4, 6 (Playwright) vẫn xanh với bản web; danh sách thử tay trên hai nền tảng đạt.
- [ ] Không có mã nghiệp vụ nào bị nhân đôi giữa web và native.

## Điểm chặn / câu hỏi

- Khách xác nhận bắt buộc (P18-T01) và ADR-27.
- Máy build macOS cho iOS (GitHub Actions có runner macOS, tính phí theo phút).
- Thời gian duyệt của Apple (vài ngày, có thể bị từ chối lần đầu): tính vào tiến độ.
