# 04. Kiểm thử Admin Web

Ngày 2026-12-26. Trình duyệt thật (Playwright/Chromium), http://localhost:5173, dữ liệu trong DB kiểm thử (`tms_qa`, `tms_e2e2`). Thao tác ghi được đối chiếu với DB.

Tổng 36 ca: **27 PASS, 9 FAIL, 0 BLOCKED**.

Ngoài các ca dưới đây: quét 27 đường dẫn × 4 vai (menu, trang bị từ chối, console, tràn ngang ở 1440px: không trang nào tràn) trong `evidence/ui-crawl.json`; liệt kê nút thao tác theo vai trong `evidence/ui-buttons.json`; trạng thái lỗi từng trang trong `evidence/ui-api-error-states*.json`.

Phạm vi: thao tác ghi qua giao diện được kiểm cho khách hàng, địa điểm, xe, tài khoản, đơn, chuyến, việc cần xử lý. Sửa/lưu trữ trên giao diện của hợp đồng, nhà xe, loại xe, tài xế, lý do, tham số, vai trò, chứng từ, chốt kỳ được kiểm ở tầng API (báo cáo 07) và bằng 24 luồng Playwright của dự án (06), không thao tác tay trên giao diện trong đợt này.

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| UI-AUTH-001 | ADM-AUTH-001 | Đăng nhập sai mật khẩu: báo lỗi, ở lại trang đăng nhập | FAIL | [BUG-003](bugs/BUG-003.md). thông báo sai nội dung khi nhập sai mật khẩu: Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại. |
| UI-AUTH-002 | ADM-AUTH-001 | Form đăng nhập để trống: hiện lỗi validation, không gọi API | PASS | Vui lòng nhập số điện thoại / Vui lòng nhập mật khẩu |
| UI-AUTH-003 | ADM-AUTH-002 | Đăng xuất rồi mở lại trang bảo vệ: bị đưa về đăng nhập | PASS |  |
| UI-AUTH-004 | ADM-AUTH-003 | Mất phiên khi đang thao tác: chuyển về đăng nhập | PASS |  |
| UI-MDM-001 | ADM-MDM-002 | Tạo khách hàng: để trống thì báo lỗi ở từng trường | PASS | Vui lòng nhập mã / Vui lòng nhập tên |
| UI-MDM-002 | ADM-MDM-002 | Tạo khách hàng qua giao diện, bấm đúp chỉ tạo một bản ghi, khớp DB | PASS |  |
| UI-MDM-003 | ADM-MDM-002 | Tìm kiếm khách hàng và trạng thái rỗng | PASS |  |
| UI-MDM-004 | ADM-MDM-002 | Mã khách hàng trùng: hiện thông báo lỗi, không tạo thêm | PASS | Vui lòng kiểm tra lại thông tin Mã khách hàng đã tồn tại |
| UI-MDM-005 | ADM-MDM-002 | Phân trang danh sách khách hàng | PASS |  |
| UI-ORD-001 | ADM-ORD-001 | Lưu đơn khi chưa nhập gì: báo lỗi, không tạo đơn | PASS | Vui lòng chọn khách hàng. / Chọn bên gửi/nhận, địa điểm hoặc nhập địa chỉ. / Chọn bên gửi/nhận, địa điểm hoặc nhập địa chỉ. |
| UI-ORD-002 | ADM-ORD-001 | Tạo đơn 2 điểm qua giao diện, kiểm tra DB | PASS | DH-2612-00161/UNASSIGNED/800.00 |
| UI-ORD-003 | ADM-ORD-002 | Tìm đơn vừa tạo trong danh sách và mở chi tiết | PASS |  |
| UI-DSP-001 | ADM-DSP-001 | Chọn đơn và tạo chuyến từ bảng điều phối | PASS | CX-2612-00116/DRAFT |
| UI-DSP-002 | ADM-DSP-002 | Gán xe và tài xế cho chuyến qua giao diện | PASS | DRAFT/t/t |
| UI-DSP-003 | ADM-DSP-003 | Gửi chuyến cho tài xế qua giao diện | PASS | CX-2612-00116 DISPATCHED |
| UI-ORD-004 | ADM-ORD-001 | Kế toán/Giám đốc (không có order.write) không được mở form tạo đơn | FAIL | [BUG-006](bugs/BUG-006.md). ACCOUNTANT: form mở và nút Lưu bật; khi lưu: Bạn không có quyền thực hiện thao tác này. ; http=403 POST /api/v1/orders // DIRECTOR: form mở và nút Lưu… |
| UI-ERR-001 | ADM-ORD-002 | API danh sách đơn lỗi 500: hiện trạng thái lỗi, không báo "trống" | PASS | t cả khách hàng Hệ thống gặp sự cố tạm thời. Vui lòng thử lại sau. Mã đơn	Mã tham chiếu của khách	Khách hàng	Loại đơn	Trạng thái	Khối lượng (kg)	Tạo l… |
| UI-MDM-006 | ADM-MDM-005 | Trang Địa điểm không phát sinh lỗi console | FAIL | [BUG-014](bugs/BUG-014.md). rows=20; Error: This library called use() to suspend in a previous render but did not call use() when it finished. This indicates an incorrect use of … |
| UI-MAP-001 | ADM-MAP-001 | Bản đồ đội xe không hiện thông tin kỹ thuật cho người dùng cuối | FAIL | [BUG-015](bugs/BUG-015.md). Chưa cấu hình nền bản đồ PMTiles (VITE_PMTILES_URL): đang hiển thị lưới toạ độ nội bộ theo ADR-09. |
| UI-DSP-004 | ADM-DSP-007 | Tiêu đề việc cần xử lý không chứa mã enum nội bộ | FAIL | [BUG-012](bugs/BUG-012.md). Thường Chuyến CX-2612-00110 chờ duyệt sửa ODOMETER_END Mở chuyến 26/12/2026 10:38 Chưa xử lý Nhận việc Đóng việc |
| UI-ERR-002 | ADM-DSP-001 | API điều phối mất kết nối (phiên vẫn đọc được): hiện trạng thái lỗi | FAIL | [BUG-004](bugs/BUG-004.md). không có thông báo lỗi: An Logistics TMS Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế … |
| UI-ERR-003 | ADM-AUTH-003 | Không kiểm tra được phiên (mất mạng lúc mở trang): có thông báo và cách thử lại | FAIL | [BUG-013](bugs/BUG-013.md). sau 30s vẫn chỉ hiện: Đang kiểm tra phiên đăng nhập... |
| UI-RBAC-001 | ADM-ROL-001 | ADMIN: menu không có và truy cập thẳng URL bị từ chối (/corrections) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Danh mục Loại xe Khách hàng Hợp đồn… |
| UI-RBAC-002 | ADM-ROL-001 | DISPATCHER: menu không có và truy cập thẳng URL bị từ chối (/users, /roles, /audit-log, /device-mappings) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Sửa số liệu Danh mục Loại xe Khách … |
| UI-RBAC-003 | ADM-ROL-001 | ACCOUNTANT: menu không có và truy cập thẳng URL bị từ chối (/users, /roles, /device-mappings) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Sửa số liệu Danh mục Loại xe Khách … |
| UI-RBAC-004 | ADM-ROL-001 | DIRECTOR: menu không có và truy cập thẳng URL bị từ chối (/users, /roles, /device-mappings, /corrections) | PASS | menu: Trang chủ Điều hành Đơn hàng Đơn định kỳ Điều phối Bản đồ đội xe Chứng từ gốc Đối soát Báo cáo Giờ ca tài xế Danh mục Loại xe Khách hàng Hợp đồn… |
| UI-USR-001 | ADM-USR-001 | Tạo tài khoản qua giao diện, khớp DB | PASS |  |
| UI-FLT-001 | ADM-FLT-001 | Tạo xe qua giao diện, khớp DB | PASS |  |
| UI-MDM-007 | ADM-MDM-005 | Tạo địa điểm qua giao diện (ghim bản đồ, toạ độ), khớp DB | PASS | 10.8231/106.6297 |
| UI-ORD-005 | ADM-ORD-009 | Xuất Excel danh sách đơn từ giao diện | PASS | 01a2b0aa-f65b-7837-9f90-ddd1d339295f.xlsx 4523 byte |
| UI-RPT-001 | ADM-RPT-001 | Báo cáo vận hành hiển thị số liệu khớp DB (chuyến hoàn thành) | PASS | UI=5 DB=5 |
| UI-FIN-001 | ADM-FIN-001 | Mở kỳ bảng kê và xem dòng | PASS |  |
| UI-DOC-001 | ADM-DOC-001 | Danh sách chứng từ gốc tải được và lọc theo mã đơn không tồn tại cho trạng thái rỗng | PASS |  |
| UI-DSP-005 | ADM-DSP-007 | Nhận và đóng một việc cần xử lý, khớp DB | PASS | CLOSED/3 OPEN/8 => CLOSED/4 OPEN/7 |
| UI-NAV-001 | ADM-HOME-001 | URL không tồn tại: trang báo lỗi tiếng Việt, có đường về | FAIL | [BUG-016](bugs/BUG-016.md). chỉ hiện: Not Found |
| UI-ERR-004 | ADM-MDM-001 | API trả 500: trang danh sách phải báo lỗi (không chỉ "Trống") | FAIL | [BUG-004](bugs/BUG-004.md). không báo lỗi: /vehicle-types /customers /contracts /locations /carriers /vehicles /drivers /users /roles /reason-codes /audit-log |
