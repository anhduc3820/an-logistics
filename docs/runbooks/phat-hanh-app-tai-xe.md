# Phát hành ứng dụng tài xế lên Google Play và App Store

P23-T04, ADR-27. Ứng dụng tài xế là PWA `frontend/apps/driver`; hai kho chỉ nhận một **vỏ** bọc nó (Android: TWA, `mobile/android/`; iOS: Capacitor, `mobile/ios/`). Phát hành bản web (`deploy.md`) cập nhật cả hai vỏ mà không cần nộp lại, trừ khi đổi thành phần native.

> Tài khoản Google Play Console và Apple Developer do **công ty đứng tên** (khảo sát câu 67) và do chủ dự án tạo. Agent không tạo tài khoản, không giữ khoá ký, khoá `.p8` hay mật khẩu. Phí: Google 25 USD một lần, Apple 99 USD mỗi năm; xác nhận lại khi đăng ký vì có thể đổi.

## Chuẩn bị một lần

### Chung

1. Công bố trang chính sách quyền riêng tư: bản nháp ở `docs/phap-ly/chinh-sach-quyen-rieng-tu.html`. **Pháp lý đọc và điền các mục `[…]` trước.** Sau đó chép thành `frontend/apps/admin/public/chinh-sach-quyen-rieng-tu/index.html`, triển khai, và dùng `https://<tên miền>/chinh-sach-quyen-rieng-tu/` ở cả hai kho. Mô tả quyền (camera, vị trí khi dùng ứng dụng, thông báo) bằng tiếng Việt đã nằm trong trang.
2. Chốt định danh ứng dụng, đề xuất: Android `packageId` và iOS bundle id cùng `vn.anlogistics.tms.driver`. Bundle id này là `apns-topic` của `TMS_APNS_TOPIC`.

### Android

Làm theo `mobile/android/README.md` (bước 1 đến 5): khoá ký, secret và biến GitHub, dấu vân tay vào SSM `config/android-sha256` và `config/android-package` (Caddy phục vụ `/.well-known/assetlinks.json`; kiểm bằng `curl https://<tên miền>/.well-known/assetlinks.json`), biểu tượng PNG 512.

Play App Signing: nếu bật (mặc định), dấu vân tay để vào `assetlinks.json` là của **khoá ký ứng dụng Play** (Play Console → Tính toàn vẹn của ứng dụng), không phải khoá tải lên. Đặt đúng khoá, nếu không thanh địa chỉ vẫn hiện.

### iOS (khi làm P23-T02; xem `docs/plan/chi-tiet/P23-ung-dung-tai-xe-tren-kho-ung-dung.md`)

1. Apple Developer: tạo App ID với khả năng **Push Notifications**, và khoá APNs (`.p8`). Ghi Key ID và Team ID.
2. Đặt SSM `/tms/{env}/push/apns-key-id`, `push/apns-team-id`, `push/apns-topic`, `push/apns-private-key` (SecureString; bỏ dòng `-----BEGIN/END PRIVATE KEY-----` và xuống dòng, để PKCS#8 base64 một dòng) và `config/apns-enabled` = `true`; triển khai lại để sinh `.env`. Thử với `push/apns-base-url` = `https://api.sandbox.push.apple.com` trên bản TestFlight/Debug.

## Mỗi lần phát hành

1. **Phát hành bản web trước** (`deploy.md`): vỏ chỉ nạp bản web hiện hành.
2. Nâng `driver.min_app_version` (tab 5, Đ-03) **chỉ khi** bản web mới không còn tương thích với bản cũ hơn; bản vỏ không có số phiên bản riêng gửi lên máy chủ, `X-App-Version` là của bản web.
3. **Android:** gắn tag `driver-android-vX.Y.Z` (tăng số theo từng lần nộp kho). Tải artifact `driver-android-aab` của lần chạy `android-release`, rồi trong Play Console → Kiểm thử → Kiểm thử nội bộ → tạo bản phát hành → tải `.aab` lên → thêm người thử (email Google của tài xế) → lưu và phát hành. Lần đầu Play yêu cầu điền thẻ ứng dụng, phân loại nội dung, khai báo an toàn dữ liệu (dùng bảng ở trang chính sách).
4. **iOS:** gắn tag `driver-ios-vX.Y.Z` (job macOS đưa lên TestFlight, khi đã làm D5); trong App Store Connect → TestFlight thêm người thử nội bộ.
5. Thử tay theo danh sách ở `docs/05-ung-dung-tai-xe.md` § Thử trên thiết bị trên máy tài xế thật (Samsung và iPhone): camera, mất sóng 30 phút, thông báo lúc khoá màn hình, 20 ảnh liên tiếp.
6. Nghiệm thu (P23): 7 tài xế cài từ kênh thử nội bộ, đăng nhập một lần, nhận thông báo chuyến mới.
7. Đưa lên bản công khai: Play Console → Phát hành → Sản xuất; App Store Connect → nộp duyệt.

## Bị từ chối

- **Apple, guideline 4.2 (ứng dụng chỉ là vỏ bọc web):** bổ sung tính năng native đã có (camera native, thông báo APNs, mở bản đồ dẫn đường) vào mô tả và ghi chú cho người duyệt, kèm tài khoản thử. Không thêm tính năng giả. Thời gian duyệt vài ngày; tính vào tiến độ.
- **Quyền vị trí hoặc quyền riêng tư:** sửa mô tả quyền (`NSLocationWhenInUseUsageDescription`, `NSCameraUsageDescription`) và trang chính sách cho khớp hành vi thật; không xin vị trí nền.
- **Android, thanh địa chỉ hiện:** `assetlinks.json` sai gói hoặc sai dấu vân tay (xem Play App Signing ở trên).
- Ghi lý do từ chối và cách xử lý vào mục này.
