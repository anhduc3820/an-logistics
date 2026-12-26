# 11. Báo cáo QA tổng kết — TMS An Logistics Vina

Ngày 2026-12-26 · nhánh `master` (`fc9bcf8`) · chỉ môi trường local · không sửa mã nguồn.

> **Cập nhật sau khi sửa lỗi (2026-12-26, nhánh `fix/qa-2026-12-26-bugs`, chưa merge).** 15 lỗi đã sửa và kiểm lại, BUG-007 sửa một phần. Số liệu bên dưới là của đợt kiểm ban đầu, giữ nguyên. Kết quả kiểm lại: backend 1249 test đơn vị và 1345 test tích hợp đạt; Playwright 24/24; bộ kiểm API chỉ còn TC-API-001 và TC-API-002 trượt (BUG-007). Bằng chứng: `evidence/retest/`, từng lỗi ở [10-bug-summary.md](10-bug-summary.md).

## A. Tóm tắt điều hành

Các luồng nghiệp vụ chính chạy được từ đầu đến cuối: tạo đơn, điều phối, tài xế thực hiện (kể cả ngoại tuyến), hoàn thành, vào bảng kê, chốt kỳ. Không tìm thấy lỗi Critical hay High, không tìm thấy vượt quyền hay ghi trùng dữ liệu.

Có **16 lỗi: 5 Medium, 11 Low**. Ba lỗi nên sửa trước khi đưa người dùng thật vào (P1):

- [BUG-004](bugs/BUG-004.md): API lỗi mà trang hiện "Trống" hoặc số 0.
- [BUG-005](bugs/BUG-005.md): thao tác tài xế mất nếu app đóng khi đang chờ GPS.
- [BUG-002](bugs/BUG-002.md): đơn nhận toạ độ sai và lưu thành vị trí khác.

Kết luận phát hành: **TESTING INCOMPLETE** (mục L).

## B. Trạng thái môi trường

Backend, Admin, Driver, PostgreSQL 18.6 + PostGIS 3.6.4, Redis, RustFS đều chạy được. Chi tiết và giới hạn: [02-environment-status.md](02-environment-status.md). Dữ liệu kiểm thử ghi vào ba DB riêng (`tms_qa`, `tms_e2e`, `tms_e2e2`); DB demo `tms` không bị đụng. Ảnh và tệp xuất của đợt kiểm nằm trong bucket RustFS local dùng chung.

## C. Độ phủ tính năng

| Application | Total | Pass | Fail | Blocked | Not Tested | Coverage | Pass rate |
|---|---|---|---|---|---|---|---|
| Admin Web | 55 | 32 | 23 | 0 | 0 | 100.0% | 58.2% |
| Driver PWA | 25 | 19 | 3 | 1 | 2 | 88.0% | 86.4% |
| Tổng | 80 | 51 | 26 | 1 | 2 | 96.2% | 66.2% |

Coverage = (Pass + Fail) / Total. Pass rate = Pass / (Pass + Fail). Một tính năng là FAIL khi có ít nhất một lỗi đang mở chạm tới nó, kể cả lỗi chung. Nếu không tính hai lỗi chung BUG-004 và BUG-008 thì pass rate là 75.3%. PASS có nghĩa các ca đã chạy đều đạt, không có nghĩa mọi trường hợp đã được thử.

## D. Kết quả kiểm thử

| Category | Total | Passed | Failed | Blocked |
|---|---|---|---|---|
| Admin Web (giao diện) | 36 | 27 | 9 | 0 |
| Driver PWA (giao diện) | 15 | 14 | 1 | 0 |
| Backend API | 97 | 90 | 7 | 0 |
| Integration / E2E (đợt này) | 8 | 8 | 0 | 0 |
| Playwright có sẵn của dự án | 24 | 24 | 0 | 0 |
| Security (chọn từ các nhóm trên) | 23 | 23 | 0 | 0 |
| Offline (chọn từ các nhóm trên) | 10 | 9 | 1 | 0 |
| Ma trận quyền (ô) | 966 | 677 | 289 | 0 |
| Frontend unit (`pnpm verify`) | 478 | 478 | 0 | 0 |
| Backend unit (`mvnw verify`) | 1234 | 1234 | 0 | 0 |
| Backend integration `*IT` (`mvnw verify`) | 1342 | 1342 | 0 | 0 |

