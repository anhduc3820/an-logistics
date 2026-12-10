# P14 · Thiết bị GSHT, xe thuê ngoài, nhập bù, chứng từ gốc · Kế hoạch triển khai

> **Cho agent thực hiện:** dùng `/tms-phase P14-Tyy` (hoặc `superpowers:executing-plans`), TDD từng bước, đánh dấu ô khi xong.

**Mục tiêu:** vị trí xe từ nguồn thiết bị (bản giả lập), chuyến thuê ngoài chạy không cần tài khoản tài xế, điều phối nhập bù qua đúng luồng sự kiện, theo dõi chứng từ gốc (BR-18, BR-20).

**Kiến trúc:** không thêm phân hệ hay lời gọi mới ngoài bảng phụ thuộc: `tracking → fleet, settings`; `documents → order, settings`; `execution → dispatch, settings`; `dispatch → masterdata, order, fleet, settings`. Nhập bù dùng lại các `DriverEventHandler`; thay đổi duy nhất ở `DispatchApi` là người thực hiện không còn bắt buộc là tài xế.

**Công nghệ:** như CLAUDE.md; không thêm thư viện (Resilience4j và WireMock để lại cho adapter thật, chờ ADR-08).

## Ràng buộc chung

- Tên theo tab 2: `Paperwork`, `Carrier`, cờ `backfilled`, `LocationPoint` (nguồn `DEVICE`/`PHONE`).
- Quyền: `trip.backfill`, `trip.dispatch`, `paperwork.read`, `paperwork.office`, `fleet.write` (đã có trong `Permission`, ma trận tab 7).
- Nhật ký (BR-30) trong cùng giao dịch; `@Transactional` chỉ ở `application/`; mỗi use case đúng một đánh dấu.
- Không log số điện thoại tài xế nhà xe, không log toạ độ.
- Endpoint mới có trong `EndpointPermissionIT`; `api/openapi.yaml` lấy theo bản CI sinh.
- Máy này không có Docker: mỗi task chạy `./mvnw -B verify -DskipITs` và `pnpm verify`, IT chạy trên CI.
- Một PR cho cả phase theo thói quen ở P13, commit riêng từng task (chủ dự án đổi được).

## Quyết định chủ dự án (2026-12-10) → ghi thành Đ-42

1. Chuyến thuê ngoài xuất phát bằng nút "Gửi": `POST /trips/{id}/dispatch` chuyển `DRAFT → IN_PROGRESS`.
2. Chuyến thuê ngoài không bắt buộc km và ảnh đồng hồ (BR-14 chỉ cho xe công ty); thiếu thì cờ `distance_unavailable`.
3. Nhập bù: lý do nhóm `BACKFILL` + ≥ 1 ảnh chứng từ thay cho bằng chứng BR-12; tên người nhận vẫn bắt buộc nếu khách yêu cầu.
4. Văn phòng "Đã nhận" từ `NOT_COLLECTED`: ghi lần lượt `COLLECTED_BY_DRIVER` rồi `RECEIVED_BY_OFFICE`, hai dòng nhật ký.

## Chỗ đặc tả chưa có, kế hoạch tự chọn (cũng ghi Đ-42, chủ dự án đổi được)

| # | Thiếu | Chọn |
|---|---|---|
| a | Không có endpoint cho văn phòng tải ảnh chứng từ nhập bù | `POST /trips/{id}/backfill-uploads` (`trip.backfill`), giống `/orders/{id}/uploads` |
| b | `tracking` không được gọi `dispatch` để biết xe đang có chuyến | Bảng `tracking.active_trips` dựng từ `TripStarted`/`TripTransferred`/`TripCompleted`/`TripCancelled` |
| c | Sự kiện nhập bù có giờ cũ và không có toạ độ | `source = BACKFILL` không gắn cờ `clock_skew`, `geofence_mismatch` |
| d | `VehiclePositionStale` lặp mỗi lần việc nền chạy | Phát một lần cho mỗi đợt mất tín hiệu (`active_trips.stale_notified_at`, xoá khi có điểm mới) |
| e | Đơn tạo trước P14 chưa có bản ghi chứng từ | Tạo lúc nhận `StopTaskCompleted` có `paperworkCollected = true`; không chạy bù |
| f | `documents.paperwork` không có mã đơn | `GET /paperwork` lấy mã đơn qua `OrderApi.dispatchViews`; tên khách, tài xế do giao diện ghép |

