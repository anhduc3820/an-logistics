# P15 · Bảng kê, sửa số liệu, chốt kỳ có phiên bản

> Đợt 6 · Chức năng: RPT-01, RPT-02 · BR-22, BR-23, BR-24, BR-25 · Cần xong trước: P14 · Nhánh gợi ý: `feat/RPT-01-*`, `feat/RPT-02-*`, `feat/DSP-01-corrections`

## Mục tiêu

Kế toán xem bảng kê theo khách và kỳ (dựng hoàn toàn từ sự kiện, không gọi `order`/`dispatch`), duyệt lần sửa số liệu vượt ngưỡng, xuất Excel/PDF theo mẫu đã duyệt, chốt kỳ thành phiên bản bất biến, đề nghị mở lại để Ban giám đốc duyệt.

## Đọc trước (bắt buộc)

- `docs/adr/ADR-13-bang-ke-rieng-va-phien-ban-bat-bien.md`, `ADR-17-xuat-pdf.md`
- `docs/02-nghiep-vu.md` BR-22…BR-25; § Dữ kiện phát sinh
- `docs/03-co-so-du-lieu.md` § Đối soát (`settlement`), § Quyền cơ sở dữ liệu (`statement_versions` chỉ `SELECT, INSERT`)
- `docs/dinh-chinh-dac-ta.md` Đ-05 (`dispatch.corrections` có `check` không tự duyệt, `settlement.period_reopen_requests`, `settlement.photo_links`), Đ-07, Đ-08 (vì sao `settlement` giữ bản sao dòng và nhận đủ 5 sự kiện), Đ-14 (quy tắc kỳ theo hợp đồng), Đ-15, Đ-25 (`/p/{code}`)
- `docs/04-api-su-kien.md` § Theo dõi, chứng từ, đối soát, báo cáo (`/settlement/…`, `/p/{code}`), § Đơn hàng và điều phối (`/trips/{id}/corrections`, `/corrections/{id}/approve`), § Sự kiện (`OrderCompleted`, `OrderCancelled`, `StopTaskCompleted`, `TripCompleted`, `BillableFactsRecorded`, `CorrectionRequested`, `CorrectionApplied`, `PaperworkStatusChanged`, `PeriodClosed`, `PeriodReopenRequested`, `PeriodReopened`)
- `docs/01-kien-truc.md` đoạn về `settlement` dưới § Danh sách phân hệ
- `docs/bao-cao-cong-nghe.md` § 4.6 (RPT-01, RPT-02)
- Kết quả duyệt mẫu bảng kê ở M3 (P08-T08)

## Task

### P15-T01 · Dòng bảng kê dựng từ sự kiện, xếp kỳ (BR-23)

- Migration `settlement.settlement_periods`, `statement_lines`, `period_reopen_requests`, `photo_links`.
- Listener idempotent cho `OrderCompleted`, `OrderCancelled`, `StopTaskCompleted`, `TripCompleted`, `BillableFactsRecorded` (bỏ qua bản có `revision` cũ hơn), `CorrectionApplied` (cờ `edited`), `PaperworkStatusChanged`; dòng mang cờ `backfilled`, `edited`, `late_entry`.
- `PeriodAssigner` (domain): xếp đơn vào kỳ theo quy tắc hợp đồng (đọc qua `MasterdataApi`, dùng `PeriodCalculator`), mặc định theo ngày giờ Việt Nam hoàn thành điểm giao cuối; đơn không hợp đồng dùng `settlement.default_period_type`, `settlement.default_assignment_rule`; kỳ đã chốt → vào kỳ kế tiếp, cờ `late_entry`.
- Kiểm thử: `BR23_assignsByLastDeliveryDateVietnamTime`, `BR23_closedPeriodGoesToNextWithLateEntry`, `BR23_usesContractCutoffDay`; sự kiện phát lại không nhân đôi dòng; bản `revision` cũ bị bỏ qua.

### P15-T02 · Sửa số liệu sau hoàn thành (BR-22)

- `dispatch.corrections`; `POST /trips/{id}/corrections` (`trip.edit_completed`): chỉ khi kỳ chưa chốt, bắt buộc lý do nhóm `EDIT`; km hoặc thời gian chờ đổi quá `edit.approval_threshold_pct` → `PENDING_APPROVAL` + `CorrectionRequested` (WorkItem `EDIT_APPROVAL`, báo Kế toán), không thì `APPLIED` + `CorrectionApplied`.
- `POST /corrections/{id}/approve`, `/reject` (`edit.approve`); người duyệt trùng người đề nghị → 403 `FORBIDDEN` (kiểm trong domain và ràng buộc DB Đ-15).
- `execution` nhận `CorrectionApplied`, tính lại dữ kiện, phát `BillableFactsRecorded` với `revision + 1`.
- Kiểm thử: `BR22_requiresReason`, `BR22_overThresholdNeedsApproval`, `BR22_underThresholdAppliesImmediately`, `BR22_selfApprovalForbidden`, `BR22_blockedWhenPeriodClosed`.

