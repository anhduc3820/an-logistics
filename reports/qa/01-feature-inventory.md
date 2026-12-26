# 01. Danh mục tính năng

Lập ngày 2026-12-26, nhánh `master` (`fc9bcf8`). Nguồn: route và menu (`frontend/apps/admin/src/router.tsx`, `layout/AppLayout.tsx`), lời gọi API của từng trang, `api/openapi.yaml` (163 thao tác, `x-permission`), tab 2/7/10 của đặc tả.

Vai trò thật (tab 7, seed): `ADMIN`, `DISPATCHER`, `ACCOUNTANT`, `DIRECTOR`, `DRIVER`. Cột Role ghi vai được **ghi** hoặc được dùng màn hình theo ma trận mặc định: A = Admin, D = Điều phối, K = Kế toán, G = Giám đốc, T = Tài xế.

Kết quả từng tính năng (PASS / FAIL / BLOCKED / NOT TESTED) ở `11-final-qa-report.md`, phụ lục A.

## Admin Web

| ID | Application | Module | Feature | Role | Route | API | Priority |
|---|---|---|---|---|---|---|---|
| ADM-AUTH-001 | Admin | identity | Đăng nhập, sai mật khẩu, khoá tạm (PLT-01) | A,D,K,G | /login | POST /auth/login, GET /me | P0 |
| ADM-AUTH-002 | Admin | identity | Đăng xuất, giữ phiên, hết phiên | A,D,K,G | * | POST /auth/logout | P0 |
| ADM-AUTH-003 | Admin | identity | Đổi mật khẩu, buộc đổi lần đầu (Đ-67) | A,D,K,G | /change-password | POST /me/password | P1 |
| ADM-AUTH-004 | Admin | identity | Phân quyền menu, route, API (PLT-02) | A,D,K,G | mọi route | x-permission | P0 |
| ADM-HOME-001 | Admin | home | Trang chủ: chuyến, việc cần xử lý, giấy tờ sắp hạn | A,D,K,G | / | GET /dispatch-board, /work-items, /fleet/expiring-documents | P2 |
| ADM-USR-001 | Admin | identity | Danh sách, tạo, sửa, khoá người dùng | A | /users | /users | P1 |
| ADM-USR-002 | Admin | identity | Đặt lại mật khẩu, xem và thu hồi phiên | A | /users | /users/{id}/reset-password, /sessions, /revoke-sessions | P1 |
| ADM-ROL-001 | Admin | identity | Vai trò: xem, sửa quyền, lưu trữ | A | /roles | /roles, /roles/{id}/permissions, /archive | P1 |
| ADM-SET-001 | Admin | settings | Tham số hệ thống (PLT-05) | A | /settings | GET/PUT /settings, GET /integrations | P1 |
| ADM-SET-002 | Admin | settings | Danh mục lý do | A | /reason-codes | /reason-codes | P2 |
| ADM-AUD-001 | Admin | audit | Nhật ký thao tác, lọc, phạm vi đối soát (PLT-04) | A,G,K | /audit-log | GET /audit-log | P1 |
| ADM-SYS-001 | Admin | shared | Sự kiện nội bộ lỗi, phát lại | A | (không có màn hình) | /system/failed-events | P3 |
| ADM-MDM-001 | Admin | masterdata | Loại xe (MDM-01) | A (ghi) | /vehicle-types | /vehicle-types | P2 |
| ADM-MDM-002 | Admin | masterdata | Khách hàng và bên gửi/nhận (MDM-04) | A,D | /customers | /customers, /parties | P1 |
| ADM-MDM-003 | Admin | notification | Cài đặt thông báo của khách (PLT-07) | A,D | /customers | /customers/{id}/notification-settings | P2 |
| ADM-MDM-004 | Admin | masterdata | Hợp đồng và quy tắc kỳ (MDM-05) | A,K | /contracts | /contracts | P1 |
| ADM-MDM-005 | Admin | masterdata | Địa điểm, geocoding, ghim bản đồ (MDM-06) | A,D | /locations | /locations, /geocode | P2 |
| ADM-MDM-006 | Admin | masterdata | Nhà xe thuê ngoài, xe và tài xế thuê (MDM-07) | A,D | /carriers | /carriers | P2 |
| ADM-FLT-001 | Admin | fleet | Hồ sơ xe (MDM-02) | A | /vehicles | /vehicles | P1 |
| ADM-FLT-002 | Admin | fleet | Giấy tờ xe, loại giấy tờ | A | /vehicles | /vehicles/{id}/documents, /compliance-document-types | P1 |
| ADM-FLT-003 | Admin | fleet | Trạng thái sẵn sàng của xe | A,D | /vehicles | /vehicles/{id}/availability | P1 |
| ADM-FLT-004 | Admin | fleet | Hồ sơ tài xế (MDM-03) | A | /drivers | /drivers | P1 |
| ADM-FLT-005 | Admin | fleet | GPLX/giấy tờ và ngày nghỉ của tài xế | A,D | /drivers | /drivers/{id}/documents, /leaves | P1 |
| ADM-FLT-006 | Admin | fleet | Giấy tờ sắp hết hạn (FLM-01) | A,D,K,G | /expiring-documents | /fleet/expiring-documents | P2 |
| ADM-FLT-007 | Admin | tracking | Gắn thiết bị GSHT (TRK-02) | A | /device-mappings | /tracking/device-mappings | P2 |
| ADM-FLT-008 | Admin | identity | Xuất dữ liệu cá nhân tài xế | A | (không thấy nút trên UI) | POST /drivers/{id}/data-export | P3 |
| ADM-ORD-001 | Admin | order | Danh sách, tìm, lọc, xuất Excel (ORD-05) | A,D,K,G | /orders | /orders, /orders/export, /exports/{id} | P1 |
| ADM-ORD-002 | Admin | order | Tạo đơn (ORD-01, BR-01, BR-02) | A,D | /orders/new | POST /orders | P0 |
| ADM-ORD-003 | Admin | order | Sửa đơn, huỷ đơn (ORD-03, BR-04) | A,D | /orders/$id | PUT /orders/{id}, /cancel | P0 |
| ADM-ORD-004 | Admin | order | Tách đơn (ORD-02, BR-03) | A,D | /orders/$id | /orders/{id}/split | P1 |
| ADM-ORD-005 | Admin | order | Hẹn lại, hoàn hàng (ORD-04, BR-05, BR-06) | A,D | /orders/$id | /reschedule, /return | P1 |
| ADM-ORD-006 | Admin | order | Ảnh, tệp đính kèm đơn | A,D | /orders/$id | /orders/{id}/uploads | P2 |
| ADM-ORD-007 | Admin | order | Đơn định kỳ (ORD-06, BR-31, BR-32) | A,D | /recurring-orders | /recurring-orders | P1 |
| ADM-ORD-008 | Admin | notification | Đường dẫn theo dõi và trang khách /t/{code} (TRK-04) | A,D | /orders/$id | /tracking-links, /t/{code} | P1 |
| ADM-ORD-009 | Admin | notification | Email đã gửi cho khách (PLT-07) | A,D,K,G | /orders/$id | /outbound-messages | P2 |
| ADM-DSP-001 | Admin | dispatch | Bảng điều phối, cập nhật trực tiếp SSE (DSP-03) | A,D,K,G | /dispatch | /dispatch-board, /stream | P0 |
| ADM-DSP-002 | Admin | dispatch | Lập, sửa chuyến (DSP-01) | A,D | /dispatch | POST/PUT /trips | P0 |
| ADM-DSP-003 | Admin | dispatch | Gán xe, tài xế có kiểm ràng buộc (DSP-02, BR-07..09) | A,D | /dispatch | /eligible-*, /assign | P0 |
| ADM-DSP-004 | Admin | dispatch | Gửi, thu hồi, huỷ chuyến | A,D | /dispatch | /dispatch, /recall, /cancel | P0 |
| ADM-DSP-005 | Admin | dispatch | Đổi xe, chuyển chuyến khi hỏng xe (DSP-04, BR-26) | A,D | /dispatch | /assign, /transfer | P1 |
| ADM-DSP-006 | Admin | dispatch | Chuyến xe thuê ngoài và nhập bù (DSP-05/06, BR-18) | D | /dispatch | /trips, /backfill-events | P1 |
| ADM-DSP-007 | Admin | dispatch | Việc cần xử lý: nhận, xử lý, đóng | D | /dispatch | /work-items | P1 |
| ADM-DSP-008 | Admin | execution | Sự kiện tài xế không gửi được (Đ-62) | D | /dispatch | /undelivered-events | P2 |
| ADM-DSP-009 | Admin | dispatch | Giấy vận tải PDF | A,D,K,G | /dispatch | /trips/{id}/waybill.pdf | P1 |
| ADM-MAP-001 | Admin | tracking | Bản đồ đội xe trực tiếp (TRK-01) | A,D,K,G | /fleet-map | /fleet-map, /stream | P2 |
| ADM-COR-001 | Admin | dispatch | Sửa số liệu sau hoàn thành, duyệt (BR-22) | D,K | /corrections | /corrections, /trips/{id}/corrections | P1 |
| ADM-DOC-001 | Admin | documents | Chứng từ gốc (DOC-01, BR-20) | K (ghi); A,D,G xem | /paperwork | /paperwork | P1 |
| ADM-FIN-001 | Admin | settlement | Kỳ đối soát, dòng bảng kê (RPT-01, BR-23) | A,D,K,G | /settlement | /settlement/periods, /lines | P0 |
| ADM-FIN-002 | Admin | settlement | Chốt kỳ, phiên bản, so sánh (RPT-02, BR-24) | K | /settlement | /close, /readiness, /versions | P0 |
| ADM-FIN-003 | Admin | settlement | Đề nghị và duyệt mở lại kỳ (BR-25) | K,G | /settlement | /reopen-requests | P1 |
| ADM-FIN-004 | Admin | settlement | Xuất bảng kê, ảnh /p/{code} | K,G | /settlement | /export, /p/{code} | P1 |
| ADM-FIN-005 | Admin | settlement | Sai lệch sau chốt, chờ chứng từ, khách xác nhận (Đ-68) | K | /settlement | /discrepancies, /awaiting-paperwork, /customer-confirmation | P2 |
| ADM-RPT-001 | Admin | reporting | Báo cáo vận hành, KPI, xuất (RPT-03) | A,D,K,G (xuất: G) | /reports | /reports/operations, /kpis, /export | P1 |
| ADM-RPT-002 | Admin | reporting | Giờ ca tài xế | A,D,K,G | /reports/shift-hours | /reports/shift-hours | P2 |
| ADM-NTF-001 | Admin | notification | Thông báo trong ứng dụng (PLT-03) | A,D,K,G | * | /notifications | P2 |

