# P16 · Báo cáo vận hành, giấy vận tải PDF · Kế hoạch triển khai

> **Cho agent thực hiện:** dùng `/tms-phase P16-Tyy` (hoặc `superpowers:executing-plans`), TDD từng bước, đánh dấu ô khi xong.
> **Trạng thái: chủ dự án duyệt Q1–Q7 theo đề xuất ngày 2026-12-11; mã T01–T04 xong ngày 2026-12-11 (Đ-44), merge vào `master` (PR #84, 2026-12-13).**

**Mục tiêu:** Ban giám đốc và điều phối xem báo cáo vận hành theo ngày, xe, tài xế, khách (RPT-03) và xuất Excel; điều phối in giấy vận tải PDF cho mọi chuyến (phần in của DSP-01, Đ-18).

**Kiến trúc:** `reporting` chỉ đọc view trong schema `reporting` (ngoại lệ JOIN xuyên schema duy nhất) bằng `JdbcClient`, phụ thuộc đúng `shared`, `settings`. Giấy vận tải nằm trong `dispatch`, dùng lại `DriverTripAssembler`; bộ HTML → PDF chuyển từ `settlement` vào `shared` để hai phân hệ dùng chung.

**Công nghệ:** như CLAUDE.md; openhtmltopdf (đã có, ADR-17), POI (đã có). Thư viện mới duy nhất: `echarts` cho `apps/admin` (báo cáo công nghệ § 4.6).

## Ràng buộc chung

- Quyền: `report.read` (xem), `report.export` (xuất, chỉ `DIRECTOR`), `trip.read` (giấy vận tải). Đã có trong `Permission` và seed.
- View không chứa số điện thoại hay toạ độ. `tms_app`, `tms_readonly` được `SELECT` view nhờ default privileges đã có ở `V202612010900`.
- Không cache báo cáo trong Redis (có tên tài xế).
- Mọi chỉ số loại chuyến và đơn `CANCELLED`.
- Endpoint mới vào `EndpointPermissionIT`; thêm `vn/anlogistics/tms/reporting/**/*IT` vào nửa `b` và danh sách `known` của `.github/workflows/pr.yml`.
- Máy dev không có Docker: `./mvnw -B verify -DskipITs`, `pnpm verify`; IT và `openapi.yaml` lấy theo CI. `openapi.yaml` không được sinh bằng test cục bộ mà chưa bỏ tham số `principal` thừa.
- Một nhánh `feat/RPT-03-reports`, một PR, mỗi task một commit (như P14, P15).

## Cần chủ dự án chốt trước khi viết mã (ghi Đ-44)

| # | Đặc tả thiếu | Đề xuất |
|---|---|---|
| Q1 | Công thức chỉ số "chốt ở M1" nhưng chưa chốt | Làm đúng bản đề xuất ở tab 2; đổi công thức sau là đổi view |
| Q2 | "Chuyến trên hệ thống" chia cho số chuyến do khách đối chiếu, hệ thống không có số này | Chỉ hiện số chuyến `COMPLETED`, không hiện tỷ lệ |
| Q3 | Chỉ số tính vào ngày nào (`from`/`to`) | Chuyến: ngày hoàn thành; đơn: ngày đơn kết thúc (việc cuối xong); đều theo giờ Việt Nam |
| Q4 | Giá trị `groupBy` | `DAY`, `VEHICLE`, `DRIVER`, `CUSTOMER`; chuyến chở nhiều khách tính cho từng khách; chỉ số không chia được theo chiều đó hiện "—" |
| Q5 | Tab 4 không có đường dẫn xuất báo cáo | `GET /reports/operations/export?from=&to=&groupBy=` (`report.export`), tạo ngay trong yêu cầu như ORD-05, `export_jobs.kind = REPORT_XLSX` |
| Q6 | Số giấy phép, địa chỉ, điện thoại công ty chưa có chỗ nhập (còn mở ở Đ-37); trường bắt buộc chưa đối chiếu NĐ 158/2024 | P16 in danh sách trường hiện có, thiếu thì in "—"; màn hình nhập thông tin công ty và đối chiếu luật là việc trước phát hành, không thuộc P16 |
| Q7 | In giấy vận tải cho chuyến `DRAFT`, `CANCELLED` | Cho in, có dòng "BẢN NHÁP" / "CHUYẾN ĐÃ HUỶ" |

Lưu ý khi chốt Q1: "Bằng chứng đúng yêu cầu" theo đúng công thức sẽ tính việc nhập bù (chỉ có ảnh chứng từ) là **không đủ** bằng chứng.

## Căn cứ

- Phạm vi: `docs/plan/P16-bao-cao-giay-van-tai-pdf.md`
- Công thức: `docs/02-nghiep-vu.md:197-214`; dữ kiện phát sinh: `docs/02-nghiep-vu.md` § Dữ kiện phát sinh
- Endpoint: `docs/04-api-su-kien.md:111` (waybill.pdf), `:120` (exports), `:139` (reports)
- Quyền: `docs/07-bao-mat.md:60-61`; `tms_readonly`: `docs/03-co-so-du-lieu.md:401`
- Giấy vận tải: `docs/dinh-chinh-dac-ta.md:879` (Đ-18), `docs/05-ung-dung-tai-xe.md:148-152`
- PDF: `docs/adr/ADR-17-xuat-pdf.md`; thư viện: `docs/bao-cao-cong-nghe.md` § 4.6
- Tham số: `kpi.on_time_tolerance_min` (Đ-12)

Thứ tự: **T01 → T02 → T03 → T04**. T03 không phụ thuộc T01/T02.

---

## P16-T01 · View chỉ đọc trong schema `reporting`

**File**
- Tạo: `backend/src/main/resources/db/migration/V202612121000__reporting_create_views.sql`
- Test: `backend/src/test/java/vn/anlogistics/tms/reporting/ReportingViewsIT.java`

**View sinh ra** (hạt là dòng nghiệp vụ, tổng hợp làm ở truy vấn; mọi view có `company_id`, `business_date`)

| View | Hạt | Cột chính | Nguồn |
|---|---|---|---|
| `v_trips` | chuyến `COMPLETED` | `trip_id, kind, vehicle_id, vehicle_plate, driver_id, driver_name, km_valid, backfilled, has_exception, dispatch_minutes, total_km, empty_km` | `dispatch.trips/stops`, `fleet.vehicles/drivers`, `identity.users`, `execution.proofs/driver_events/billable_facts/stop_issues/incidents` |
| `v_trip_customers` | (chuyến, khách) | `trip_id, customer_id, customer_name` | `dispatch.stop_tasks`, `ordering.orders`, `masterdata.customers` |
| `v_delivery_tasks` | việc giao `DONE` | `trip_id, customer_id, evidence_complete` | `dispatch.stop_tasks`, `execution.proofs` |
| `v_stop_times` | điểm dừng đã đến | `trip_id, customer_id, location_id, location_name, on_time (null nếu không có khung giờ), wait_min, handling_min` | `dispatch.stops`, `ordering.order_points`, `execution.billable_facts` |
| `v_orders` | đơn đã kết thúc | `order_id, customer_id, first_attempt_success, customer_rescheduled, paperwork_required, paperwork_on_time` | `ordering.orders/order_points`, `documents.paperwork` |
| `v_exceptions` | (chuyến, loại, lý do) | `trip_id, exception_type, reason_code` | `execution.stop_issues/incidents`, cờ ở `billable_facts` |
| `v_data_reliability` | chuyến công ty đã hoàn thành | `running_minutes, device_position_minutes, events_total, events_synced_2min` | `tracking.location_points` (chỉ đếm phút), `execution.driver_events` (`source = 'DRIVER_APP'`) |

`on_time` cần dung sai theo công ty: `v_stop_times` trả `arrived_at, window_from, window_to`, truy vấn ở T02 áp `kpi.on_time_tolerance_min` (không viết cứng trong view).

**Các bước**
- [x] Đỏ: `ReportingViewsIT` dựng dữ liệu bằng SQL với kết quả biết trước, mỗi công thức một test: `rpt03_kmValidNeedsBothOdometersPhotoAndNoAnomaly`, `rpt03_backfillRatioCountsOwnTripsOnly`, `rpt03_evidenceCompleteRequiresEveryRequirement`, `rpt03_onTimeUsesTolerance`, `rpt03_firstAttemptExcludesRetriedOrders`, `rpt03_paperworkOnTimeWithinSevenDays`, `rpt03_emptyKmOverTotalKm`, `rpt03_syncWithinTwoMinutes`, `rpt03_cancelledTripsAndOrdersExcluded`.
- [x] Viết migration cho từng view, ngày nghiệp vụ là `(completed_at at time zone 'Asia/Ho_Chi_Minh')::date`.
- [x] Test `tms_readonly` đọc được view và bị từ chối `select` trên `tracking.location_points`.
- [x] Commit `feat(reporting): RPT-03 view chỉ đọc cho chỉ số vận hành`.

## P16-T02 · API báo cáo và xuất Excel

**File** (`backend/src/main/java/vn/anlogistics/tms/reporting/`)
- Tạo: `domain/{GroupBy,ReportPeriod,Ratio}.java`, `infrastructure/ReportQueries.java`, `application/{OperationsReportUseCase,KpiReportUseCase,ExportReportUseCase,ReportExcelWriter,ReportViews}.java`, `web/ReportController.java`
- Sửa: `.github/workflows/pr.yml`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Test: `domain/{ReportPeriodTest,RatioTest}.java`, `reporting/ReportApiIT.java`

**Giao diện sinh ra**
- `enum GroupBy { DAY, VEHICLE, DRIVER, CUSTOMER }`
- `record ReportPeriod(LocalDate from, LocalDate to)`: `to >= from`, tối đa 366 ngày, sai thì `VALIDATION_FAILED`
- `record Ratio(long numerator, long denominator)`: `@Nullable BigDecimal percent()`, mẫu số 0 thì `null`
- `GET /reports/operations` → `{from, to, groupBy, rows:[{key, label, completedTrips, kmValid, backfilled, evidenceComplete, onTime, withException, totalKm, emptyKm, vehicleUsedDays}]}`
- `GET /reports/kpis?from=&to=` → mỗi chỉ số `{numerator, denominator, percent, targetPercent|null}`, thời gian chờ và bốc/dỡ `{median, p90}` theo khách và địa điểm, thời gian điều phối trung vị, ngoại lệ theo loại và lý do

**Các bước**
- [x] Đỏ rồi xanh `ReportPeriodTest`, `RatioTest`.
- [x] `ReportQueries`: SQL tham số hoá trên view, `percentile_cont(0.5)`, `percentile_cont(0.9)`; mọi câu có `company_id = :companyId`.
- [x] Hai use case đọc `@RequiresPermission(Permission.REPORT_READ)`, `@Transactional(readOnly = true)`.
- [x] `ExportReportUseCase` (`REPORT_EXPORT`): `ExportJobs.create` → `ReportExcelWriter` (SXSSF, một sheet tổng hợp, một sheet chỉ số, chống chèn công thức như `StatementExcelWriter`) → `FileStorage.putObject(EXPORTS, "exports/reports/<companyId>/<jobId>.xlsx")` → `markDone`.
- [x] `ReportApiIT`: số liệu đúng theo từng `groupBy`, công ty khác không thấy, xuất xong lấy được qua `GET /exports/{id}`; `EndpointPermissionIT` cho 3 endpoint.
- [x] Commit `feat(reporting): RPT-03 API báo cáo vận hành và xuất Excel`.

`EXPLAIN ANALYZE` trên dữ liệu một năm (chưa làm) để P17-T03 (cần bộ sinh dữ liệu `--days=365`).

## P16-T03 · Giấy vận tải PDF

**File**
- Tạo: `shared/PdfRenderer.java` + `shared/infrastructure/OpenHtmlPdfRenderer.java`, `dispatch/application/{PrintWaybillUseCase,WaybillDocument}.java`, `backend/src/main/resources/waybill/waybill.html`, `frontend/packages/domain/src/waybill-fields.json`
- Sửa: `settlement/application/StatementPdfWriter.java` (dùng `PdfRenderer`), `dispatch/application/DriverTripAssembler.java`, `dispatch/web/TripController.java`, `frontend/packages/domain/src/waybill.ts`, `frontend/apps/admin/src/features/dispatch` (nút "In giấy vận tải")
- Test: `dispatch/application/WaybillDocumentTest.java`, `dispatch/WaybillPdfIT.java`, `packages/domain/src/waybill.test.ts`

**Giao diện sinh ra**
- `interface PdfRenderer { byte[] render(String html); }` (nhúng DejaVu Sans)
- `waybill-fields.json`: `{"trip":[{"key":"code","label":"Mã chuyến"}, …],"order":[…]}`, đúng thứ tự và nhãn của `TRIP_FIELDS`, `ORDER_FIELDS` hiện có
- `WaybillDocument.from(DriverTrip trip)` → `{version, rows[{key,label,value}], route[], orders[{code, rows}]}`, cùng quy tắc lọc điểm và việc `CANCELLED|TRANSFERRED|SKIPPED` như `buildWaybill`
- `GET /trips/{id}/waybill.pdf` → `application/pdf`, `Content-Disposition: attachment; filename="<mã chuyến>-v<n>.pdf"`

**Các bước**
- [x] Tách `PdfRenderer`; `StatementWritersTest` vẫn xanh.
- [x] `waybill.ts` đọc nhãn và thứ tự từ JSON; test cũ vẫn xanh.
- [x] Đỏ: `WaybillDocumentTest` đọc `../frontend/packages/domain/src/waybill-fields.json` và so khoá, nhãn, thứ tự với phía Java (`waybill_javaFieldsMatchDomainPackage`), `waybill_skipsCancelledStopsAndTheirOrders`, `waybill_missingValuePrintsDash`, `waybill_outsourcedUsesCarrierPlateAndDriver`.
- [x] `PrintWaybillUseCase` (`TRIP_READ`), chuyến không thuộc công ty → 404; ghép bằng `DriverTripAssembler`, chuyến thuê ngoài lấy `carrier_plate`, `carrier_driver_name`.
- [x] `WaybillPdfIT`: PDF chứa đủ nhãn bắt buộc (đọc bằng PDFBox), tiếng Việt đúng dấu; đổi xe thì số phiên bản trên PDF tăng; `EndpointPermissionIT`.
- [x] Nút in trên màn hình chi tiết chuyến.
- [x] Commit `feat(dispatch): DSP-01 in giấy vận tải PDF (Đ-18)`.

## P16-T04 · Màn hình báo cáo

**File** (`frontend/apps/admin/src/features/reports/`)
- Tạo: `ReportsPage.tsx`, `KpiCards.tsx`, `OperationsTable.tsx`, `ReportChart.tsx`, `reportsApi.ts`, `vi.ts`, `reports.test.tsx`; `frontend/e2e/reports.spec.ts` nếu tab 9 có luồng báo cáo, không thì bỏ
- Sửa: `router.tsx`, `layout` (menu theo `report.read`), `apps/admin/package.json` (`echarts`)

**Các bước**
- [x] Đỏ: `reports.test.tsx` — người không có `report.export` không thấy nút xuất; mẫu số 0 hiện "—"; số theo định dạng Việt Nam; đổi bộ lọc gọi lại API với tham số đúng.
- [x] Trang lọc theo khoảng ngày và `groupBy`, bảng antd, biểu đồ ECharts (nạp lười để không phình gói chính), nút xuất dùng lại cách tải của `settlement/ExportBar`.
- [x] Commit `feat(reporting): RPT-03 màn hình báo cáo`.

## Kết thúc phase

- [x] `spec-reviewer` trên diff nhánh, rồi `tms-done-check`.
- [x] Đ-44 (Q1–Q7), tab 4 (đường dẫn xuất, `groupBy`), trạng thái P16 trong `docs/plan/README.md`; cập nhật dòng P15 (PR #71 đã merge 2026-12-11, còn Playwright 8, 9).
- [ ] Push, mở PR, xem CI — khi chủ dự án cho phép.

## Lệch so với đặc tả

- Q2: không tính được tỷ lệ "Chuyến trên hệ thống".
- Q5: thêm một đường dẫn chưa có ở tab 4.
- P16-T01 ở plan phase ghi "một view cho mỗi nhóm chỉ số": plan này gom theo hạt dữ liệu (một view phục vụ nhiều chỉ số cùng hạt).
- "Lọc theo ngày, xe, tài xế, khách" (P16-T04) thể hiện bằng `groupBy` và khoảng ngày; chưa có lọc theo một xe hay một khách cụ thể vì tab 4 chỉ có `from`, `to`, `groupBy`.