Hai dòng Security và Offline là tập con, không cộng thêm vào tổng. 289 ô ma trận không đạt gồm 284 ô trả 400/422 thay vì 403 (BUG-008) và 5 ô trả 500 (BUG-001).

`mvnw verify` chạy trong container JDK 25 trên bản sao tạm (kèm `frontend/packages`): BUILD SUCCESS, Spotless và ngưỡng JaCoCo đạt, `api/openapi.yaml` sinh ra không khác bản trong repo (`evidence/logs/mvn-verify.log`). Test `VietmapGeocodingProviderTest.reverseReturnsTheNearestAddressAtThePinnedPoint` không ổn định: đạt ở lần chạy 1 và 3, trượt ở lần 2 (`evidence/logs/mvn-verify-run2-vietmap-fail.log`); đây là vấn đề của bộ test, chưa rõ nguyên nhân. `pnpm verify`: lint 0 lỗi (1 cảnh báo), typecheck, test, build đạt.

## E. Thống kê lỗi

| Critical | High | Medium | Low | Total |
|---|---|---|---|---|
| 0 | 0 | 5 | 11 | 16 |

Danh sách: [10-bug-summary.md](10-bug-summary.md).

## F. Vấn đề nghiệp vụ đáng chú ý

| Mảng | Tình trạng |
|---|---|
| Đơn hàng | Vòng đời, tách, huỷ, định kỳ đạt. Toạ độ sai được nhận (BUG-002). |
| Điều phối | BR-07/08/09, máy trạng thái, chuyển chuyến đạt. Bảng điều phối hiện số 0 khi mất mạng (BUG-004). |
| Chuyến và tài xế | BR-10…19, 27…29 đạt ở tầng API. Mất thao tác khi chờ GPS (BUG-005). |
| Giao hàng, bằng chứng | Ảnh, chữ ký, pallet lên S3, sha256 khớp. |
| Đối soát, tài chính | BR-20, 22…25 đạt; phiên bản bảng kê không xoá được. Mẫu bảng kê lạ được nhận (BUG-011). |
| Nhất quán dữ liệu | UI/API/DB/RustFS khớp ở các ca đã đối chiếu; outbox hoàn tất hết. |
| Phân quyền | Không thấy vượt quyền; cô lập tài xế đạt (404). Lỗi nhỏ: BUG-006, BUG-008. |

## G. Đánh giá Admin Web

Menu theo vai đúng ma trận, form chính có kiểm tra dữ liệu, bấm đúp không tạo trùng, không tràn ngang ở 1440px. Yếu nhất là xử lý lỗi: nhiều trang coi lỗi tải như dữ liệu rỗng (BUG-004), câu lỗi đăng nhập sai (BUG-003), treo khi mất mạng lúc mở (BUG-013).

## H. Đánh giá Driver PWA

Luồng ca, chuyến, điểm, bằng chứng, SOS, ngoại tuyến hoạt động tốt trên Chromium giả lập; màn 360px và chữ to không vỡ. Cần xử lý BUG-005 và phải thử trên điện thoại thật.

## I. Đánh giá bảo mật

Xác thực bắt buộc, CSRF, cookie HttpOnly/SameSite, khoá sau nhiều lần sai, thu hồi phiên, đổi mật khẩu bắt buộc, cô lập tài xế và URL ký sẵn đều đạt. Chi tiết và phần chưa kiểm: [08-security-test-report.md](08-security-test-report.md).

## J. Đánh giá ngoại tuyến

Hàng chờ bền qua tải lại, đồng bộ lại không trùng kể cả khi mất phản hồi, xung đột thành việc cần xử lý. Điểm yếu: BUG-005. Chi tiết: [09-offline-test-report.md](09-offline-test-report.md).

## K. Thứ tự sửa đề xuất

| Mức | Ý nghĩa | Lỗi |
|---|---|---|
| P0 | Sửa ngay, chặn phát hành | Không có |
| P1 | Sửa trước khi người dùng thật dùng | BUG-004, BUG-005, BUG-002 |
| P2 | Đợt kế tiếp | BUG-001, 003, 006, 007, 008, 010, 013 |
| P3 | Khi thuận tiện | BUG-009, 011, 012, 014, 015, 016 |

## L. Sẵn sàng phát hành: TESTING INCOMPLETE

Phần chạy được trên local không có lỗi Critical/High. Chưa thể kết luận sẵn sàng phát hành vì những phần sau chưa kiểm được:

