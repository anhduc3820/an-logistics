# 08. Kiểm thử bảo mật (chỉ local, không phá hoại)

Ngày 2026-12-26.

Tổng 23 ca: **23 PASS, 0 FAIL, 0 BLOCKED**.

## Ma trận quyền

161 thao tác của `api/openapi.yaml` × 6 tác nhân (chưa đăng nhập và 5 vai) = 966 ô (`evidence/api/permission-matrix.json`):

| Kết quả | Số ô |
|---|---|
| Đúng như `x-permission` | 677 |
| Bị từ chối nhưng bằng 400/422 thay vì 403 ([BUG-008](bugs/BUG-008.md)) | 284 |
| 500 (thu hồi đường dẫn, [BUG-001](bugs/BUG-001.md)) | 5 |

Gửi lại 284 ô với body hợp lệ: 278 ra `403`; 6 ô còn lại (đơn định kỳ) trả 400 vì body mẫu của bộ test sai, quyền ghi đơn định kỳ được kiểm riêng ở TC-ORD-013. Không tìm thấy trường hợp vượt quyền; chưa đăng nhập luôn nhận 401.

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-AUTH-001 | ADM-AUTH-001 | Đăng nhập đúng cho 5 vai, /me trả vai và quyền | PASS |  |
| TC-AUTH-002 | ADM-AUTH-001 | Sai mật khẩu và số không tồn tại trả cùng một lỗi 401 | PASS |  |
| TC-AUTH-004 | ADM-AUTH-002 | Chưa đăng nhập: /me và API trả 401 | PASS |  |
| TC-AUTH-005 | ADM-AUTH-002 | Ghi không kèm X-XSRF-TOKEN bị chặn 403, dữ liệu không đổi | PASS |  |
| TC-AUTH-006 | ADM-AUTH-002 | Đăng xuất rồi dùng lại cookie cũ: 401 | PASS |  |
| TC-AUTH-007 | ADM-AUTH-002 | Cookie phiên có HttpOnly, SameSite=Lax (Secure theo tab 7) | PASS | Secure=False trên HTTP local (bản triển khai phải bật) |
| TC-AUTH-008 | ADM-AUTH-003 | Tài khoản mới bị buộc đổi mật khẩu trước khi dùng API (Đ-67) | PASS |  |
| TC-AUTH-009 | ADM-AUTH-001 | Sai 5 lần thì tài khoản bị chặn từ địa chỉ đó (Đ-72) | PASS | [401, 401, 401, 401, 401] rồi 401 UNAUTHENTICATED |
| TC-AUTH-010 | ADM-USR-001 | Khoá tài khoản thì phiên đang mở mất hiệu lực | PASS |  |
| TC-ROL-001 | ADM-ROL-001 | Đổi quyền vai trò có hiệu lực ngay; version cũ 409; không tự khoá quản trị (Đ-34) | PASS |  |
| TC-AUD-001 | ADM-AUD-001 | Thao tác được ghi nhật ký; kế toán chỉ thấy phần đối soát; nhật ký không sửa được | PASS |  |
| TC-ORD-013 | ADM-ORD-007 | Đơn định kỳ: kế toán, giám đốc, tài xế bị 403 khi ghi | PASS |  |
| TC-ORD-014 | ADM-ORD-008 | Đường dẫn theo dõi: tạo, khách mở không cần đăng nhập, thu hồi thì hết xem được | PASS |  |
| TC-FLT-008 | ADM-FLT-008 | Xuất dữ liệu cá nhân tài xế: chỉ quản trị, ghi nhật ký | PASS |  |
| TC-DRV-003 | DRV-SEC-001 | BR-19: tài xế B không thấy, không đọc (404), không thao tác được chuyến của A | PASS | [{"eventId": "45e3c735-2014-4383-aee1-8e0f04012cef", "result": "REJECTED", "flags": [], "reasonCode": "TRIP_NOT_ASSIGNED"}] |
| TC-DRV-014 | DRV-LOC-001 | BR-28: mẫu vị trí chỉ lưu khi trong ca và có đồng ý | PASS | ngoài ca 0, trong ca 1, sau rút 1; ['APPLIED'] ['APPLIED'] |
| TC-DRV-016 | DRV-SYNC-001 | driver_events không sửa/xoá được bằng tài khoản ứng dụng (BR-16) | PASS |  |
| TC-DRV-019 | DRV-POD-001 | URL ký sẵn: không xin được key ngoài công ty/đường dẫn lạ, kiểu tệp lạ, dung lượng quá lớn | PASS |  |
| E2E-008 | ADM-SYS-001 | Redis: khoá đúng tiền tố, không chứa dữ liệu cá nhân | PASS | 118 khoá; tiền tố: ['hau', 'tms:qa:cache:compliance-doc-types', 'tms:qa:cache:customer-proof-rules', 'tms:qa:cache:geocode', 'tms:qa:cache:license-cla… |
| UI-RBAC-001 | ADM-ROL-001 | ADMIN: menu không có và truy cập thẳng URL bị từ chối (/corrections) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Danh mục Loại xe Khách hàng Hợp đồn… |
| UI-RBAC-002 | ADM-ROL-001 | DISPATCHER: menu không có và truy cập thẳng URL bị từ chối (/users, /roles, /audit-log, /device-mappings) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Sửa số liệu Danh mục Loại xe Khách … |
| UI-RBAC-003 | ADM-ROL-001 | ACCOUNTANT: menu không có và truy cập thẳng URL bị từ chối (/users, /roles, /device-mappings) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Sửa số liệu Danh mục Loại xe Khách … |
| UI-RBAC-004 | ADM-ROL-001 | DIRECTOR: menu không có và truy cập thẳng URL bị từ chối (/users, /roles, /device-mappings, /corrections) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Danh mục Loại xe Khách hàng Hợp đồn… |

## Chưa kiểm

TLS, header của Caddy, cấu hình AWS, quét phụ thuộc và secret (CI đã có gitleaks, Semgrep, Trivy, không chạy lại ở đây), kiểm thử xâm nhập, tải lớn, đua quyền nhiều máy chủ (ADR-21, thuộc bộ IT).
