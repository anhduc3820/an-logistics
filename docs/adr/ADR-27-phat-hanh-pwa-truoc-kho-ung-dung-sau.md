# ADR-27: Phát hành đầu bằng PWA, sau đó đóng gói chính PWA đó lên kho ứng dụng

- **Ngày:** 2026-12-14
- **Trạng thái:** Đã chốt (quyết tạm theo ủy quyền của chủ dự án; khách chưa xác nhận bằng văn bản)
- **Thay thế:** – (bổ sung ADR-05, không thay)
- **Liên quan:** ADR-05, ADR-06, ADR-16 · Đ-46 · DRV-01, PLT-03 · tab 5

## Bối cảnh
Khách muốn tài xế tải ứng dụng trên kho (khảo sát câu 56); tài xế dùng Samsung và iPhone. Một người phát triển, ứng dụng PWA đã viết xong cùng bộ đồng bộ ngoại tuyến.

## Quyết định
- Bản phát hành đầu là PWA như ADR-05.
- Đợt sau (P23) giữ **một mã nguồn** `apps/driver`: Android đóng gói Trusted Web Activity lên Google Play trước; iOS dùng vỏ Capacitor có camera và thông báo native (APNs) để qua xét duyệt.
- Tài khoản Google Play và Apple Developer do công ty đứng tên.

## Phương án đã xem xét
- **Đưa lên kho ngay bản đầu:** đúng ý khách hơn, nhưng lùi ngày dùng vì xét duyệt và máy build macOS.
- **Viết lại bằng React Native hoặc Flutter:** hai mã nguồn, mất bộ đồng bộ đã có.
- **TWA cho cả hai:** iOS không có TWA.

## Hệ quả
Trên iPhone, bản đầu phải "Thêm vào màn hình chính", thông báo cần iOS 16.4+. Khi làm P23: `PushSender` thêm kênh APNs, CI thêm job macOS, Caddy phục vụ `/.well-known/assetlinks.json`. Phải kiểm lại phí và điều kiện của hai kho lúc đó.

## Xem lại khi
Khách không chấp nhận bản đầu không có trên kho, hoặc thử trên máy tài xế (tab 5) không đạt.

## Lịch sử
- 2026-12-14: tạo, trạng thái Đã chốt.