- Thiết bị Android/iOS thật: cài đặt PWA, camera, GPS, lưu trữ, pin, mạng thật.
- Web Push (thiếu VAPID), Vietmap, nhà cung cấp GPS, SES: chỉ chạy bản giả lập.
- Staging/production: TLS, Caddy, header bảo mật, IAM/S3, sao lưu và khôi phục.
- Tải (k6), nhiều máy chủ ngoài phạm vi bộ IT, bản đồ PMTiles.
- Nhiều thao tác sửa/lưu trữ trên giao diện Admin mới được kiểm ở tầng API (báo cáo 04).

## Ghi chú về cách làm

- Kịch bản kiểm thử nằm trong `evidence/api/scripts/` và `evidence/ui-scripts/`. Một số lần chạy đầu trượt do kịch bản hoặc cách dựng môi trường của đợt kiểm (tên trường, selector, CORS cổng 4173, seed sau khi backend chạy, bản sao thiếu `frontend/packages`); đã sửa phía kiểm thử rồi chạy lại, kết quả trên là của lần chạy đúng.
- Mật khẩu tài khoản kiểm thử đã được che trong thư mục báo cáo. Hai tệp Playwright trace của Driver có chứa mật khẩu nên được chuyển ra khỏi `reports/`.
- Đợt kiểm đổi tạm tham số, quyền vai trò và gắn thiết bị trong `tms_qa`, rồi khôi phục.

## Phụ lục A. Trạng thái từng tính năng