## Căn cứ

- Chức năng, tiêu chí: `docs/plan/P14-gsht-thue-ngoai-nhap-bu-chung-tu.md`
- GSHT: `docs/06-tich-hop-ben-ngoai.md:13-41`; `docs/adr/ADR-08-vi-tri-tu-thiet-bi-gsht.md`
- DDL `documents.paperwork`, `tracking.device_mappings`, `trip_tracks`, `provider_raw_samples`: `docs/dinh-chinh-dac-ta.md:210-249`; `location_points`, `vehicle_last_positions`: `docs/03-co-so-du-lieu.md:256-283`
- `dispatch.trips`, cờ `backfilled`: `docs/03-co-so-du-lieu.md:120-170`
- BR-18, BR-20: `docs/02-nghiep-vu.md:162,164`; trạng thái chuyến thuê ngoài: `docs/02-nghiep-vu.md:83,95`
- Endpoint: `docs/04-api-su-kien.md:112,126-128`; sự kiện: `docs/04-api-su-kien.md:170-190`
- Mã lý do `BACKFILL`: `docs/dinh-chinh-dac-ta.md:480`; tham số `tracking.*`: `docs/dinh-chinh-dac-ta.md:503-504`
- Đ-24 (nhập bù thuộc `execution`): `docs/dinh-chinh-dac-ta.md:1038-1042`

Thứ tự làm: **T02 → T03 → T04 → T01 → T05**. T02 trước vì T03 cần chuyến thuê ngoài; T01 độc lập và không chặn gì.

---

## P14-T02 · DSP-05 chuyến xe thuê ngoài

**File**
- Sửa: `dispatch/application/{CreateTripUseCase,DispatchTripUseCase,UpdateTripUseCase,TripViews,DriverStopActions}.java`, `dispatch/web/TripController.java`, `dispatch/infrastructure/TripStore.java`
- Sửa: `masterdata/MasterdataApi.java` (+ `boolean carrierExists(UUID companyId, UUID carrierId)`)
- Test: `dispatch/domain/TripTest.java`; IT mới `dispatch/OutsourcedTripIT.java`

**Giao diện sinh ra**
- `CreateTripUseCase.Command(orderIds, plannedStartAt, plannedEndAt, TripKind kind, @Nullable Outsource outsource)`; `record Outsource(UUID carrierId, String carrierPlate, String driverName, @Nullable String driverPhone)`; thân `POST /trips` thêm `kind` (mặc định `OWN`) và `outsource` (chỉ thêm, không phá v1).
- Thân `PUT /trips/{id}` nhận `outsource` khi chuyến còn `DRAFT`.

Bước:
- [ ] Test `Trip.apply`: thuê ngoài `DRAFT + Dispatch → IN_PROGRESS`; `Accept`, `Recall`, `Reject` ném `INVALID_STATE_TRANSITION`. Chạy, đỏ ở ca đầu.
- [ ] Sửa nhánh `Dispatch` trong `Trip.apply`: `own → DISPATCHED`, thuê ngoài `→ IN_PROGRESS`; điều kiện chung `from == DRAFT`. Chạy xanh.
- [ ] IT: tạo chuyến thuê ngoài (không `driver_id`, `vehicle_id`); `assign` bị `INVALID_STATE_TRANSITION`; thiếu biển số hay tên tài xế → `VALIDATION_FAILED`; nhà xe lạ → `VALIDATION_FAILED`.
- [ ] `DispatchTripUseCase`: nhánh `OUTSOURCED` bỏ `TRIP_NOT_ASSIGNED` và `AssignmentCheck`, giữ `TRIP_HAS_NO_TASK` và chép yêu cầu bằng chứng; đặt `started_at`, phát `TripStarted` + `StopTaskChanged` (tách phần phát này khỏi `DriverStopActions.startTrip` thành một phương thức dùng chung), không phát `TripDispatched`; không ghi `trip_assignments`.
- [ ] Kiểm `TripStarted`/`TripCompleted` nhận `driverId`, `driverUserId` null và listener của chúng (`execution`, `order`, `notification`) không NPE; thêm test cho listener nào cần sửa.
- [ ] `./mvnw -B verify -DskipITs`; commit `feat(dispatch): DSP-05 chuyến xe thuê ngoài (Đ-42)`.

