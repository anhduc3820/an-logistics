# P15 · Bảng kê, sửa số liệu, chốt kỳ có phiên bản · Kế hoạch triển khai

> **Cho agent thực hiện:** dùng `/tms-phase P15-Tyy` (hoặc `superpowers:executing-plans`), TDD từng bước, đánh dấu ô khi xong.
> **Trạng thái: chủ dự án đã chốt Q1–Q4 ngày 2026-12-10, mã T01–T05 đã merge vào `master` (PR #71, 2026-12-11).**

**Mục tiêu:** Kế toán xem bảng kê theo khách và kỳ dựng hoàn toàn từ sự kiện, duyệt lần sửa số liệu vượt ngưỡng, xuất file, chốt kỳ thành phiên bản bất biến, mở lại có Ban giám đốc duyệt (BR-22…BR-25).

**Kiến trúc:** `settlement → masterdata, settings` (không gọi `order`, `dispatch`, `execution`); `order`, `dispatch` nghe `PeriodClosed`/`PeriodReopened`; `execution` nghe `CorrectionApplied`.

**Công nghệ:** như CLAUDE.md. Thư viện mới duy nhất là bộ chuyển HTML sang PDF, chọn ở T04 theo ADR-17.

## Ràng buộc chung

- Tên theo tab 2: `Correction`, `SettlementPeriod`, `StatementLine`, `StatementVersion`, cờ `edited`, `backfilled`, `late_entry`.
- Quyền (đã có trong `Permission` và seed vai trò): `statement.read|export|manage`, `period.close`, `period.reopen.request|approve`, `trip.edit_completed`, `edit.approve`.
- Không bao giờ `UPDATE`/`DELETE` `statement_versions`; `tms_app` chỉ `SELECT, INSERT`.
- Listener idempotent (`ProcessedEventRegistry`) và có kiểm thử phát lại; nhật ký BR-30 cùng giao dịch.
- Endpoint mới vào `EndpointPermissionIT`; thêm phân hệ có IT thì thêm vào `.github/workflows/pr.yml` (`settlement` chưa có trong danh sách).
- Máy dev không có Docker: `./mvnw -B verify -DskipITs` và `pnpm verify`; IT và `openapi.yaml` lấy theo CI.
- Một nhánh, một PR cho cả phase, mỗi task một commit (như P14).

## Quyết định chủ dự án (2026-12-10) → ghi thành Đ-43

1. **Q1 (Khoá kỳ, BR-24):** `PeriodClosed`/`PeriodReopened` mang `periodId`, `orderIds[]`, `tripIds[]`; `ordering.orders` và `dispatch.trips` thêm `locked_period_ids uuid[] not null default '{}'`. Mở lại một kỳ chỉ bỏ đúng `periodId` đó.
2. **Q2 (Hợp đồng `PAPERWORK_RECEIVED`, BR-23):** `statement_lines.period_id` cho phép `NULL` (hiện ở mục "Chờ chứng từ"); khi nhận `PaperworkStatusChanged` (`RECEIVED_BY_OFFICE`) thì xếp vào kỳ theo ngày nhận chứng từ (giờ Việt Nam).
3. **Q3 (Mẫu bảng kê M3 & PDF ADR-17):** làm cả hai mẫu (`STANDARD` theo đơn hàng và `BY_STOP` theo điểm dừng, kèm cột "Ghi chú dữ liệu") cho cả Excel và PDF; thử và chốt `openhtmltopdf` vào ADR-17 § Kết quả.
4. **Q4 (Mục a–g & nhánh):** duyệt toàn bộ mục a–g bên dưới (ghi Đ-43), làm trên một nhánh `feat/RPT-01-settlement` cho cả P15, mỗi task T01–T05 một commit riêng.

## Chỗ đặc tả chưa có, kế hoạch tự chọn (ghi Đ-43, chủ dự án đổi được)

| # | Thiếu | Chọn |
|---|---|---|
| a | Mẫu bảng kê có "Biển số", nhưng `TripCompleted` chỉ mang `vehicleId` và `settlement` không được gọi `fleet` | Thêm `vehiclePlate` vào `TripCompleted` (chỉ thêm trường, tăng `schemaVersion`) |
| b | `unique (company_id, customer_id, contract_id, period_start)` cho phép trùng kỳ khi `contract_id` trống | `unique nulls not distinct` |
| c | `MasterdataApi` chưa trả quy tắc kỳ của hợp đồng | Thêm `Optional<ContractPeriodRule> findPeriodRule(companyId, contractId)` |
| d | Tab 4 không có endpoint liệt kê lần sửa chờ duyệt | `GET /corrections?status=` (`edit.approve`) |
| e | DDL có `REJECTED` cho đề nghị mở lại nhưng tab 4 chỉ có `approve` | Thêm `POST /reopen-requests/{id}/reject` (`period.reopen.approve`) |
| f | Một đơn đi nhiều chuyến, dòng bảng kê chỉ có một `trip_id` | `trip_id` là chuyến cuối; `data` giữ danh sách chuyến |
| g | Khoá kỳ qua sự kiện bất đồng bộ nên có khoảng hở ngắn sau khi chốt | Phiên bản đã chốt không đổi; sự kiện đến muộn cho đơn thuộc kỳ đã chốt bị ghi cảnh báo, không sửa dòng |

## Căn cứ

- Phạm vi và tiêu chí: `docs/plan/P15-doi-soat-chot-ky.md`
- BR-22…BR-25: `docs/02-nghiep-vu.md:166-169`; dữ kiện phát sinh: `docs/02-nghiep-vu.md:178-195`
- `settlement` không gọi phân hệ khác: `docs/01-kien-truc.md:64-67`; ADR-13
- DDL kỳ, dòng, phiên bản: `docs/03-co-so-du-lieu.md:285-314`; `dispatch.corrections`, `period_reopen_requests`, `photo_links`: `docs/dinh-chinh-dac-ta.md` Đ-05
- Endpoint: `docs/04-api-su-kien.md:114-115,130-137`; sự kiện: `docs/04-api-su-kien.md:172-192`
- Tham số `settlement.default_period_type`, `settlement.default_assignment_rule`, `statement.photo_link_days`, `edit.approval_threshold_pct`: Đ-12 và `SettingKey`
- PDF: `docs/adr/ADR-17-xuat-pdf.md`

Thứ tự làm: **T01 → T02 → T03 → T04 → T05**.

---

## P15-T01 · Dòng bảng kê từ sự kiện, xếp kỳ (BR-23)

**File**
- Tạo: `V…__settlement_create_statement_tables.sql` (4 bảng, quyền `tms_app`), `settlement/domain/{PeriodAssigner,StatementLine,LineFlags}.java`, `settlement/infrastructure/StatementStore.java`, `settlement/application/{OrderLineListener,TripLineListener,FactsListener,PaperworkStatusListener}.java`, `GetPeriodsUseCase`, `GetPeriodLinesUseCase`, `settlement/web/SettlementController.java`
- Sửa: `masterdata/MasterdataApi.java` (c), `shared/events/dispatch/TripCompleted.java` + `dispatch/application/TripCompletion.java` (a)
- Test: `settlement/domain/PeriodAssignerTest.java`, `settlement/application/*ListenerTest.java`, `settlement/StatementLineIT.java`

**Giao diện sinh ra**
- `PeriodAssigner.assign(LocalDate businessDate, PeriodRule rule, Predicate<PeriodBounds> closed) → Assignment(PeriodBounds period, boolean lateEntry)`

Bước:
- [x] Đỏ: `BR23_assignsByLastDeliveryDateVietnamTime` (23:30 giờ UTC ngày 30 là ngày 1 giờ Việt Nam), `BR23_usesContractCutoffDay`, `BR23_closedPeriodGoesToNextWithLateEntry`, `BR23_noContractUsesDefaultSettings`.
- [x] `PeriodAssigner` dùng lại cách tính kỳ của MDM-05 (đưa phần tính qua `MasterdataApi`, không chép mã).
- [x] Đỏ: phát lại `OrderCompleted` không nhân đôi dòng; `BillableFactsRecorded` có `revision` cũ bị bỏ qua; đến trước `OrderCompleted` thì dữ kiện được giữ để ghép sau.
- [x] Migration và 4 listener; cờ `backfilled` từ `StopTaskCompleted`, `late_entry` từ `PeriodAssigner`.
- [x] `GET /settlement/periods`, `/{id}/lines` (`statement.read`); `EndpointPermissionIT`; `pr.yml` thêm `settlement`.
- [x] Commit `feat(settlement): RPT-01 dòng bảng kê và xếp kỳ (BR-23)`.

## P15-T02 · Sửa số liệu sau hoàn thành (BR-22)

**File**
- Tạo: `V…__dispatch_create_corrections.sql`, `dispatch/domain/{Correction,CorrectionPolicy}.java`, `dispatch/application/{RequestCorrectionUseCase,DecideCorrectionUseCase,ListCorrectionsUseCase}.java`, `shared/events/dispatch/{CorrectionRequested,CorrectionApplied}.java`
- Sửa: `execution` (listener tính lại dữ kiện, `revision + 1`), `notification` (báo Kế toán), `dispatch/infrastructure/WorkItemStore` (`EDIT_APPROVAL`)

Bước:
- [x] Đỏ: `BR22_requiresReason`, `BR22_overThresholdNeedsApproval`, `BR22_underThresholdAppliesImmediately`, `BR22_selfApprovalForbidden` (domain và ràng buộc DB), `BR22_blockedWhenPeriodClosed`.
- [x] `CorrectionPolicy`: độ lệch % của km chuyến hoặc phút chờ so với `edit.approval_threshold_pct`; giá trị cũ bằng 0 thì mọi thay đổi cần duyệt.
- [x] Use case, endpoint (`POST /trips/{id}/corrections`, `/corrections/{id}/approve|reject`, `GET /corrections`), sự kiện, listener; phát lại `CorrectionApplied` không tính hai lần.
- [x] `settlement` gắn cờ `edited` khi nhận `CorrectionApplied`.
- [x] Commit `feat(dispatch): DSP-01 sửa số liệu sau hoàn thành (BR-22)`.

## P15-T03 · Chốt kỳ, phiên bản, mở lại (BR-24, BR-25) — cần Q1

**File**
- Tạo: `settlement/domain/{SettlementPeriod,Checksum,VersionDiff}.java`, `settlement/application/{ClosePeriodUseCase,RequestReopenUseCase,DecideReopenUseCase,GetVersionsUseCase}.java`, `shared/events/settlement/{PeriodClosed,PeriodReopenRequested,PeriodReopened}.java`
- Sửa: migration thêm `locked_period_ids` (Q1); mọi use case sửa/huỷ đơn và chuyến kiểm khoá → 422 `PERIOD_CLOSED`; `notification` báo Ban giám đốc

Bước:
- [x] Đỏ: `BR24_versionIsImmutable` (UPDATE bằng `tms_app` bị từ chối), `BR24_closedPeriodBlocksOrderEdit`, `BR24_closedPeriodBlocksTripCorrection`, `BR25_requesterCannotApprove`, `BR25_reopenAndCloseCreatesNextVersion`, `BR25_oldVersionUnchanged`.
- [x] Checksum SHA-256 trên JSON chuẩn hoá (khoá sắp theo tên, số không đổi biểu diễn); test hai thứ tự trường ra cùng một giá trị.
- [x] `ClosePeriodUseCase` khoá dòng kỳ (`for update`), chép dòng thành JSONB, tăng `current_version`, phát `PeriodClosed`.
- [x] Listener khoá/mở ở `order`, `dispatch`; mở một kỳ chỉ bỏ đúng `periodId` đó.
- [x] Commit `feat(settlement): RPT-02 chốt kỳ có phiên bản (BR-24, BR-25)`.

## P15-T04 · Xuất bảng kê và đường dẫn ảnh — cần Q3, ADR-17

Bước:
- [x] Thử openhtmltopdf với một khách một tháng (giấy vận tải để P16); ghi ADR-17 § Kết quả.
- [x] `StatementTemplate` (mỗi mẫu một lớp); Excel POI streaming; PDF Thymeleaf. Xuất từ phiên bản đã chốt, kỳ chưa chốt thì ghi chữ "Bản nháp".
- [x] `GET /settlement/periods/{id}/export` qua `export_jobs` (`ExportKind.STATEMENT_XLSX|PDF` đã có).
- [x] `/p/{code}`: `@PublicEndpoint`, 30 lần/phút/IP, mã 128 bit, 302 tới URL ký sẵn 5 phút; test mã sai và hết hạn trả cùng một 404; không log URL ký sẵn.
- [x] `POST /settlement/periods/{id}/customer-confirmation`; dọn `photo_links` hết hạn trong việc 03:00.
- [x] Commit `feat(settlement): RPT-01 xuất bảng kê và đường dẫn ảnh`.

## P15-T05 · Màn hình đối soát

Bước:
- [x] Danh sách kỳ, dòng bảng kê có cột cờ, xuất chạy nền, chốt kỳ, đề nghị/duyệt mở lại, lịch sử và so sánh phiên bản, lần sửa chờ duyệt; hộp sửa số liệu trong chuyến đã hoàn thành.
- [x] Vitest cho: nút theo quyền, lý do bắt buộc, cột cờ.
- [ ] Playwright luồng 8 (đủ) và 9: đã viết (`frontend/e2e/settlement.spec.ts`), chưa chạy vì máy chưa có Docker.
- [x] Commit `feat(admin): RPT-01 RPT-02 màn hình đối soát`.

## Lệch so với đặc tả

Không còn: Q1–Q2, a–g và các chỗ chốt khi hiện thực đã ghi ở Đ-43, tab 3 và tab 4.
