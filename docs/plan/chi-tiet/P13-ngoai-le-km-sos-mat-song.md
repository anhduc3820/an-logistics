# Plan chi tiết P13 · Ngoại lệ, hàng còn trên xe, km, sự cố/SOS, mất sóng hoàn chỉnh

> Lập 2026-12-09 từ `master` `8d10143` (sau PR #68). Bản thảo trình chủ dự án duyệt; chưa tạo nhánh, chưa viết mã. Câu hỏi 1, 3, 4, 5 đã chốt (Đ-41). Mỗi task một nhánh, một PR (< ~400 dòng không tính mã sinh). Trích dẫn `DC:` là `docs/dinh-chinh-dac-ta.md`.

**Goal:** tài xế ghi được mọi tình huống ngoài kế hoạch (ngoại lệ tại điểm, giao thất bại, sự cố, SOS) và kết thúc chuyến bằng km cuối; máy chủ sinh đúng việc cần xử lý, xử lý hàng còn trên xe, đo quãng đường, tính dữ kiện phát sinh; app chạy đúng khi mất sóng cả chuyến (DRV-06…09).

**Architecture:** mỗi loại sự kiện tài xế một `DriverEventHandler` mới trong `execution` (điểm mở rộng đã có, hiện loại chưa hỗ trợ bị `REJECTED UNSUPPORTED_EVENT_TYPE`). `execution` gọi `dispatch` qua `DispatchApi` để đổi trạng thái việc/điểm/chuyến (tab 1 cho phép chiều này) và phát sự kiện ở `shared.events.execution`; `dispatch` nghe để tạo WorkItem; `tracking` nghe `TripCompleted` để đo quãng đường rồi phát `TripDistanceMeasured`; `execution` nghe để tính BR-14 và `billable_facts`.

**Tech Stack:** Java 25, Spring Boot 4.1, Modulith, `JdbcClient`, jqwik; React 19, Dexie + `fake-indexeddb`, Vitest, Playwright.

## Global Constraints

- Phụ thuộc phân hệ theo `docs/01-kien-truc.md`: `execution → dispatch, settings`; `dispatch → order, fleet, masterdata, settings`; `tracking → fleet, settings`; `notification → identity, settings`. Còn lại chỉ qua sự kiện (ADR-22/24); sự kiện chỉ phân hệ chủ được phát.
- `driver_events` không UPDATE/DELETE (BR-16). `stop_issues`, `incidents`: chỉ ghi thêm (không `updated_*`, `version`); `billable_facts` có `version` vì tính lại (`revision`).
- Listener và việc nền `@SystemOnly`, idempotent qua `ProcessedEventRegistry`; mỗi endpoint mới một đánh dấu quyền + `@UseCaseEndpoint`; thêm vào `EndpointPermissionIT`.
- Giờ từ `Clock`; qua đêm tính theo giờ Việt Nam. Không log toạ độ, số điện thoại. Tên theo glossary (StopIssue, Incident, BillableFact, WorkItem).
- Mỗi task: `cd backend && ./mvnw verify -DskipITs`; có giao diện thêm `cd frontend && pnpm verify`; `*IT`, `OpenApiExportIT` và oasdiff chạy trên CI (máy chưa có Docker). `api/openapi.yaml` sinh bởi CI: nếu bước so khớp đỏ thì chép bản CI in ra (CI chia 2 nửa `backend (a)/(b)`, IT mới của phân hệ chưa có trong danh sách thì thêm vào `.github/workflows/pr.yml`).

## Hiện trạng mã (đã kiểm trên `master`)

- Đã có: `DriverEventHandler` + `ProcessDriverEventsBatchUseCase` (`execution/application`), `StopMilestoneEventHandler` (TRIP_STARTED, STOP_*), `TaskCompletedEventHandler`, `ShiftEndedEventHandler`, `LocationSamplesEventHandler`; `driver_events.type` CHECK đã đủ 5 loại P13; `proofs.kind` có `ODOMETER_PHOTO`; `dispatch.trips.odometer_start_km/odometer_end_km`, `late_cancel`; WorkItem types `STOP_ISSUE, INCIDENT, SOS, SYNC_CONFLICT, DATA_ANOMALY…` và `SyncConflictListener`; `SsePublisher`; `tracking.location_points.device_odometer_km`.
- Chưa có: 5 handler P13; bảng `execution.stop_issues/stop_issue_items/incidents/billable_facts`; `TripCompleted`, `TripDistanceMeasured`, `BillableFactsRecorded`, `StopIssueReported`, `IncidentReported`, `SosRaised`, `SosEscalated`, `DataAnomalyDetected`; `/work-items/{id}/resolve-return`; `OrderApi.createReturnOrder`; màn hình PWA P13.
- Migration mới nhất: `V202612091200__tracking_create_location_points.sql`.

## Căn cứ

| Nội dung | Ở đâu |
| --- | --- |
| DDL `stop_issues`, `stop_issue_items`, `incidents`, `billable_facts` | `DC:300-345` (Đ-05); `docs/03-co-so-du-lieu.md:249` |
| Payload và tiền điều kiện 5 loại sự kiện | `docs/05-ung-dung-tai-xe.md:54-75` |
| Loại ngoại lệ hợp lệ theo loại điểm; mã lý do `FAILED`/`ISSUE`/`INCIDENT` | `DC:449-479` (Đ-12) |
| BR-06, BR-13, BR-14 | `docs/02-nghiep-vu.md:150,157,158` |
| Bảng dữ kiện phát sinh | `docs/02-nghiep-vu.md:180-195`; `DC:333-345` |
| Hàng còn trên xe, 3 cách xử lý, `dispatch.return_auto_attach` | `DC:847-877` (Đ-17); `docs/04-api-su-kien.md:117` |
| SOS, danh sách trực, leo thang, nút gọi trực | `DC:904-925` (Đ-19); `docs/05-ung-dung-tai-xe.md:154-158` |
| 426 trên `events:batch` | `DC:93-111` (Đ-03); `docs/05-ung-dung-tai-xe.md:166` |
| Sự kiện liên phân hệ | `docs/04-api-su-kien.md:176-186`; `DC:382-402,1041` |
| Sự kiện tài xế sai thứ tự → `CONFLICT` hay `APPLIED_WITH_FLAGS` | `DC:1705` (Đ-37), `DC:1762-1764` (Đ-39) |
| Settings: `odometer.deviation_pct`, `dispatch.return_auto_attach`, `sos.*` | `DC:490-513` |

## Câu hỏi chặn (câu 1, 3, 4, 5 đã được chủ dự án chốt 2026-12-09, ghi ở Đ-41; câu 2, 6, 7, 8 hỏi khi tới task)

1. **Nơi lưu cờ `odometer_anomaly` (BR-14)**: tài liệu không có cột; `billable_facts.flags` (`DC:341`) không liệt kê nó. Đề xuất: thêm vào `flags` của dòng `TOTAL_KM`; chỉ số "Km hợp lệ" (`docs/02-nghiep-vu.md:205`) đọc từ đó.
2. **Km cuối của chuyến**: `odometer_end_km` thuộc `dispatch.trips`, cần `DispatchApi.completeTrip(...)`. Khi `odometerBroken` thì `odometer_end_km` để trống, `TOTAL_KM` lấy km thiết bị với cờ `odometer_from_device`. Đề xuất như vậy.
3. **Loại điểm (lấy/giao) để kiểm Đ-12**: `execution` không đọc `ordering.order_points`. Đề xuất: `DispatchApi` trả loại việc của `stop_task` (đã có `kind` PICKUP/DELIVERY trên `stop_tasks`; kiểm lại ở T01) thay vì thêm cột.
4. **WorkItem cho hàng còn trên xe**: tài liệu không có type `RETURN_CARGO`; `DC:852` dùng `STOP_ISSUE`. Đề xuất: `TASK_FAILED` và huỷ muộn sau lấy hàng cũng tạo `STOP_ISSUE` (`source_ref_type` = `DriverEvent`/`Order`), không thêm type.
5. **Người phụ trách WorkItem** (BR-13) và **mức nghiêm trọng** `STOP_ISSUE`/`INCIDENT` (chỉ SOS = `CRITICAL` được nêu): đề xuất để trống người phụ trách (điều phối tự nhận qua `assign`), `STOP_ISSUE` = `NORMAL`, `INCIDENT` = `HIGH`.
6. **`REDELIVERY_COUNT` tách bên gây ra (khách/công ty)** và **`LATE_CANCEL` kèm km đã chạy**: DDL chỉ có một `value_numeric`. Đề xuất: `REDELIVERY_COUNT` một dòng/điểm giao với `value_text` = `failure_party`; `LATE_CANCEL` `value_numeric` = km đã chạy.
7. **Chữ ký `OrderApi.createReturnOrder`** và số lượng "đã lấy" khi `TASK_FAILED`/huỷ muộn (không có `items`): đề xuất lấy từ số lượng kế hoạch của việc lấy đã `DONE`; đơn trả chép dòng hàng theo tỉ lệ (đang để trống từ P08).
8. (Để lại từ P08) khối lượng thực giao trong `OrderCompleted` — làm ở T03 hay để P15.

## Task

### P13-T01 · DRV-06 ngoại lệ tại điểm và giao thất bại · nhánh `feat/DRV-06-stop-issues`

- Migration `V2026121xxxxx__execution_create_stop_issues.sql` (`stop_issues`, `stop_issue_items`) theo `DC:300-318`; `incidents` để T04.
- Test đỏ trước: `BR13_rejectsIssueTypeInvalidForPointType`, `BR13_createsWorkItemPerIssue`, `BR13_recordsQuantitiesPerOrderItem`, `BR06_failedDeliveryRequiresReasonAndPhoto` (+ ca `out_of_order` → `APPLIED_WITH_FLAGS`, ca không còn hợp lệ → `CONFLICT`).
- `StopIssueEventHandler` (`TASK_ISSUE_REPORTED`, `TASK_FAILED`) trong `execution/application`; miền thuần `StopIssuePolicy` (loại hợp lệ theo loại điểm; số lượng) trong `execution/domain` (≥90% dòng); `StopIssueStore` (JdbcClient). Ảnh qua `ProofObjectVerifier` như P11.
- `DispatchApi.completeTaskWithIssue/failTask` đổi `stop_tasks.status` → `DONE_WITH_ISSUES`/`FAILED` (một giao dịch với ghi sự kiện).
- Phát `StopIssueReported` (`shared.events.execution`); `dispatch.StopIssueListener` tạo WorkItem `STOP_ISSUE`; `notification` báo.

### P13-T02 · Hàng còn trên xe (Đ-17, BR-06) · nhánh `feat/ORD-04-return-cargo`

- `OrderApi.createReturnOrder(...)` (chữ ký sau khi chốt câu 7); `POST /work-items/{id}/resolve-return` (`workitem.handle`; `mode = ATTACH_TO_TRIP | REDELIVER | MANUAL`) trong `dispatch`; `ATTACH_TO_TRIP` tạo đơn trả, thêm việc lấy `DONE` ở điểm đang đứng (`origin_event_id`) và điểm giao vào chuyến đang chạy trong **một** giao dịch, phát `TripChanged`; `dispatch.return_auto_attach = true` tự làm ngay khi nhận `StopIssueReported`; đổi cách thì đơn trả tự tạo bị huỷ và điểm thêm vào `CANCELLED`.
- Test: `BR06_attachReturnCreatesDonePickupAtSameStop`, `BR06_attachReturnUsesShortfallQty`, `BR06_autoAttachWhenSettingEnabled`, `BR06_switchFromAutoAttachCancelsDraftReturn`, `BR04_lateCancelAfterPickupOffersReturn` (theo `DC:872-877`), `BR05_redeliverCreatesOrderPointAttemptPlusOne`. Playwright luồng 6 (chạy ở CI/staging).

### P13-T03 · DRV-07 kết thúc chuyến, đo quãng đường, dữ kiện phát sinh · nhánh `feat/DRV-07-trip-completion`

- Migration `billable_facts` (`DC:333-343`). `TripCompletionEventHandler` (`TRIP_COMPLETED`): tiền điều kiện (`IN_PROGRESS`/`TRANSFERRED`, mọi điểm đã kết thúc, km cuối ≥ km đầu + ảnh, hoặc `odometerBroken`); `DispatchApi.completeTrip` → chuyến `COMPLETED`, phát `TripCompleted` (đủ Đ-07: xe/tài xế, loại xe thực dùng, km, `stops[{arrivedAt, departedAt, loadAfterKg}]`, `schemaVersion`).
- `tracking.TripCompletedListener`: quãng đường cả chuyến và từng chặng (`VehiclePositionProvider.distanceKm`, không có thì `ST_Length` trên điểm đã lưu) → `TripDistanceMeasured` (hoặc cờ `distance_unavailable`).
- `execution.TripDistanceListener`: BR-14 lệch quá `odometer.deviation_pct` → cờ + `DataAnomalyDetected` (→ WorkItem `DATA_ANOMALY`); `BillableFactsCalculator` (miền thuần) cho từng dòng bảng tab 2; ghi `billable_facts` theo `revision`, phát `BillableFactsRecorded`.
- Test: `BR14_endKmMustBeAtLeastStartKm`, `BR14_flagsDeviationOver15Pct`, `BR14_noFlagWithinThreshold`, `BR14_brokenOdometerUsesDeviceKm`; mỗi dòng bảng dữ kiện một test (tổng km, km có hàng/rỗng, số điểm, chờ, bốc/dỡ, người bốc, qua đêm, giao lại, huỷ muộn, hàng hoàn, khối lượng, loại xe) gồm ca thiếu dữ liệu. Có thể tách T03 làm 2 PR (T03a handler + `TripCompleted`; T03b đo km + dữ kiện) nếu vượt ~400 dòng.

### P13-T04 · DRV-08 sự cố và SOS · nhánh `feat/DRV-08-incident-sos`

- Migration `incidents` (`DC:320-331`). `IncidentEventHandler` (`INCIDENT_REPORTED`, `SOS_RAISED`; chỉ khi đang trong ca; lý do nhóm `INCIDENT`, `requiresNote`).
- Phát `IncidentReported`/`SosRaised`; `dispatch` tạo WorkItem (`INCIDENT`; `SOS` mức `CRITICAL`); `notification` đẩy ngay tới người có `workitem.handle` cộng `sos.oncall_user_ids` (urgency high, TTL 5 phút).
- `dispatch.SosEscalationJob` mỗi phút (`@Scheduled` + ShedLock, `@SystemOnly`): SOS `OPEN`, chưa có người nhận quá `sos.escalate_after_min` → `SosEscalated` **đúng một lần** (đánh dấu trong cùng giao dịch) → `notification` đẩy thêm người có `sos.escalation`; nhật ký `SOS_ESCALATED`.
- Test: `SOS_notifiesHandlersAndOnCall`, `SOS_escalatesOnceAfterTimeout`, `SOS_noEscalationWhenAssigned`, `SOS_redeliveredEventDoesNotPushTwice`, `INCIDENT_requiresShift`. Cảnh báo sau triển khai nếu `sos.hotline` trống (`docs/08-ha-tang-van-hanh.md:104`, kiểm hạ tầng).

### P13-T05 · DRV-09 mất sóng hoàn chỉnh và màn hình PWA · nhánh `feat/DRV-09-driver-pwa-exceptions`

- PWA (`apps/driver/src/screens`, `trips/stopActions.ts`): màn hình ngoại lệ (loại theo loại điểm, số lượng theo dòng hàng), giao thất bại (lý do + ảnh), km cuối + ảnh + "Đồng hồ hỏng", sự cố, nút SOS cố định giữ 2 giây, nút "Gọi trực ngay" (`tel:` từ `sos.hotline` trong `meta`); mất sóng hiện "Chưa gửi được – hãy gọi số trực".
- `syncEngine`: xử lý 426 trên `events:batch` (xoá hàng chờ theo `results`, chặn bằng `UpdateRequiredScreen`, Đ-03); `REJECTED` giữ lại, gửi client-log. `/driver/bootstrap` trả `sos.hotline` (kiểm lại).
- Test: Vitest + `fake-indexeddb` cho mọi loại sự kiện mới; Playwright luồng 3 và 4 (`setOffline`), chạy ở CI/staging.

### P13-T06 · jqwik toàn bộ loại sự kiện · nhánh `test/DRV-09-property-all-events`

- Mở rộng bộ sinh của `TripStopExecutionPropertyTest` cho mọi `type` ở tab 5 (trừ `LOCATION_SAMPLES`): gửi lặp, đảo thứ tự, xen thao tác điều phối → trạng thái cuối và tập `driver_events` như nhau.

## Tiêu chí ra phase (nhắc lại)

BR-06 (Đ-17), BR-13, BR-14 có ca đúng và vi phạm; jqwik toàn bộ xanh; Playwright luồng 3, 4, 6; máy thật chế độ máy bay 30 phút (tab 5 § Thử trên thiết bị). `sos.hotline` và `sos.oncall_user_ids` nhập trên staging trước demo M5.

## Lệch so với đặc tả

Chưa có. Mục "Câu hỏi chặn" nêu các chỗ tài liệu im lặng; sau khi chủ dự án chốt thì sửa tab liên quan và thêm Đ-41 trong PR của task đầu tiên chạm tới.
