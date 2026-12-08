# Plan chi tiết P10 · Lập chuyến, gán xe có ràng buộc, màn hình điều phối, nhắc hạn giấy tờ

> Lập 2026-12-08 từ `master` `000f7f0` (sau PR #65). Làm bằng `/tms-phase P10-Tyy`, mỗi task một nhánh, một PR (< ~400 dòng không tính mã sinh), TDD (`superpowers:test-driven-development`).

**Goal:** điều phối lập và sửa chuyến, chỉ gán được xe và tài xế đủ điều kiện, huỷ chuyến, xem màn hình điều phối và việc cần xử lý; giấy tờ sắp hết hạn được nhắc (DSP-01, DSP-02, DSP-03, FLM-01; BR-07, BR-08, BR-09, BR-21, BR-29).

**Architecture:** luật gán là hàm thuần `dispatch/domain/EligibilityPolicy`; tầng `application` gom dữ liệu qua `OrderApi`, `FleetApi`, `MasterdataApi` rồi gọi nó. Việc nhắc hạn nằm ở `fleet`, báo qua sự kiện cho `notification`. `work_items` thuộc `dispatch`.

**Tech Stack:** Java 25, Spring Boot 4.1, Modulith, `JdbcClient`, ShedLock, jqwik; React 19, antd 6, TanStack Query.

## Global Constraints

- Phụ thuộc phân hệ: `dispatch → order, fleet, masterdata, settings`; `fleet → masterdata, settings, identity` (`docs/01-kien-truc.md:58-60`). `notification` không gọi `fleet`, `dispatch`: dữ liệu đi trong sự kiện.
- Không JOIN xuyên schema; không cache họ tên, số điện thoại, bảng điều phối.
- Mỗi use case đúng một đánh dấu quyền; handler có `@UseCaseEndpoint`; endpoint mới thêm vào `EndpointPermissionIT`. POST tạo mới nhận `Idempotency-Key` (`docs/04-api-su-kien.md:13`).
- Ngày nghiệp vụ theo `Asia/Ho_Chi_Minh`, thời gian lấy từ `Clock`.
- Nơi nhận sự kiện idempotent qua `shared.processed_events`; sự kiện là record trong `shared.events.<phân hệ phát>`.
- Kiểm mỗi task: `cd backend && ./mvnw verify -DskipITs` (JAVA_HOME = Corretto 25); có giao diện thêm `cd frontend && pnpm verify`; `*IT` và `api/openapi.yaml` chạy trên CI, PR phải nhắm `master`.

## Căn cứ

| Nội dung | Ở đâu |
| --- | --- |
| Máy trạng thái chuyến, điểm, việc | `docs/02-nghiep-vu.md:65-116` |
| BR-07, BR-08, BR-09 | `docs/02-nghiep-vu.md:151-153` |
| BR-21, BR-29 | `docs/02-nghiep-vu.md:165`, `:173` |
| DDL `trips`, `stops`, `stop_tasks`, `work_items` | `docs/03-co-so-du-lieu.md:119-191` |
| Chỉ mục `trips`, `work_items` | `docs/03-co-so-du-lieu.md:373-374` |
| Mã lỗi và mã lý do khi gán | `docs/04-api-su-kien.md:29-30`, `:55-57` |
| Endpoint `/fleet/expiring-documents`, `/trips…`, `/dispatch-board`, `/work-items` | `docs/04-api-su-kien.md:88`, `:105-115` |
| Sự kiện `OrderCancelled`, `Trip*`, `StopTaskChanged`, `Document*` | `docs/04-api-su-kien.md:170-188` |
| Thay đổi từ điều phối khi chuyến đang ở tài xế | `docs/05-ung-dung-tai-xe.md:46` |
| Pallet chỉ cảnh báo; loại giấy tờ; rơ-moóc; tài xế nghỉ; trả `reasons[]` | `docs/dinh-chinh-dac-ta.md` § Đ-06, § Đ-14 (`:813-823`), § Đ-16, § Đ-27 |
| `fleet.reminder_days`, `dispatch.unseen_alert_min` | `docs/dinh-chinh-dac-ta.md:496`, `:499` |
| Luồng Playwright 2 và 10 | `docs/09-quy-chuan-phat-trien.md:76`, `:84` |

## Quyết định mới → Đ-38 (ghi vào tab trong PR đầu tiên dùng tới)

### Chủ dự án đã chốt (2026-12-08)

1. **Tải cộng dồn tính dư:** cả khối lượng, thể tích, pallet của đơn lên xe ở điểm lấy đầu tiên trong chuyến, xuống ở điểm giao cuối cùng. Đơn không có điểm lấy trong chuyến thì đã ở trên xe từ đầu; không có điểm giao thì ở đến cuối. Đơn chưa khai số liệu tính là 0.
2. **Thiếu giấy tờ bắt buộc thì chặn:** loại giấy của xe có `blocks_assignment` và `has_expiry`, áp cho loại xe đó, mà không có bản ghi nào còn hạn đến ngày cuối chuyến → `DOCUMENT_EXPIRED`.
3. **Gán xe bắt buộc có `plannedStartAt`, `plannedEndAt`:** thiếu → 422 `VALIDATION_FAILED`, `errors[].code = TRIP_TIME_REQUIRED` (áp cả cho hai endpoint `eligible-*`).
4. **Kiểm lại khi sửa và gửi:** `PUT` và `dispatch` của chuyến đã gán chạy lại BR-07/08. `PUT` làm phát sinh cảnh báo BR-09 chưa xác nhận → 409.

### Đề xuất của agent, chủ dự án duyệt 2026-12-08

5. Xe thiếu tải trọng mà chuyến có hàng → `OVER_CAPACITY`. Thiếu thể tích thùng → không xét thể tích. `required_vehicle_type_id` của đơn chỉ hiển thị, không chặn (BR-07 không nhắc).
6. `PUT /trips/{id}` nhận ở `DRAFT`, `DISPATCHED`, `ACCEPTED`, `IN_PROGRESS`; việc không còn `PENDING` không bỏ được, điểm đã đến giữ nguyên chỗ.
7. `cancel` bắt buộc `reasonCode` nhóm `CANCEL` (như BR-04 với đơn); lý do lưu ở `audit_log` (bảng `trips` không có cột lý do).
8. Nhắc hạn gửi cho người có `trip.dispatch`; GPLX gửi thêm cho chính tài xế. Tiêu đề không có họ tên.
9. `TRIP_UNSEEN` mức `HIGH`, **một lần cho mỗi lần gửi** (file phase ghi "một lần mỗi chuyến": thu hồi rồi gửi lại sẽ không được báo). Không tự đóng.
10. `eligible-drivers` nhận thêm `?vehicleId=&trailerId=` (mặc định lấy của chuyến) vì BR-08 cần biết xe.
11. Xe và tài xế cùng không đạt: trả `VEHICLE_NOT_ELIGIBLE` trước.

## Lệch so với đặc tả

- `docs/bao-cao-cong-nghe.md:370` và file phase ghi `/dispatch-board` "bằng **một** truy vấn SQL", nhưng đơn chờ ở schema `ordering`, xe ở `fleet`, và không được JOIN xuyên schema. Làm: một truy vấn cho dữ liệu của `dispatch`, lấy đơn chờ qua `OrderApi`, xe qua `FleetApi`. Sửa câu trong báo cáo và file phase ở T05c.

## Thứ tự làm

T02 → T03 → T01 → T04 → T05 → T06. Luật gán làm trước vì `PUT` (T01) và `dispatch` phải gọi nó (quyết định 4).

---

### T02a · `EligibilityPolicy`: xe (BR-07)

**Files:** `dispatch/domain/{EligibilityPolicy,TripLoad,Eligibility}.java`; test `dispatch/domain/{TripLoadTest,VehicleEligibilityTest}.java`.

**Produces:**

```java
public sealed interface Eligibility {
    record Eligible() implements Eligibility {}
    record NeedsAcknowledgement(List<String> warnings) implements Eligibility {}
    record Rejected(List<String> reasons, List<String> warnings) implements Eligibility {}
}

public record TripLoad(BigDecimal weightKg, BigDecimal volumeM3, int pallets) {
    public record Cargo(@Nullable BigDecimal weightKg, @Nullable BigDecimal volumeM3, @Nullable Integer pallets) {}
    /** Một việc còn hiệu lực, theo thứ tự điểm. */
    public record Visit(int stopSeq, UUID orderId, boolean pickup) {}
    /** Đỉnh riêng của từng đại lượng; trong một điểm dỡ trước, bốc sau. */
    public static TripLoad peak(List<Visit> visits, Map<UUID, Cargo> cargo);
}

// trong EligibilityPolicy
record VehicleFacts(@Nullable BigDecimal payloadKg, @Nullable BigDecimal volumeM3, @Nullable Integer palletCapacity,
        @Nullable String bodyType, boolean available, boolean documentsValid) {}
record TripFacts(TripLoad peak, Set<String> requiredBodyTypes, boolean mixesNoShareCustomer) {}
static Eligibility vehicle(VehicleFacts vehicle, TripFacts trip, boolean scheduleOverlap);
```

Đầu kéo kéo rơ-moóc: tải, thể tích, pallet, kiểu thùng lấy của rơ-moóc; `available` và `documentsValid` xét cả hai (tầng `application` ghép).

- [ ] Viết test đỏ cho tải:

```java
@Test
void BR07_peakCountsSecondPickupBeforeFirstDelivery() {
    var a = UUID.randomUUID();
    var b = UUID.randomUUID();
    var cargo = Map.of(a, cargo("3000"), b, cargo("2500"));
    var peak = TripLoad.peak(List.of(pickup(1, a), pickup(2, b), delivery(3, a), delivery(4, b)), cargo);
    assertThat(peak.weightKg()).isEqualByComparingTo("5500");
}

@Test
void BR07_unloadBeforeNextPickupLowersPeak() {
    var a = UUID.randomUUID();
    var b = UUID.randomUUID();
    var cargo = Map.of(a, cargo("3000"), b, cargo("2500"));
    var peak = TripLoad.peak(List.of(pickup(1, a), delivery(2, a), pickup(3, b), delivery(4, b)), cargo);
    assertThat(peak.weightKg()).isEqualByComparingTo("3000");
}
```

Thêm ca: đơn hai điểm giao chỉ trừ ở điểm cuối; đơn chỉ có điểm giao đã ở trên xe từ đầu; đơn thiếu số liệu tính 0.

- [ ] Test đỏ mỗi mã một ca đạt, một ca vi phạm: `BR07_{blocks,allows}{OverCapacity,OverVolume,BodyType,ExpiredDocument,UnavailableVehicle}`, `BR07_blocksUnknownPayloadWhenLoaded`, `BR09_warnsOverPalletCapacity`, `BR09_noPalletWarningWhenDataMissing`, `BR09_warnsNoShareCustomer`, `BR09_warnsScheduleOverlap`.
- [ ] Viết mã, chạy xanh; thêm property jqwik: đỉnh ≤ tổng mọi đơn và ≥ đơn nặng nhất.
- [ ] Commit `feat(dispatch): DSP-02 luật chọn xe và tải cộng dồn (BR-07)`.

### T02b · `EligibilityPolicy`: tài xế (BR-08, BR-09)

**Produces:** `record DriverFacts(boolean suspended, @Nullable String licenseReason, boolean onLeave)`; `static Eligibility driver(DriverFacts, boolean scheduleOverlap)`. `licenseReason` là mã mà `LicenseClassMatcher` đã trả qua `FleetApi.checkLicenseEligibility` (`LICENSE_EXPIRED`, `LICENSE_CLASS_MISMATCH`, `MISSING_VEHICLE_WEIGHT`).

- [ ] Test đỏ: `BR08_{blocks,allows}…` cho bốn mã; `BR09_warnsDriverOnLeave`; một tài xế vừa tạm ngưng vừa hết hạn GPLX trả đủ hai lý do.
- [ ] Viết mã, xanh, commit.

### T03a · Gom dữ liệu và `GET /trips/{id}/eligible-vehicles|drivers`

**Files:** `fleet/FleetApi.java` + `FleetFacade` (thêm `listVehicles`, `listDrivers`, `hasValidBlockingDocuments(companyId, vehicleId, LocalDate lastDay)`); `order/OrderApi.java` (`DispatchOrder` thêm `requiredBodyType`, `totalPallets`); `dispatch/application/{EligibilityContext,ListEligibleVehiclesUseCase,ListEligibleDriversUseCase}.java`; `TripStore.overlappingAssignments(...)`; `TripController`.

- [ ] Test đỏ ở `fleet`: giấy hết hạn trước ngày cuối chuyến; thiếu hẳn bản ghi; bản gia hạn mới cạnh bản cũ hết hạn (đạt); loại không áp cho rơ-moóc (`applies_to_kinds`, kiểm lại seed `BADGE`).
- [ ] Trùng lịch: chuyến khác chưa `COMPLETED`/`CANCELLED`, cùng xe, rơ-moóc hoặc tài xế, `a.start < b.end && b.start < a.end`. IT dùng chỉ mục `(vehicle_id, planned_start_at)`.
- [ ] Hai use case `@RequiresPermission(TRIP_DISPATCH)`, trả `{id, nhãn, reasons[], warnings[]}`; thiếu giờ → `TRIP_TIME_REQUIRED`.
- [ ] `EndpointPermissionIT`, `openapi.yaml`; commit.

### T03b · `assign` và kiểm lại khi `dispatch`

**Files:** `AssignTripUseCase` (thay dòng `// P10 thêm EligibilityPolicy`), `DispatchTripUseCase`, `TripController.AssignTripRequest` (thêm `acknowledgedWarnings` không bắt buộc), `TripStore.insertAssignment` (ghi `acknowledged_warnings`), bộ dựng Problem Details (409 trả `warnings[]`).

- [ ] IT đỏ: `BR07_assignRejectsOverCapacityWith422`, `BR08_assignRejectsExpiredLicense`, `BR09_assignWithoutAcknowledgementWritesNothing` (đếm `trip_assignments`, `version` không đổi), `BR09_assignStoresAcknowledgedWarnings`, `BR07_dispatchRejectsVehicleMovedToMaintenanceAfterAssign`.
- [ ] So thân lỗi với ví dụ ở `docs/04-api-su-kien.md:37-50`.
- [ ] Viết mã, xanh, commit.

### T01a · `GET /trips` và `PUT /trips/{id}`

**Files:** `dispatch/application/{ListTripsUseCase,UpdateTripUseCase}.java`; `TripStore`; `TripController`.

**Produces:** `GET /trips?date=&status=&page=&size=` → `PageResult` (`trip.read`). `PUT` nhận `{version, orderIds, stopSequence?, plannedStartAt, plannedEndAt, acknowledgedWarnings?}`: `orderIds` là tập đơn đầy đủ, `stopSequence` là thứ tự các `stopId` đang có, điểm mới nối cuối.

- [ ] IT đỏ: thêm đơn; bỏ đơn (việc `PENDING` → `CANCELLED`, phát `StopTaskChanged`); đổi thứ tự; bỏ đơn đã có việc `DONE` → 409; chuyến đang ở tài xế phát `TripChanged` và tăng `waybill_version`; việc thêm sau khi gửi được chép yêu cầu bằng chứng (Đ-24); `BR07_updateRejectsOverCapacityOnAssignedTrip`.
- [ ] Giữ nguyên việc đang có, không huỷ rồi tạo lại cùng một điểm đơn (tránh hai `StopTaskChanged` cùng `occurredAt`, xem "Điểm chặn" của file phase).
- [ ] Viết mã, xanh, commit; cập nhật tab 4.

### T01b · `POST /trips/{id}/cancel`

**Files:** `dispatch/application/CancelTripUseCase.java`; `TripController`.

- [ ] IT đỏ: huỷ từng trạng thái cho phép; `TRANSFERRED`, `COMPLETED` → 409; `IN_PROGRESS` ghi `late_cancel`; thiếu lý do → 422 `REASON_REQUIRED`; việc `PENDING` huỷ, việc `DONE` giữ; điểm đơn về `UNPLANNED`; phát `TripCancelled` (mang `driverUserId`), `StopTaskChanged`.
- [ ] Viết mã (dùng `Trip.apply(..., new TripTransition.Cancel())`), xanh, commit.

Listener `OrderCancelled` đã làm ở P09 (`dispatch/application/OrderCancelledListener.java`), không làm lại.

### T04a · Việc nhắc hạn 06:00 (BR-21)

**Files:** `shared/events/fleet/{DocumentExpiring,DocumentExpired}.java`; `fleet/domain/ReminderPolicy.java`; `fleet/application/DocumentReminderJob.java` (`@SystemOnly`, `@Scheduled(cron = "0 0 6 * * *", zone = "Asia/Ho_Chi_Minh")`, `@SchedulerLock(name = "fleet.documentReminder")`); `ComplianceDocumentStore`.

**Produces:** `static OptionalInt ReminderPolicy.due(LocalDate today, LocalDate expiresOn, List<Integer> days, @Nullable Integer lastSent)` (0 = đã hết hạn, tức `expiresOn` trước hôm nay). Sự kiện mang `documentId, ownerType, ownerId, ownerLabel` (biển số; trống với tài xế), `docTypeName, expiresOn, daysLeft, driverUserId`.

- [ ] Test đỏ: `BR21_remindsAt30_15_7Days`, `BR21_noDuplicateReminder`, `BR21_catchesUpOnceAfterMissedDays`, `BR21_expiredAfterExpiryDay`, bản đã có bản gia hạn mới hơn thì không nhắc.
- [ ] **Sửa lỗi sẵn có:** `ComplianceDocumentStore.update` không đặt lại `last_reminder_days` khi `expires_on` đổi. IT đỏ rồi sửa.
- [ ] Viết mã, xanh, commit.

### T04b · Thông báo và `GET /fleet/expiring-documents`

**Files:** `notification/application/{DocumentNotificationListener,Notifier,PushRequested}.java` (`Notifier.Message` đang cố định tham chiếu `Trip`, đổi thành `refType, refId`); `fleet/application/ListExpiringDocumentsUseCase.java`.

- [ ] IT đỏ: sự kiện phát lại không thông báo hai lần; người nhận đúng quyết định 8; thông báo chuyến cũ vẫn mở đúng chuyến trên app tài xế.
- [ ] `GET /fleet/expiring-documents` (`fleet.read`): đã hết hạn và hết hạn trong `max(fleet.reminder_days)` ngày, sắp theo ngày.
- [ ] `BR21_expiredDocumentBlocksAssignment`; xanh, commit.

### T05a · `work_items` và endpoint

**Files:** `db/migration/V…__dispatch_create_work_items.sql` (đúng DDL, chỉ mục một phần, không cấp DELETE); `dispatch/domain/WorkItem*.java`; `dispatch/application/{List,Assign,Close}WorkItemUseCase.java`; `web/WorkItemController.java`.

- [ ] IT đỏ: `OPEN → IN_PROGRESS → CLOSED`; đóng lại việc đã đóng → 409; `version` cũ → 409.
- [ ] `assign {version}` (chỉ tự nhận, chủ dự án chốt 2026-12-09), `close {version, resolutionNote}`; quyền `workitem.handle`, đọc `trip.read`.
- [ ] Xanh, commit.

Chỉ tạo loại `TRIP_UNSEEN` ở phase này. `SYNC_CONFLICT` ở P12; `STOP_ISSUE`, `INCIDENT`, `SOS` ở P13.

### T05b · Việc nền "chưa xem" (BR-29)

**Files:** `dispatch/application/UnseenTripJob.java` (mỗi phút, `@SystemOnly`, ShedLock `dispatch.unseenTrips`).

- [ ] IT đỏ: `BR29_createsTripUnseenAfterThreshold`, `BR29_noAlertWhenSeen`, `BR29_noSecondAlertForSameDispatch` (đã có việc cùng `trip_id` với `opened_at >= dispatched_at`).
- [ ] Ngưỡng đọc `dispatch.unseen_alert_min` theo từng công ty; xanh, commit.

### T05c · `GET /dispatch-board?date=`

**Files:** `dispatch/application/DispatchBoardUseCase.java`, `dispatch/infrastructure/DispatchBoardQuery.java`, `order/OrderApi.waitingOrders(companyId)`, `web/DispatchBoardController.java`.

- [ ] IT đỏ: chuyến giao với ngày chọn theo giờ Việt Nam (chuyến qua đêm hiện ở cả hai ngày); chuyến nháp chưa có giờ vẫn hiện; đơn chờ gồm `UNASSIGNED`, `RESCHEDULED`.
- [ ] `EXPLAIN` dùng chỉ mục; số truy vấn không tăng theo số chuyến.
- [ ] Sửa câu "một truy vấn SQL" (mục Lệch); xanh, commit.

### T06a · Màn hình điều phối: lập và gán chuyến

**Files:** `frontend/apps/admin/src/features/dispatch/{DispatchBoardPage,TripPanel,AssignDialog,vi}.ts(x)`, `router.tsx` (`/dispatch`), `layout/`.

- [ ] Vitest đỏ: lý do loại hiện bằng nhãn từ `packages/domain`; 409 mở hộp xác nhận và gửi lại kèm `acknowledgedWarnings`.
- [ ] Hai cột đơn chờ ↔ chuyến đang lập; nút lên/xuống; lịch xe theo ngày; `refetchInterval`.
- [ ] `pnpm gen:api`, `pnpm verify`, commit.

### T06b · Việc cần xử lý và giấy tờ sắp hết hạn

- [ ] `features/dispatch/WorkItemsPanel.tsx`, `features/fleet/ExpiringDocumentsPage.tsx` (màu theo mức); Vitest; commit.

### T06c · Dữ liệu demo và Playwright

- [ ] `ops/seed`: mọi xe demo đủ bốn loại giấy chặn gán (quyết định 2), thêm một xe có đăng kiểm hết hạn.
- [ ] `frontend/e2e/dispatch.spec.ts` (luồng 2), `expiring-documents.spec.ts` (luồng 10).
- [ ] Cập nhật README plan; commit.

## Câu hỏi mở và điểm chặn

- **Playwright chưa từng chạy** (máy không có Docker, CI không chạy). Tiêu chí ra phase đòi luồng 2 và 10 xanh: cần cài Docker, hoặc thêm job Playwright vào CI (một task riêng).
- P09 còn mở, không chặn P10: T00 và T04c (Web Push thật, ADR-16), demo M3, ai nhập thông tin công ty cho giấy vận tải, sự kiện chưa gửi khi người khác đăng nhập cùng máy.
- `license_class_rules` chưa đối chiếu Luật 36/2024/QH15: không phát hành production trước khi xong.
- Quyết định 2 đòi dữ liệu giấy tờ thật đầy đủ trước khi điều phối chạy thật (liên quan P05-T08, file Excel của khách).