## P14-T03 · DSP-06 nhập bù (BR-18)

**File**
- Tạo: `execution/application/{BackfillEventsUseCase,CreateBackfillUploadUseCase}.java`, `execution/web/BackfillController.java`, `execution/domain/BackfillPolicy.java`
- Sửa: `dispatch/DispatchApi.java`, `DispatchFacade.java`, `DriverStopActions.java`, `TripCompletion.java`; `execution/application/{DriverEventContext,StopMilestoneEventHandler,TaskCompletedEventHandler,StopIssueEventHandler}.java`; `execution/domain/DriverEventBatchEngine.java`; `execution/infrastructure/DriverEventStore.java` (ghi `source`, `entered_by`)
- Test: `execution/domain/BackfillPolicyTest.java`; IT `execution/BackfillIT.java`

**Giao diện**
```java
// shared giữa execution và dispatch, đặt trong DispatchApi
sealed interface Performer {
    UUID userId();
    record Driver(UUID userId) implements Performer {}          // kiểm đã được giao (BR-19)
    record Office(UUID userId) implements Performer {}          // nhập bù: không kiểm phân công, đặt backfilled
}
```
Mọi thao tác chuyến của `DispatchApi` đổi tham số `UUID driverUserId` thành `Performer performer`.

`POST /api/v1/trips/{id}/backfill-events`: `{reasonCode, note?, documentPhotoKeys[1..], events[1..50]}`; `events` cùng dạng `/driver/events:batch`; trả `results[]` cùng dạng. Chỉ nhận `TRIP_STARTED, STOP_ARRIVED, STOP_WORK_STARTED, TASK_COMPLETED, TASK_ISSUE_REPORTED, TASK_FAILED, STOP_SKIPPED, STOP_DEPARTED, TRIP_COMPLETED`.

`BackfillPolicy.check(reasonCode, activeBackfillCodes, photoKeys, eventTypes)` trả danh sách vi phạm: `REASON_REQUIRED`, `REASON_UNKNOWN`, `DOCUMENT_PHOTO_REQUIRED`, `EVENT_TYPE_NOT_ALLOWED`.

Bước:
- [ ] Test đỏ `BR18_backfillRequiresReasonAndDocumentPhoto` (policy: thiếu lý do, mã lạ, không ảnh, `SOS_RAISED` bị chặn); viết `BackfillPolicy`; xanh.
- [ ] Test `BR18_backfillSkipsClockSkewFlag` ở `DriverEventBatchEngine` (tham số `source`); viết; xanh.
- [ ] Refactor `Performer` (chưa đổi hành vi): chạy toàn bộ test xanh; commit riêng.
- [ ] IT đỏ `BR18_backfillFlagsStopAndTask`, `BR18_onlyBackfillPermissionCanBackfill` (4 vai trò còn lại 403), nhập bù đủ chuyến thuê ngoài tới `COMPLETED` không cần km.
- [ ] Handler: khi `Office`: ảnh biên bản của yêu cầu thay bằng ảnh chứng từ của lô (lưu `proofs` loại `DOCUMENT_PHOTO` gắn từng sự kiện việc), không đòi ảnh, chữ ký, ảnh đồng hồ; vẫn đòi `recipientName` khi khách yêu cầu; không mở ca (`shiftStore`), không ghi vị trí.
- [ ] `driver_events`: `source = BACKFILL`, `entered_by` = người nhập, `driver_id`/`driver_user_id` = tài xế của chuyến (null nếu thuê ngoài), `device_id` null; lý do và ghi chú lưu trong `payload`. Nhật ký `TRIP_BACKFILLED`.
- [ ] `StopTaskCompleted.backfilled = true`; dữ kiện phát sinh của chuyến thuê ngoài không có `driver_id` (test `TripBillableTest`).
- [ ] Phát lại cùng `eventId` không ghi hai lần (BR-15). Commit `feat(execution): DSP-06 nhập bù thay tài xế (BR-18)`.