| Feature | Tên | Trạng thái | Bằng chứng / lỗi |
|---|---|---|---|
| ADM-AUTH-001 | Đăng nhập, sai mật khẩu, khoá tạm (PLT-01) | FAIL | BUG-003 |
| ADM-AUTH-002 | Đăng xuất, giữ phiên, hết phiên | PASS | UI-AUTH-003, TC-AUTH-004, TC-AUTH-005, TC-AUTH-006, TC-AUTH-007 |
| ADM-AUTH-003 | Đổi mật khẩu, buộc đổi lần đầu (Đ-67) | FAIL | BUG-013 |
| ADM-AUTH-004 | Phân quyền menu, route, API (PLT-02) | FAIL | BUG-008 |
| ADM-HOME-001 | Trang chủ: chuyến, việc cần xử lý, giấy tờ sắp hạn | FAIL | BUG-016 |
| ADM-USR-001 | Danh sách, tạo, sửa, khoá người dùng | FAIL | BUG-004 |
| ADM-USR-002 | Đặt lại mật khẩu, xem và thu hồi phiên | PASS | TC-AUTH-011 |
| ADM-ROL-001 | Vai trò: xem, sửa quyền, lưu trữ | FAIL | BUG-004 |
| ADM-SET-001 | Tham số hệ thống (PLT-05) | PASS | TC-SET-001, TC-SET-002 |
| ADM-SET-002 | Danh mục lý do | FAIL | BUG-004, BUG-007 |
| ADM-AUD-001 | Nhật ký thao tác, lọc, phạm vi đối soát (PLT-04) | FAIL | BUG-004 |
| ADM-SYS-001 | Sự kiện nội bộ lỗi, phát lại | PASS | TC-SYS-001, E2E-007, E2E-008 |
| ADM-MDM-001 | Loại xe (MDM-01) | FAIL | BUG-004, BUG-007 |
| ADM-MDM-002 | Khách hàng và bên gửi/nhận (MDM-04) | FAIL | BUG-004, BUG-009 |
| ADM-MDM-003 | Cài đặt thông báo của khách (PLT-07) | PASS | TC-MDM-005 |
| ADM-MDM-004 | Hợp đồng và quy tắc kỳ (MDM-05) | FAIL | BUG-004, BUG-011 |
| ADM-MDM-005 | Địa điểm, geocoding, ghim bản đồ (MDM-06) | FAIL | BUG-004, BUG-007, BUG-014 |
| ADM-MDM-006 | Nhà xe thuê ngoài, xe và tài xế thuê (MDM-07) | FAIL | BUG-004, BUG-007 |
| ADM-FLT-001 | Hồ sơ xe (MDM-02) | FAIL | BUG-004 |
| ADM-FLT-002 | Giấy tờ xe, loại giấy tờ | PASS | TC-FLT-002, TC-FLT-003 |
| ADM-FLT-003 | Trạng thái sẵn sàng của xe | PASS | TC-FLT-004 |
| ADM-FLT-004 | Hồ sơ tài xế (MDM-03) | FAIL | BUG-004 |
| ADM-FLT-005 | GPLX/giấy tờ và ngày nghỉ của tài xế | FAIL | BUG-010 |
| ADM-FLT-006 | Giấy tờ sắp hết hạn (FLM-01) | PASS | Playwright expiring-documents, TC-FLT-002 |
| ADM-FLT-007 | Gắn thiết bị GSHT (TRK-02) | PASS | TC-FLT-007 |
| ADM-FLT-008 | Xuất dữ liệu cá nhân tài xế | PASS | TC-FLT-008 |
| ADM-ORD-001 | Danh sách, tìm, lọc, xuất Excel (ORD-05) | FAIL | BUG-002, BUG-006 |
| ADM-ORD-002 | Tạo đơn (ORD-01, BR-01, BR-02) | FAIL | BUG-002 |
| ADM-ORD-003 | Sửa đơn, huỷ đơn (ORD-03, BR-04) | PASS | TC-ORD-006, TC-ORD-007 |
| ADM-ORD-004 | Tách đơn (ORD-02, BR-03) | PASS | TC-ORD-008 |
| ADM-ORD-005 | Hẹn lại, hoàn hàng (ORD-04, BR-05, BR-06) | PASS | Playwright shortfall-failed-reschedule |
| ADM-ORD-006 | Ảnh, tệp đính kèm đơn | PASS | TC-ORD-011 |
| ADM-ORD-007 | Đơn định kỳ (ORD-06, BR-31, BR-32) | FAIL | BUG-006 |
| ADM-ORD-008 | Đường dẫn theo dõi và trang khách /t/{code} (TRK-04) | FAIL | BUG-001 |
| ADM-ORD-009 | Email đã gửi cho khách (PLT-07) | PASS | UI-ORD-005, TC-NTF-002 |
| ADM-DSP-001 | Bảng điều phối, cập nhật trực tiếp SSE (DSP-03) | FAIL | BUG-004 |
| ADM-DSP-002 | Lập, sửa chuyến (DSP-01) | PASS | UI-DSP-002, TC-DSP-001, TC-DSP-002 |
| ADM-DSP-003 | Gán xe, tài xế có kiểm ràng buộc (DSP-02, BR-07..09) | PASS | UI-DSP-003, TC-DSP-003, TC-DSP-004, TC-DSP-005 |
| ADM-DSP-004 | Gửi, thu hồi, huỷ chuyến | PASS | TC-DSP-006, TC-DSP-007 |
| ADM-DSP-005 | Đổi xe, chuyển chuyến khi hỏng xe (DSP-04, BR-26) | PASS | TC-DSP-011 |
| ADM-DSP-006 | Chuyến xe thuê ngoài và nhập bù (DSP-05/06, BR-18) | PASS | TC-DSP-010 |
| ADM-DSP-007 | Việc cần xử lý: nhận, xử lý, đóng | FAIL | BUG-012 |
| ADM-DSP-008 | Sự kiện tài xế không gửi được (Đ-62) | PASS | TC-DRV-017 |
| ADM-DSP-009 | Giấy vận tải PDF | PASS | TC-DSP-008 |
| ADM-MAP-001 | Bản đồ đội xe trực tiếp (TRK-01) | FAIL | BUG-015 |
| ADM-COR-001 | Sửa số liệu sau hoàn thành, duyệt (BR-22) | PASS | TC-COR-001 |
| ADM-DOC-001 | Chứng từ gốc (DOC-01, BR-20) | PASS | UI-DOC-001, TC-DOC-001, E2E-006 |
| ADM-FIN-001 | Kỳ đối soát, dòng bảng kê (RPT-01, BR-23) | PASS | UI-FIN-001, E2E-005, TC-FIN-001 |
| ADM-FIN-002 | Chốt kỳ, phiên bản, so sánh (RPT-02, BR-24) | PASS | TC-FIN-002, TC-FIN-003 |
| ADM-FIN-003 | Đề nghị và duyệt mở lại kỳ (BR-25) | PASS | TC-FIN-006 |
| ADM-FIN-004 | Xuất bảng kê, ảnh /p/{code} | PASS | TC-FIN-005 |
| ADM-FIN-005 | Sai lệch sau chốt, chờ chứng từ, khách xác nhận (Đ-68) | PASS | TC-FIN-004 |
| ADM-RPT-001 | Báo cáo vận hành, KPI, xuất (RPT-03) | PASS | UI-RPT-001, TC-RPT-001, TC-RPT-002 |
| ADM-RPT-002 | Giờ ca tài xế | PASS | TC-RPT-003 |
| ADM-NTF-001 | Thông báo trong ứng dụng (PLT-03) | PASS | TC-NTF-001 |
| DRV-AUTH-001 | Đăng nhập, sai mật khẩu | PASS | UI-DRV-001, TC-DRV-001 |
| DRV-AUTH-002 | Đăng xuất (chặn khi còn việc chưa gửi), phiên 30 ngày | PASS | UI-DRV-011, Playwright driver-offline-sync |
| DRV-AUTH-003 | Buộc đổi mật khẩu lần đầu | NOT TESTED | Màn buộc đổi mật khẩu trên PWA chưa thao tác (API đạt ở TC-AUTH-008) |
| DRV-CNS-001 | Đồng ý xử lý dữ liệu vị trí (PLT-06, BR-28) | PASS | UI-DRV-002, TC-DRV-002 |
| DRV-SFT-001 | Ca làm việc: tự mở, kết thúc (DRV-01, BR-27) | FAIL | BUG-005 |
| DRV-TRIP-001 | Danh sách chuyến (DRV-02, BR-19) | PASS | UI-DRV-002, TC-DRV-004 |
| DRV-TRIP-002 | Chi tiết chuyến: xe, đơn, địa chỉ, hàng | PASS | UI-DRV-003, E2E-002, TC-DRV-004 |
| DRV-TRIP-003 | Nhận, từ chối chuyến (BR-29) | PASS | UI-DRV-004, TC-DRV-005 |
| DRV-TRIP-004 | Bắt đầu chuyến: km đầu, ảnh (BR-14) | PASS | UI-DRV-004 |
| DRV-TRIP-005 | Kết thúc chuyến: km cuối, ảnh | FAIL | BUG-005 |
| DRV-TRIP-006 | Đổi thứ tự, bỏ qua điểm (BR-11) | NOT TESTED | Bỏ qua điểm đạt (Playwright); đổi thứ tự chưa kiểm |
| DRV-NAV-001 | Dẫn đường bằng Google Maps (DRV-03) | PASS | Playwright driver-trip-execution |
| DRV-STP-001 | Mốc tại điểm: đến, làm hàng, rời (DRV-04, BR-10) | PASS | TC-DRV-010 |
| DRV-POD-001 | Bằng chứng: ảnh, chữ ký, người nhận, pallet (DRV-05, BR-12, BR-33) | PASS | UI-DRV-005, TC-DRV-006, TC-DRV-019 |
| DRV-EXC-001 | Ngoại lệ, giao thất bại (DRV-06, BR-13) | PASS | TC-DRV-011 |
| DRV-SOS-001 | SOS và sự cố (DRV-08) | PASS | UI-DRV-013, TC-DRV-013 |
| DRV-WB-001 | Xem giấy vận tải | PASS | UI-DRV-003, Playwright driver-trips |
| DRV-SYNC-001 | Hàng chờ, đồng bộ, trạng thái, thử lại (DRV-09, BR-15) | PASS | UI-DRV-007, UI-DRV-009, TC-DRV-007, TC-DRV-008, TC-DRV-016 |
| DRV-SYNC-002 | Xung đột, chuyến bị đổi/huỷ khi offline (BR-16) | FAIL | BUG-005 |
| DRV-SYNC-003 | Sự kiện bị từ chối, bàn giao khi đổi người, ảnh mất | PASS | E2E-003, TC-DRV-017 |
| DRV-PWA-001 | Service worker, mở khi offline, cache | PASS | UI-DRV-014, UI-DRV-015 |
| DRV-PWA-002 | Hướng dẫn cài đặt, cập nhật bắt buộc | PASS | UI-DRV-006 |
| DRV-NTF-001 | Thông báo đẩy (Web Push) | BLOCKED | Không có khoá VAPID và dịch vụ push thật |
| DRV-LOC-001 | Ghi vị trí khi trong ca và có đồng ý | PASS | TC-DRV-014 |
| DRV-SEC-001 | Cô lập dữ liệu giữa tài xế | PASS | TC-DRV-003 |