### P15-T03 · Chốt kỳ, phiên bản, mở lại (BR-24, BR-25)

- `POST /settlement/periods/{id}/close` (`period.close`): chép toàn bộ dòng thành JSONB, checksum SHA-256 trên JSON chuẩn hoá, ghi `statement_versions` phiên bản N (bất biến bằng quyền DB), phát `PeriodClosed`.
- `order` và `dispatch` nghe `PeriodClosed`/`PeriodReopened` để khoá/mở sửa dữ liệu thuộc kỳ → 422 `PERIOD_CLOSED`.
- `POST /settlement/periods/{id}/reopen-requests` (`period.reopen.request`, lý do nhóm `REOPEN`), `/reopen-requests/{id}/approve` (`period.reopen.approve`; người đề nghị không tự duyệt, kiểm cả ở DB); chốt lại tạo phiên bản N+1, bản cũ giữ nguyên.
- `GET /settlement/periods/{id}/versions`, `/versions/{a}/diff/{b}` so sánh theo từng `orderId`.
- Kiểm thử: `BR24_closedPeriodBlocksOrderEdit`, `BR24_closedPeriodBlocksTripCorrection`, `BR24_versionIsImmutable`, `BR25_requesterCannotApprove`, `BR25_reopenAndCloseCreatesNextVersion`, `BR25_oldVersionUnchanged`.

### P15-T04 · Xuất bảng kê và đường dẫn ảnh (RPT-01)

- Bước đầu: chốt thư viện PDF theo `docs/adr/ADR-17-xuat-pdf.md` § Tiêu chí chọn (thử với một bảng kê 1 khách 1 tháng và một giấy vận tải); ghi § Kết quả theo quy trình ADR, **chủ dự án duyệt**.
- Mỗi mẫu đã duyệt ở M3 là một lớp `StatementTemplate`; `GET /settlement/periods/{id}/export?template=&format=xlsx|pdf` (`statement.export`) chạy nền qua `export_jobs`.
- `/p/{code}` ngoài `/api` (`@PublicEndpoint`, 30 lần/phút/IP): mã ngẫu nhiên ≥ 128 bit trong `photo_links` hạn `statement.photo_link_days`; trả 302 tới URL S3 ký sẵn 5 phút; hết hạn hoặc không tồn tại đều 404 như nhau.
- `POST /settlement/periods/{id}/customer-confirmation` (`statement.manage`).
- Kiểm thử: xuất một khách một tháng dưới 1 phút (NFR); `/p/` vượt giới hạn → 429; mã sai và mã hết hạn trả cùng một phản hồi; gọi không đăng nhập vẫn được (`EndpointPermissionIT` của P02 chỉ phủ `/api/v1/**` nên không kiểm đường dẫn này).

### P15-T05 · Màn hình đối soát

- `GET /settlement/periods`, `/settlement/periods/{id}/lines` (`statement.read`) nếu chưa có từ T01.
- Danh sách kỳ, dòng bảng kê có cột cờ (`edited`, `backfilled`, `late_entry`); xuất chạy nền; chốt kỳ; đề nghị và duyệt mở lại; lịch sử và so sánh phiên bản; danh sách lần sửa chờ duyệt.
- Playwright luồng 8 (đủ: chuyến thuê ngoài và nhập bù hiện trên bảng kê với cờ) và luồng 9 (chốt kỳ, sửa đơn bị chặn, đề nghị mở lại, Ban giám đốc duyệt, chốt lại ra phiên bản 2).

## Tiêu chí ra phase

- [ ] BR-22…BR-25 có ca đúng và vi phạm.
- [ ] Đổi dữ liệu vận hành sau khi chốt không làm đổi phiên bản đã chốt (kiểm thử).
- [ ] Playwright luồng 8, 9 xanh.

## Điểm chặn / câu hỏi

- **Chỗ tài liệu chưa nói (hỏi chủ dự án trước P15-T03):** bảng `ordering.orders` và `dispatch.trips` ở tab 3 chưa có cột "khoá kỳ", và tab 4 chưa ghi `PeriodClosed` mang danh sách đơn/chuyến nào. Cần chốt (vd. `PeriodClosed` mang `orderIds[]`, `tripIds[]`, hai bảng thêm cột `locked_period_id`) rồi sửa tab 3, tab 4 và thêm Đ-xx trong cùng PR.
- Mẫu bảng kê đã duyệt (M3); ADR-17.
