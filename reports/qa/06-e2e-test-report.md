# 06. Kiểm thử xuyên hệ thống

Ngày 2026-12-26.

Tổng 8 ca: **8 PASS, 0 FAIL, 0 BLOCKED**.

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| E2E-001 | ADM-ORD-001 | Admin UI: tạo đơn → tạo chuyến → gán xe, tài xế → gửi chuyến | PASS | DH-2612-00174 CX-2612-00127 DISPATCHED |
| E2E-002 | DRV-TRIP-002 | Tài xế nhận đúng chuyến và đúng dữ liệu vừa tạo; nhận và bắt đầu chuyến | PASS | IN_PROGRESS/PICKING_UP |
| E2E-003 | DRV-SYNC-003 | Mất phản hồi sau khi máy chủ đã nhận: gửi lại không tạo bản ghi trùng | PASS | phản hồi bị cắt 2 lần, không trùng, tự gửi lại xong sau 67s |
| E2E-004 | DRV-TRIP-005 | Giao hàng, kết thúc chuyến; Admin thấy trạng thái hoàn thành | PASS | COMPLETED/DONE |
| E2E-005 | ADM-FIN-001 | Dữ liệu đối soát có đúng đơn vừa giao (kế toán) | PASS | statement_lines=1 |
| E2E-006 | ADM-DOC-001 | Đối chiếu ảnh bằng chứng: DB proofs ↔ đối tượng RustFS (sha256, dung lượng) | PASS | 5 ảnh khớp sha256 |
| E2E-007 | ADM-SYS-001 | Sự kiện miền (outbox) được xử lý hết | PASS | 0/3664 |
| E2E-008 | ADM-SYS-001 | Redis: khoá đúng tiền tố, không chứa dữ liệu cá nhân | PASS | 118 khoá; tiền tố: ['hau', 'tms:qa:cache:compliance-doc-types', 'tms:qa:cache:customer-proof-rules', 'tms:qa:cache:geocode', 'tms:qa:cache:license-cla… |

## Năm kịch bản yêu cầu

| Kịch bản | Cách kiểm | Kết quả |
|---|---|---|
| 1. Giao hàng trọn vòng Admin → Tài xế → DB | E2E-001…005: đơn `DH-2612-00174`, chuyến `CX-2612-00127`; đơn `DONE`, chuyến `COMPLETED`, có 1 dòng bảng kê | PASS |
| 2. Phân quyền theo vai, tài xế gọi API bị cấm | Ma trận 161 thao tác × 6 tác nhân; UI-RBAC; TC-DRV-003 | PASS (kèm BUG-006, BUG-008) |
| 3. Trạng thái nghiệp vụ sai | TC-DSP-003…007, TC-ORD-007/008, TC-FIN-003, TC-DRV-015 | PASS |
| 4. Sự cố mạng, gửi lại, chống trùng | UI-DRV-006…009, E2E-003 (cắt phản hồi 2 lần, tự gửi lại sau khoảng 67 giây, không trùng) | PASS, trừ BUG-005 và BUG-004 |
| 5. Nhất quán UI/API/DB/Redis/RustFS | E2E-006…008: 5 ảnh khớp sha256; outbox 3664/3664 hoàn tất; 118 khoá Redis không có tên, số điện thoại tài xế | PASS |

## Bộ Playwright có sẵn của dự án

`frontend/e2e`, chạy với Google Chrome đã cài, cấu hình `evidence/ui-scripts/playwright.qa.config.js`, DB mới seed `tms_e2e2`: **24/24 PASS** (`evidence/logs/playwright.log`).

Lần chạy đầu có 5 ca trượt do cách dựng môi trường của đợt kiểm (seed sau khi backend đã chạy nên chính sách quyền chưa nạp; app tài xế chạy bằng dev server nên không có service worker): `evidence/logs/playwright-run1-seed-sau-khi-chay.log`. Dựng lại đúng thì đạt cả 24.