## Driver PWA

| ID | Application | Module | Feature | Role | Route | API | Priority |
|---|---|---|---|---|---|---|---|
| DRV-AUTH-001 | Driver | identity | Đăng nhập, sai mật khẩu | T | /driver/ | POST /auth/login | P0 |
| DRV-AUTH-002 | Driver | identity | Đăng xuất (chặn khi còn việc chưa gửi), phiên 30 ngày | T | /driver/ | POST /auth/logout | P0 |
| DRV-AUTH-003 | Driver | identity | Buộc đổi mật khẩu lần đầu | T | /driver/ | POST /me/password | P1 |
| DRV-CNS-001 | Driver | identity | Đồng ý xử lý dữ liệu vị trí (PLT-06, BR-28) | T | /driver/ | /driver/consents | P1 |
| DRV-SFT-001 | Driver | execution | Ca làm việc: tự mở, kết thúc (DRV-01, BR-27) | T | /driver/ | /driver/bootstrap, SHIFT_ENDED | P1 |
| DRV-TRIP-001 | Driver | execution | Danh sách chuyến (DRV-02, BR-19) | T | /driver/ | /driver/trips | P0 |
| DRV-TRIP-002 | Driver | execution | Chi tiết chuyến: xe, đơn, địa chỉ, hàng | T | /driver/ | /driver/trips/{id} | P0 |
| DRV-TRIP-003 | Driver | execution | Nhận, từ chối chuyến (BR-29) | T | /driver/ | TRIP_ACCEPTED/REJECTED | P0 |
| DRV-TRIP-004 | Driver | execution | Bắt đầu chuyến: km đầu, ảnh (BR-14) | T | /driver/ | TRIP_STARTED | P0 |
| DRV-TRIP-005 | Driver | execution | Kết thúc chuyến: km cuối, ảnh | T | /driver/ | TRIP_COMPLETED | P0 |
| DRV-TRIP-006 | Driver | execution | Đổi thứ tự, bỏ qua điểm (BR-11) | T | /driver/ | STOPS_REORDERED, STOP_SKIPPED | P2 |
| DRV-NAV-001 | Driver | UI | Dẫn đường bằng Google Maps (DRV-03) | T | /driver/ | - | P3 |
| DRV-STP-001 | Driver | execution | Mốc tại điểm: đến, làm hàng, rời (DRV-04, BR-10) | T | /driver/ | STOP_* | P0 |
| DRV-POD-001 | Driver | execution | Bằng chứng: ảnh, chữ ký, người nhận, pallet (DRV-05, BR-12, BR-33) | T | /driver/ | TASK_COMPLETED, /driver/uploads | P0 |
| DRV-EXC-001 | Driver | execution | Ngoại lệ, giao thất bại (DRV-06, BR-13) | T | /driver/ | TASK_ISSUE_REPORTED, TASK_FAILED | P1 |
| DRV-SOS-001 | Driver | execution | SOS và sự cố (DRV-08) | T | /driver/ | SOS_RAISED, INCIDENT_REPORTED | P0 |
| DRV-WB-001 | Driver | dispatch | Xem giấy vận tải | T | /driver/ | /driver/trips/{id} | P2 |
| DRV-SYNC-001 | Driver | execution | Hàng chờ, đồng bộ, trạng thái, thử lại (DRV-09, BR-15) | T | /driver/ | /driver/events:batch | P0 |
| DRV-SYNC-002 | Driver | execution | Xung đột, chuyến bị đổi/huỷ khi offline (BR-16) | T | /driver/ | events:batch | P0 |
| DRV-SYNC-003 | Driver | execution | Sự kiện bị từ chối, bàn giao khi đổi người, ảnh mất | T | /driver/ | /driver/events/undeliverable | P2 |
| DRV-PWA-001 | Driver | PWA | Service worker, mở khi offline, cache | T | /driver/ | - | P0 |
| DRV-PWA-002 | Driver | PWA | Hướng dẫn cài đặt, cập nhật bắt buộc | T | /driver/ | - | P3 |
| DRV-NTF-001 | Driver | notification | Thông báo đẩy (Web Push) | T | /driver/ | /driver/push-subscriptions | P2 |
| DRV-LOC-001 | Driver | tracking | Ghi vị trí khi trong ca và có đồng ý | T | /driver/ | LOCATION_SAMPLES | P1 |
| DRV-SEC-001 | Driver | security | Cô lập dữ liệu giữa tài xế | T | - | /driver/* | P0 |