## P14-T04 · DOC-01 chứng từ gốc (BR-20)

**File**
- Tạo: `db/migration/V202612110900__documents_create_paperwork.sql` (DDL Đ-05 + cột chung); `documents/domain/{Paperwork,PaperworkStatus}.java`; `documents/infrastructure/PaperworkStore.java`; `documents/application/{ListPaperworkUseCase,ReceivePaperworkUseCase,ReturnPaperworkUseCase,PaperworkListener}.java`; `documents/web/PaperworkController.java`; `shared/events/documents/PaperworkStatusChanged.java`
- Test: `documents/domain/PaperworkTest.java`; IT `documents/PaperworkIT.java`

**Giao diện**
```java
enum PaperworkStatus { NOT_REQUIRED, NOT_COLLECTED, COLLECTED_BY_DRIVER, RECEIVED_BY_OFFICE, RETURNED_TO_CUSTOMER }
final class Paperwork {
    static PaperworkStatus initial(boolean required);
    static List<PaperworkStatus> collect(PaperworkStatus from);          // rỗng khi không đổi
    static List<PaperworkStatus> receive(PaperworkStatus from);          // NOT_COLLECTED → 2 bước (Đ-42)
    static PaperworkStatus returnToCustomer(PaperworkStatus from, boolean returnRequired);
}
record PaperworkStatusChanged(UUID eventId, Instant occurredAt, UUID companyId, UUID orderId,
        UUID customerId, String status, @Nullable UUID driverId) implements DomainEvent {}
```
`GET /paperwork?status=&driverId=&customerId=&page=&size=`; `POST /paperwork/{orderId}/receive|return-to-customer` thân `{version, note?}`.

Bước:
- [ ] Test đỏ `BR20_cannotSkipStep` (`returnToCustomer` từ `NOT_COLLECTED`/`COLLECTED_BY_DRIVER` ném `INVALID_STATE_TRANSITION`), `BR20_returnOnlyWhenCustomerRequires`, `BR20_notRequiredWhenCustomerDoesNotNeedPaperwork`, `BR20_receiveFromNotCollectedRecordsBothSteps`; viết `Paperwork`; xanh.
- [ ] Migration + store.
- [ ] Listener `OrderCreated` (tạo bản ghi) và `StopTaskCompleted` (`paperworkCollected`), dùng `ProcessedEventRegistry`; IT phát lại không đổi gì.
- [ ] Ba use case + controller; mỗi lần đổi trạng thái phát `PaperworkStatusChanged` và `AuditRecord` (`Paperwork`); IT quyền (`paperwork.office` chỉ kế toán).
- [ ] Commit `feat(documents): DOC-01 chứng từ gốc (BR-20)`.

## P14-T01 · TRK-02 nguồn vị trí thiết bị

**File**
- Tạo: `db/migration/V202612111000__tracking_create_device_tables.sql` (`device_mappings`, `trip_tracks`, `provider_raw_samples`, `active_trips`; quyền `DELETE` cho `provider_raw_samples`); `tracking/application/{VehiclePositionProvider,DevicePollJob,StalePositionJob,GetDeviceMappingsUseCase,PutDeviceMappingsUseCase,ActiveTripListener}.java`; `tracking/domain/{PlateNormalizer,StalePositionPolicy}.java`; `tracking/infrastructure/{SimulatedPositionProvider,DeviceStore}.java`; `tracking/web/DeviceMappingController.java`; `shared/events/tracking/VehiclePositionStale.java`; `dispatch/application/StalePositionListener.java`
- Sửa: `TrackingLocationStore` (+ `insertDevicePoints` bằng batch `on conflict do nothing`), `application.yaml` (`tms.tracking.provider: none|simulated`), `infra/terraform/modules/tms-env/alarms.tf`

