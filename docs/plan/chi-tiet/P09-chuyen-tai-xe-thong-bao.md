# Plan chi tiết P09 · Lõi chuyến, chuyến của tài xế, thông báo, giấy vận tải

> Lập 2026-12-07 từ `master` sau khi merge P08 (PR #64); sửa cùng ngày sau khi rà lại trước khi làm. Làm bằng `/tms-phase P09-Tyy`, mỗi task một nhánh, một PR (< ~400 dòng không tính mã sinh), TDD.

**Goal:** tài xế nhận thông báo khi có chuyến, xem chuyến kể cả khi mất sóng, nhận hoặc từ chối, mở giấy vận tải (PLT-03, DRV-02, BR-19, BR-29 phần từ chối).

**Architecture:** `dispatch` giữ chuyến, điểm dừng, việc; nó gọi `order`, `fleet`, `masterdata`. `execution` đọc chuyến chỉ qua `DispatchApi` và xử lý sự kiện tài xế. `notification` nghe sự kiện chuyến và gọi `identity`. PWA lưu chuyến vào Dexie.

**Tech Stack:** Java 25, Spring Boot 4.1, Modulith, `JdbcClient`/JPA theo mẫu `order`, jqwik; React 19, Dexie, Workbox.

## Global Constraints

- Phụ thuộc phân hệ: `dispatch → order, fleet, masterdata, settings`; `execution → dispatch, settings`; `notification → identity, settings` (`docs/01-kien-truc.md:56-61`). Không thêm chiều nào khác.
- Sự kiện là record trong `shared.events.<phân hệ phát>`, nơi nhận idempotent qua `shared.processed_events` (`docs/04-api-su-kien.md:153-164`).
- Mỗi use case đúng một đánh dấu quyền; handler REST có `@UseCaseEndpoint`; endpoint mới thêm vào `EndpointPermissionIT`.
- Nội dung thông báo chỉ `{type, tripId, title}`, không dữ liệu cá nhân, không địa chỉ (`docs/05-ung-dung-tai-xe.md:141`).
- Họ tên, số điện thoại người liên hệ không vào cache, log hay sự kiện.
- Không đoán: tên, mã lỗi, khoá cài đặt Grep lại trong `docs/` ngay trước khi viết.
- Kiểm mỗi task: `cd backend && ./mvnw verify -DskipITs`; có giao diện thêm `cd frontend && pnpm verify`; `*IT` và `api/openapi.yaml` chạy trên CI (máy chưa có Docker), nên PR phải nhắm vào `master`.

## Căn cứ

| Nội dung | Ở đâu |
| --- | --- |
| Máy trạng thái chuyến, điểm dừng, việc | `docs/02-nghiep-vu.md:65-116` |
| Một điểm dừng gộp nhiều việc (ví dụ) | `docs/02-nghiep-vu.md:59` |
| BR-19, BR-29 | `docs/02-nghiep-vu.md:163`, `:173` |
| DDL `trips`, `stops`, `stop_tasks`; chỉ mục; quyền DB | `docs/03-co-so-du-lieu.md:116-175`, `:365-375`, `:379-387` |
| DDL `trip_assignments`, `push_subscriptions`, `notifications` | `docs/dinh-chinh-dac-ta.md:151-158`, `:171-182`, `:588-597` |
| Endpoint `/trips`, `/notifications`, `/driver/trips`, `/driver/push-subscriptions`; "`GET` theo ID" | `docs/04-api-su-kien.md:61`, `:75`, `:105-108`, `:142-149` |
| Sự kiện `OrderUpdated`, `OrderCancelled`, `Trip*`, `StopTaskChanged`, `SyncConflictDetected` | `docs/04-api-su-kien.md:168-180` |
| Sự kiện tài xế `TRIP_SEEN/ACCEPTED/REJECTED`, `CHANGE_ACKNOWLEDGED` | `docs/05-ung-dung-tai-xe.md:57-60` |
| Không từ chối sự kiện chỉ vì trạng thái đã đổi | `docs/05-ung-dung-tai-xe.md:115-120` |
| Thông báo đẩy, giấy vận tải | `docs/05-ung-dung-tai-xe.md:138-149`, `docs/dinh-chinh-dac-ta.md:876-899` |
| Tài xế trong chuyến được xem người liên hệ của khách | `docs/07-bao-mat.md:87` |
| Chép yêu cầu bằng chứng lúc gửi; `driver_user_id` | `docs/dinh-chinh-dac-ta.md` § Đ-24, § Đ-27 |
| Lý do từ chối nhóm `REJECT`; `driver.history_days`, `dispatch.unseen_alert_min` | `docs/dinh-chinh-dac-ta.md:473`, `:493`, `:498` |

## Quyết định mới → Đ-37 (ghi vào tab trong PR đầu tiên dùng tới)

### Chủ dự án đã chốt (2026-12-07)

1. **Hẹn lại điểm đang nằm trong chuyến thì chặn:** điểm `PLANNED` hoặc `IN_PROGRESS` → 409 `INVALID_STATE_TRANSITION`. Chuyến chưa chạy: thu hồi hoặc bỏ điểm trước. Chuyến đang chạy: hẹn lại sau khi điểm được ghi `FAILED`.
2. **Chưa lọc theo chi nhánh:** `trips.branch_id` được lưu nhưng chưa dùng để lọc.
3. **`GET /api/v1/driver/trips/{id}`** (`driver.self`): chuyến không phải của mình hoặc không còn được xem → 404 (BR-19).
4. **Sự kiện tài xế đến muộn:** người đang hoặc từng được giao chuyến mà tiền điều kiện không còn đúng → `CONFLICT`, ghi `driver_events`, phát `SyncConflictDetected` (BR-16). `REJECTED` chỉ khi chuyến không tồn tại, người gửi chưa từng được giao, hoặc thiếu trường.
5. **`tripVersion` của `CHANGE_ACKNOWLEDGED` là `waybill_version`.**
6. **Sự kiện `Trip*` mang `tripCode`** vì `notification` không được gọi `dispatch`.

### Quyết định kỹ thuật, chủ dự án duyệt 2026-12-07

7. `dispatch.trips.waybill_version int not null default 1`: Đ-18 yêu cầu số phiên bản giấy vận tải, DDL chưa có cột. Tăng khi xe, tài xế hoặc điểm của chuyến đổi; không dùng `version` (khoá lạc quan) vì nó tăng cả khi tài xế bấm xem. Quyết định 5 dựa vào cột này.
8. `ordering.order_points.stop_task_changed_at timestamptz`: `order` bỏ qua `StopTaskChanged` có `occurredAt` cũ hơn giá trị này.
9. `GET /driver/trips` trả thêm `visibleTripIds`: mọi chuyến tài xế còn được xem. Chỉ với con trỏ `since`, máy không biết chuyến nào đã bị thu hồi để xoá.
10. `dispatch` nghe thêm `OrderUpdated` (tab 4 hiện chỉ ghi `documents`): đơn đã vào chuyến thì cập nhật `trips.updated_at`, tăng `waybill_version` và phát `TripChanged`, để máy tài xế tải lại. Sự kiện không cho biết trường nào đổi, nên lần sửa nào cũng tính, kể cả khi giấy vận tải không đổi.
11. **Gộp và sắp điểm khi tạo chuyến:** mọi điểm lấy theo thứ tự `orderIds`, rồi mọi điểm giao; các điểm cùng loại có cùng `location_id` gộp thành một điểm dừng. Địa chỉ nhập tay không gộp. Sắp lại bằng tay ở P10.
12. `TRIP_SEEN` đến khi chuyến đã `ACCEPTED` trở đi và vẫn của người đó: `APPLIED`, không đổi gì, không tạo xung đột.

## Câu hỏi mở (không chặn việc bắt đầu)

- Số giấy phép kinh doanh vận tải, địa chỉ, điện thoại công ty (`shared.companies`) đang trống và đặc tả không có endpoint để nhập. P09 chỉ đọc và hiện; **ai nhập, bằng cách nào** cần chốt trước khi phát hành giấy vận tải.

## Review lại file phase

- Thiếu so với tab 4: `dispatch` phải nghe `OrderCancelled` (huỷ việc tại điểm, báo tài xế). Đưa vào T01e.
- `POST /trips/{id}/cancel` thuộc P10: P09 khai báo record `TripCancelled` và viết nơi nhận ở `notification`, chưa có chỗ phát.
- Task quá lớn cho một PR được tách: T01 thành T01a…T01e, T04 thành T04a…T04c, T05 thành T05a…T05c.

---

### T01a · Hai việc để lại từ P08

**Files:** `db/migration/V…__ordering_stop_task_changed_at.sql`; `order/application/StopTaskChangedListener.java`, `OrderStatusRecalculator.java`, `RescheduleOrderUseCase.java`; `order/infrastructure/OrderStore.java`; `apps/admin/src/features/orders/OrderDialogs.tsx`; `docs/{02,03,04}-*.md`, `docs/dinh-chinh-dac-ta.md`.

- [ ] Viết IT đỏ: `BR05_rejectsRescheduleOfPlannedPoint`, `BR05_rejectsRescheduleOfInProgressPoint`, `ignoresStopTaskChangedOlderThanLastApplied`.
- [ ] Migration: `alter table ordering.order_points add column stop_task_changed_at timestamptz;`
- [ ] Listener cập nhật điểm với điều kiện `stop_task_changed_at is null or stop_task_changed_at <= :occurredAt`.
- [ ] `RescheduleOrderUseCase`: thêm `PLANNED`, `IN_PROGRESS` vào điều kiện không hẹn lại được.
- [ ] Hộp "Hẹn giao lại" không liệt kê điểm `PLANNED`, `IN_PROGRESS`.
- [ ] Ghi Đ-37, kiểm, commit `feat(order): ORD-03 chặn hẹn lại điểm đang trong chuyến (BR-05, Đ-37)`.

Giới hạn đã biết: so `occurredAt` không phân biệt được hai sự kiện cùng thời điểm của cùng một điểm. P09 không phát như vậy; P10/P12 (chuyển việc sang chuyến khác trong một giao dịch) phải xử lý, ghi vào "Điểm chặn" của P10.

### T01b · Bảng `dispatch` và máy trạng thái chuyến

**Files:** `db/migration/V…__dispatch_create_trips.sql` (`trips` + `waybill_version`, `stops`, `stop_tasks`, `trip_assignments`, chỉ mục tab 3, quyền `tms_app`: `trip_assignments` chỉ ghi thêm); `dispatch/domain/{TripStatus,TripKind,StopStatus,StopTaskStatus,TripTransition,Trip,StopStatusCalculator}.java`; test cùng tên trong `src/test`.

**Produces:** `sealed interface TripTransition` (`Dispatch`, `Recall`, `Accept`, `Reject`, `Start`, `Transfer`, `Complete`, `Cancel`); `TripStatus Trip.apply(TripStatus from, TripKind kind, TripTransition t)` ném `BusinessRuleViolation(INVALID_STATE_TRANSITION)`.

- [ ] Test đỏ cho từng mũi tên của sơ đồ và từng mũi tên cấm (xe công ty không `DRAFT → IN_PROGRESS`; `TRANSFERRED` không huỷ được).
- [ ] jqwik: mọi chuỗi chuyển ngẫu nhiên chỉ đi theo sơ đồ tab 2.
- [ ] Viết domain, migration; `./mvnw verify -DskipITs`; commit.

### T01c · API đọc cho `dispatch`

**Files:** `order/OrderApi.java` + `OrderFacade`; `masterdata/MasterdataApi.java` + `MasterdataFacade`; `fleet/FleetApi.java` + `FleetFacade`; `shared` (đọc hồ sơ công ty).

**Produces:**
- `OrderApi.dispatchViews(UUID companyId, Collection<UUID> orderIds)`: mã đơn, khách, hợp đồng, `cargoDescription`, khối lượng, điểm (lượt mới nhất: loại, địa điểm, địa chỉ, toạ độ, khung giờ, **tên và số điện thoại người liên hệ**), dòng hàng.
- `MasterdataApi`: tên khách hàng, số hợp đồng, địa điểm (địa chỉ, toạ độ, `geofenceRadiusM`).
- `FleetApi`: biển số xe và rơ-moóc, họ tên tài xế (qua `IdentityApi`).
- `shared`: tên công ty, `transport_license_no`, `address_text`, `phone` (cột đã có, được phép trống).

- [ ] IT đỏ cho từng phương thức: đúng dữ liệu, và dữ liệu công ty khác không trả.
- [ ] Viết mã, commit.

### T01d · Tạo chuyến, gán, xem

**Files:** `dispatch/application/{CreateTrip,AssignTrip,GetTrip}UseCase.java`; `dispatch/domain/StopPlanner.java`; `dispatch/infrastructure/TripStore.java`; `dispatch/web/TripController.java`; `EndpointPermissionIT`; `TripApiIT`.

**Produces:** `POST /trips` (`Idempotency-Key`, `orderIds`), `GET /trips/{id}`, `POST /trips/{id}/assign` (kèm `version`). Quyền `trip.read` / `trip.dispatch`.

- [ ] Test đỏ cho `StopPlanner` (quyết định 11): hai đơn chung kho lấy cho 3 điểm dừng như ví dụ tab 2; địa chỉ nhập tay không gộp.
- [ ] IT đỏ: tạo chuyến sinh mã `CX-yymm-nnnnn` và phát `StopTaskChanged` (đơn sang `ASSIGNED`); đơn cha đã tách bị chặn; một điểm không vào được hai chuyến; gán chép `driver_user_id`.
- [ ] Gán xe chưa kiểm BR-07/08/09: ghi `// P10 thêm EligibilityPolicy`.
- [ ] Viết mã, ghi `trip_assignments` và `AuditRecord`; cập nhật tab 4; commit.

### T01e · Gửi, thu hồi, nghe đơn đổi và huỷ

**Files:** `dispatch/application/{DispatchTrip,RecallTrip}UseCase.java`, `OrderCancelledListener.java`, `OrderUpdatedListener.java`; `shared/events/dispatch/{TripDispatched,TripChanged,TripRecalled,TripCancelled}.java`.

**Produces:** `POST /trips/{id}/dispatch|recall` (kèm `version`). Mỗi record `Trip*` mang `tripId`, `tripCode`, `driverUserId`. Mọi thay đổi điểm hoặc việc đều cập nhật `trips.updated_at` (T02 dựa vào đó).

- [ ] IT đỏ: gửi chuyến chép yêu cầu bằng chứng của khách vào việc; thu hồi về `DRAFT`; huỷ đơn thì việc `CANCELLED`, `waybill_version` tăng, phát `TripChanged`; sửa đơn đã vào chuyến thì `updated_at` và `waybill_version` tăng, phát `TripChanged`.
- [ ] Hẹn lại có thể lọt vào lúc `StopTaskChanged` chưa tới `order`: nghe `OrderUpdated` thấy việc đang trỏ tới điểm đã có lượt mới hơn thì huỷ việc đó (IT).
- [ ] Viết mã, cập nhật bảng sự kiện tab 4 (`dispatch` nhận `OrderUpdated`), commit.

### T02 · `GET /driver/trips?since=` và `/{id}` (DRV-02, BR-19)

**Files:** `dispatch/DispatchApi.java` + `DispatchFacade`; `execution/application/{GetDriverTrips,GetDriverTrip}UseCase.java`; `execution/web/DriverTripsController.java`; `EndpointPermissionIT`.

**Produces:**
- `DriverTripsPage DispatchApi.driverTrips(UUID companyId, UUID driverUserId, @Nullable Cursor since, Instant historyFrom)`: `trips` (điểm, việc, hàng, người liên hệ, yêu cầu bằng chứng, xe, trường giấy vận tải, `waybillVersion`), `visibleTripIds`, `nextCursor` (mốc giờ được hỏi; đơn giản hơn cặp `(updated_at, id)` vì đã có khoảng chồng lấn và không phân trang).
- `Optional<DriverTrip> DispatchApi.driverTrip(companyId, driverUserId, tripId, historyFrom)`.

- [ ] IT đỏ: `BR19_driverSeesOwnDispatchedTrip`, `BR19_otherDriverTripReturns404` (qua `/{id}`), `BR19_completedTripOlderThanHistoryHidden`, `BR19_draftTripHidden`, `recalledTripLeavesVisibleTripIds`, `lateCommittedChangeIsStillReturned`.
- [ ] Lọc bằng SQL theo `driver_user_id`; số ngày đọc từ `driver.history_days`.
- [ ] Con trỏ lùi một khoảng chồng lấn (hằng số kỹ thuật, 2 phút) để không sót giao dịch commit muộn; máy tài xế ghi đè theo ID nên nhận lại không sao.
- [ ] Viết mã, thêm endpoint `/{id}` vào tab 4, commit.

### T03 · Nhận, từ chối, đã xem (BR-29, BR-16)

**Files:** `execution/application/TripEventHandler.java` (implements `DriverEventHandler`), `ActiveTripChecker.java` (nối `DispatchApi`); `dispatch/DispatchApi.java`; `shared/events/dispatch/{TripAccepted,TripRejected}.java`; `shared/events/execution/SyncConflictDetected.java`.

**Produces:** `DispatchApi.markSeen / accept / reject / acknowledgeChange(companyId, driverUserId, tripId, …)` trả `APPLIED | CONFLICT | NOT_ASSIGNED`; `hasTripInProgress(companyId, driverUserId)`.

"Từng được giao": `trip_assignments` chỉ lưu `driver_id`, nên `dispatch` lấy các `driver_id` trong lịch sử của chuyến rồi so `userId` qua `FleetApi.findDriver`. Không thêm cột.

- [ ] Test đỏ: `BR29_rejectRequiresReason`, `BR29_rejectReturnsTripToDraftAndUnassignsDriver`, nhận chuyến sang `ACCEPTED`.
- [ ] Test đỏ cho quyết định 4 và 12: `BR16_acceptAfterRecallIsConflictAndStored`, `BR16_eventAfterDriverReplacedIsConflict`, `BR19_neverAssignedDriverIsRejected`, `lateTripSeenIsApplied`.
- [ ] `TRIP_SEEN` ghi `first_seen_at` một lần; `CHANGE_ACKNOWLEDGED` chỉ lưu ở `driver_events`.
- [ ] Viết mã, commit. Việc cần xử lý từ `SyncConflictDetected` và cảnh báo `TRIP_UNSEEN` sau `dispatch.unseen_alert_min` phút thuộc P10/P12.

### T00 · Thử thư viện Web Push (ADR-16), làm song song

- [ ] Nhánh riêng, không merge vào `backend/`: thử `dev.blanke.webpush` và `zerodep-web-push-java` trên Java 25 với VAPID, gửi tới Chrome Android và Safari iOS (PWA đã cài).
- [ ] Ghi § Kết quả của ADR-16; **chủ dự án duyệt**. Cần chủ dự án bấm cho phép thông báo trên máy thật.

### T04a · Thông báo trong ứng dụng (PLT-03)

**Files:** migration `notification.notifications`; `notification/{application,infrastructure,web}`; `identity/IdentityApi.java`.

**Produces:** `IdentityApi.userIdsWithPermission(companyId, Permission)`; `GET /notifications`, `POST /notifications/{id}/read` (`@AuthenticatedOnly`).

- [ ] Test đỏ: sự kiện phát lại không tạo hai thông báo; tiêu đề có mã chuyến, không có số điện thoại, địa chỉ; chỉ đọc được thông báo của mình (404).
- [ ] Nơi nhận `TripDispatched`, `TripChanged`, `TripRecalled`, `TripCancelled` (ưu tiên `HIGH`) tới tài xế; `TripRejected` tới người có `trip.dispatch`.
- [ ] Viết mã, commit.

### T04b · Đăng ký đẩy và `PushSender`

**Files:** migration `identity.push_subscriptions` (kèm `grant delete` cho `tms_app`, Đ-09); `identity/application/{Register,Delete}PushSubscriptionUseCase.java`, `identity/web/DriverPushController.java`; `notification` (`PushSender`).

**Produces:** `interface PushSender { PushResult send(Subscription s, PushMessage m); }`, `record PushMessage(String type, UUID tripId, String title)`, bản giả trong bộ nhớ; `IdentityApi.pushSubscriptionsOf`, `removePushSubscription`; `POST, DELETE /driver/push-subscriptions` (`driver.self`).

- [ ] Test đỏ: đăng ký trả 404/410 thì xoá; nội dung chỉ `{type, tripId, title}`; `TripCancelled` gửi `Urgency: high`.
- [ ] Viết mã, commit.

### T04c · Bản gửi thật

- [ ] Chỉ làm sau khi ADR-16 được duyệt; khoá VAPID từ biến môi trường; ghim phiên bản thư viện trong `pom.xml`.
- [ ] Bản gửi thật: đặt timeout ngắn hoặc gửi ngoài giao dịch DB (`PushDeliveryListener` đang gửi trong giao dịch của nơi nhận); kiểm địa chỉ IP lúc kết nối, vì tên miền công khai có thể trỏ về mạng nội bộ.

### T05a · PWA: đồng bộ, danh sách, chi tiết

**Files:** `apps/driver/src/db/driverDb.ts` (`trips`, `stops`, `tasks`, nâng phiên bản Dexie giữ nguyên `outbox`, `blobs`), `sync/syncEngine.ts`, `screens/{TripListScreen,TripDetailScreen}.tsx`, `packages/domain` (nhãn trạng thái chuyến).

- [x] Test đỏ: đồng bộ xoá chuyến (cùng người liên hệ) không còn trong `visibleTripIds`; nhận lại cùng chuyến không nhân đôi.
- [x] Viết mã, commit. Chỉ mục Dexie không đổi nên không nâng phiên bản.

### T05b · Nhận, từ chối, thay đổi từ điều phối

- [x] Test đỏ: từ chối bắt buộc chọn lý do; `waybillVersion` tăng thì hiện thông báo, bấm "Đã xem" gửi `CHANGE_ACKNOWLEDGED`; kết quả `CONFLICT` hiện "Điều phối sẽ kiểm tra".
- [x] Viết mã, commit.

### T05c · Giấy vận tải và thông báo đẩy

**Files:** `screens/WaybillScreen.tsx`, `sw.ts`, `packages/domain` (trường giấy vận tải).

- [x] Test đỏ: giấy vận tải chỉ mở từ `ACCEPTED`, dựng từ dữ liệu trên máy.
- [x] `push` và `notificationclick` mở đúng chuyến; iPhone chỉ xin quyền từ một lần bấm.
- [x] Đánh dấu danh sách trường "chờ đối chiếu NĐ 158/2024".

Còn cho T04c: app chỉ đăng ký đẩy khi có khoá công khai VAPID (`VITE_VAPID_PUBLIC_KEY` lúc build). Ảnh được dựng một lần rồi đưa từ `staging` sang `production`, nên nguồn khoá thật phải chốt cùng ADR-16 (có thể trả qua `/driver/bootstrap`).

### T06 · Dữ liệu demo và kiểm thử đầu cuối

- [x] `ops/seed/seed.sql`: chuyến `DISPATCHED` cho tài xế demo, thông tin công ty giả lập cho giấy vận tải.
- [x] `frontend/e2e/driver-trips.spec.ts`: nhận chuyến, mở giấy vận tải khi offline (đã viết; chưa chạy được vì chưa có hệ thống chạy thật).
- [x] Cập nhật trạng thái P09 trong `docs/plan/README.md`.

## Thứ tự

T01a → T01b → T01c → T01d → T01e → T02 → T03 → T04a → T04b → T05a → T05b → T05c → T06. T00 làm lúc nào cũng được, chỉ chặn T04c.

## Chưa đạt được trong phase này nếu không có chủ dự án

- Thông báo đẩy trên máy thật: cần T00 và thiết bị.
- Demo M3 trên `staging`: P03 chưa `apply` lên AWS. Web quản trị chưa có màn hình lập chuyến (P10), nên bước tạo và gửi chuyến làm qua API.
- Playwright: cần hệ thống chạy thật (máy chưa có Docker, CI chưa chạy Playwright).

## Lệch so với đặc tả

Mười hai điểm ở mục "Quyết định mới → Đ-37": cả 12 điểm đã được chủ dự án duyệt ngày 2026-12-07.