**Giao diện**
```java
interface VehiclePositionProvider {
    PositionBatch fetch(ProviderCursor cursor);
    Optional<BigDecimal> distanceKm(String deviceId, Instant from, Instant to);
}
record ProviderCursor(@Nullable String value) {}
record PositionBatch(List<DevicePosition> positions, ProviderCursor next, @Nullable String rawJson) {}
record DevicePosition(String deviceId, Instant recordedAt, double lat, double lon,
        @Nullable Float speedKmh, @Nullable Short headingDeg, @Nullable BigDecimal odometerKm) {}
record VehiclePositionStale(UUID eventId, Instant occurredAt, UUID companyId, UUID vehicleId, UUID tripId,
        @Nullable Instant lastRecordedAt) implements DomainEvent {}
```
`PUT /tracking/device-mappings`: `{mappings:[{deviceId, vehicleId}]}`, biển số chuẩn hoá lấy từ `FleetApi`; thiết bị đổi xe thì đóng bản ghi cũ (`active_to`).

Bước:
- [ ] Test `PlateNormalizer` ("29c-123.45" → "29C12345") và `StalePositionPolicy` (9 phút: không; 11 phút: có; đã báo rồi: không); viết; xanh.
- [ ] Migration + `DeviceStore`; IT ghép thiết bị, đổi xe, quyền `fleet.write`.
- [ ] `SimulatedPositionProvider`: một tuyến cố định (danh sách toạ độ trong lớp), vị trí tính từ `Clock`; test với `Clock` cố định.
- [ ] `DevicePollJob` (`@Scheduled` theo `tracking.poll_interval_s`, ShedLock, `@SystemOnly`): ghi điểm `DEVICE`, upsert `vehicle_last_positions` (chỉ khi mới hơn), phát SSE `position` sau commit, lưu 1% mẫu gốc; IT gọi hai lần không trùng điểm.
- [ ] `ActiveTripListener` + `StalePositionJob` + `StalePositionListener` (`WorkItem` `DATA_ANOMALY`); IT phát lại không tạo hai việc.
- [ ] Số đo `tms.tracking.positions.received`, cảnh báo "không có dữ liệu 15 phút" trong `alarms.tf`; `bash infra/tests/terraform-check.sh`.
- [ ] Commit `feat(tracking): TRK-02 nguồn vị trí thiết bị, bản giả lập và cảnh báo mất tín hiệu (Đ-42)`.

## P14-T05 · Màn hình web điều phối

**File** (dưới `frontend/apps/admin/src/features/`, mỗi tính năng có `vi.ts`; chạy `pnpm gen:api` trước)
- Gắn thiết bị: trang trong khu đội xe (`fleet.write`).
- Chuyến thuê ngoài: lựa chọn loại chuyến khi lập; chọn nhà xe, gợi ý biển số và tài xế từ `/carriers`, vẫn gõ tay được; ẩn nút gán xe.
- Nhập bù: dòng thời gian điểm/việc trong chi tiết chuyến (`trip.backfill`): nhập giờ (giờ Việt Nam), kết quả, người nhận, km tuỳ chọn; bắt buộc lý do và ảnh.
- Chứng từ gốc: danh sách lọc theo tài xế, khách, trạng thái; nút "Đã nhận" / "Đã trả khách" (`paperwork.office`).
- Test Vitest: `BR18_formBlocksSubmitWithoutReasonOrPhoto`, `BR20_returnButtonHiddenWhenNotRequired`; Playwright `frontend/e2e/outsourced-backfill.spec.ts` (luồng 8, phần thuê ngoài và nhập bù).
- Nhãn trạng thái chứng từ ở `packages/domain`. Commit `feat(admin): DSP-05 DSP-06 DOC-01 TRK-02 màn hình`.

## Cuối phase

- [ ] Tab 3 (4 bảng), tab 4 (endpoint, `VehiclePositionStale`, thân `POST /trips`), Đ-42, `docs/plan/README.md`.
- [ ] `spec-reviewer` trên diff, `tms-done-check`.
- [ ] P14-T06 (thực địa 3–5 tài xế): chủ dự án tổ chức, không nằm trong PR.

## Còn chặn

- ADR-08 chưa chọn nhà cung cấp GSHT: chỉ làm interface và bản giả lập; adapter thật (`RestClient`, Resilience4j, WireMock) làm sau.
