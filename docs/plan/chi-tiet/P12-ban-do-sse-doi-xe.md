# Plan chi tiết P12 · Luồng SSE, bản đồ đội xe, đổi xe, xung đột đồng bộ

> Lập 2026-12-09 từ `master` `0ab3e00` (sau PR #67). Bản thảo trình chủ dự án duyệt trước khi tạo nhánh và viết mã (`/tms-phase P12-Tyy`). Mỗi task một nhánh, một PR (< ~400 dòng không tính mã sinh).

**Goal:** điều phối thấy vị trí mới nhất cả đội xe và tin cập nhật trực tiếp qua SSE (TRK-01); đổi xe/tài xế và chuyển các việc chưa làm sang chuyến mới khi xe hỏng (DSP-04, BR-26); sự kiện tài xế đến sau khi điều phối đã đổi/huỷ được giữ nguyên và sinh WorkItem `SYNC_CONFLICT` (BR-16).

**Architecture:** `SseHub` trong `shared` nhận tin sau commit, phát qua Redis pub/sub `tms:{env}:sse`, mỗi máy gửi cho các `SseEmitter` đang giữ (virtual threads, heartbeat 25 giây). `tracking` có `location_points` (phân vùng tháng), `vehicle_last_positions` (upsert), listener `PhoneLocationsRecorded` và bảng tra cứu đồng ý. Web ghép `/fleet-map` với `/dispatch-board` theo `vehicleId`. `dispatch` thêm `transfer` và mở rộng `assign` cho chuyến đã gửi/đang chạy.

**Tech Stack:** Java 25, Spring Boot 4.1, Modulith, `JdbcClient`, Lettuce pub/sub, `SseEmitter`; React 19, TanStack Query, MapLibre GL + PMTiles; Vitest, Playwright, jqwik.

## Global Constraints

- Phụ thuộc phân hệ theo `docs/01-kien-truc.md`: `tracking` chỉ nghe sự kiện (`ConsentGranted/Withdrawn`, `PhoneLocationsRecorded`, `TripCompleted`), không gọi `dispatch`/`execution`; bản đồ ghép với `dispatch-board` ở **giao diện** (Đ-24), không JOIN xuyên schema.
- Sự kiện mới đặt ở `shared.events.<phân hệ phát>`; chỉ phân hệ chủ được khởi tạo (ADR-24, ArchUnit). `TripTransferred` thuộc `dispatch`.
- Mỗi use case một đánh dấu quyền; `GET /stream` dùng `@RequiresPermission(anyOf = {MAP_VIEW, TRIP_READ})` (Đ-25); listener và việc nền là `@SystemOnly`.
- Redis chỉ là kênh tin, không giữ dữ liệu bền: Redis tắt thì SSE mất tin, API vẫn đúng. **Không cache vị trí trong Redis** (ADR-20).
- Không ghi toạ độ, số điện thoại vào log. `PERSONAL_DATA_VIEWED` khi mở lịch sử vị trí của chuyến (`docs/07-bao-mat.md`).
- `driver_events` không bao giờ UPDATE/DELETE (BR-16). Giờ lấy từ `Clock`.
- Kiểm mỗi task: `cd backend && ./mvnw verify -DskipITs`; có giao diện thêm `cd frontend && pnpm verify`; `*IT`, `OpenApiExportIT`, oasdiff chạy trên CI khi mở PR vào `master`.

## Hiện trạng mã (đã kiểm trên `master`)

- Đã có: sự kiện `SyncConflictDetected`, `PhoneLocationsRecorded`, `TripChanged`, `StopTaskChanged`, `ConsentGranted/Withdrawn`; `execution` đã phát `SyncConflictDetected` ở `ProcessDriverEventsBatchUseCase:248` và `LocationSamplesEventHandler` phát `PhoneLocationsRecorded`; `ConsentLookupListener` của `execution`; `AssignTripUseCase`, `TripController`, `WorkItem` (P10).
- Chưa có: `SseHub`, `/stream`, `/fleet-map`, bảng `tracking.*`, listener ở `tracking`, `TripTransferred`, `/trips/{id}/transfer`, listener `dispatch` tạo WorkItem `SYNC_CONFLICT`. `refetchInterval: 30_000` tạm ở `DispatchBoardPage`, `WorkItemsPanel`. `TRANSFERRED` đã có trong enum/trạng thái (`StopStatus`, `StopTaskStatus`) cần kiểm cho `Trip`.
- Migration mới nhất: `V202612091100__dispatch_add_stop_actual_seq.sql`.

## Căn cứ

| Nội dung | Ở đâu |
| --- | --- |
| `/fleet-map`, `/stream`, quyền | `docs/04-api-su-kien.md:124-125` |
| Loại tin SSE, kênh Redis, tin chỉ là gợi ý | `docs/04-api-su-kien.md:197-208` |
| Sự kiện `TripTransferred`, `SyncConflictDetected`, `PhoneLocationsRecorded` | `docs/04-api-su-kien.md:176,182,188` |
| `POST /trips/{id}/assign`, `/transfer` | `docs/04-api-su-kien.md:108,110` |
| DDL `location_points`, `vehicle_last_positions`, phân vùng, thời hạn lưu | `docs/03-co-so-du-lieu.md:252-280,359`; Đ-09 |
| BR-16, BR-26, BR-28 | `docs/02-nghiep-vu.md:160,170,172` |
| Chuyến `TRANSFERRED` không phải trạng thái cuối, không huỷ được | `docs/02-nghiep-vu.md:75-97`; Đ-04 |
| `tracking.poll_interval_s`, `retention.location_months` | `docs/dinh-chinh-dac-ta.md:503,509` |
| Caddy `flush_interval -1` | `docs/08-ha-tang-van-hanh.md:76` |
| Hàng đợi SOS qua SSE (để sau, P13) | `docs/06-tich-hop-ben-ngoai.md:68` |

Trước khi viết từng migration/endpoint/sự kiện/khoá cài đặt vẫn Grep lại định nghĩa bằng skill `tms-spec`.

## Thứ tự và phụ thuộc

`T01` (SseHub) → `T02` (tracking) → `T03` (web bản đồ, cần T01+T02) · `T04` (đổi xe/chuyển chuyến) độc lập với T01–T03 nhưng phát tin `trip` qua T01 · `T05` (xung đột) sau T01 (phát `work-item`). Đề xuất làm T01, T02, T04, T05, T03.

## P12-T01 · `SseHub` và `GET /stream`

Nhánh `feat/TRK-01-sse-hub`.

1. Đỏ: `SseHubTest` (đơn vị, Redis giả): tin đăng ký sau commit mới được phát; rollback thì không phát; người dùng không đủ quyền không nhận tin của công ty khác (lọc `companyId`).
2. Đỏ: `SseHubRedisDownIT`: tắt Redis → `GET /stream` vẫn mở, API thường vẫn đúng, chỉ mất tin.
3. Mã: `shared/infrastructure/SseHub` (`register(Actor)` trả `SseEmitter`, `publishAfterCommit(SseMessage)` bằng `TransactionSynchronization`), `RedisSsePublisher`/subscriber kênh `tms:{env}:sse`, heartbeat 25 giây (`@Scheduled`, `@SystemOnly`), `SseMessage` loại `position|trip|work-item|heartbeat`.
4. `GET /stream` (`@UseCaseEndpoint`), thêm `EndpointPermissionIT` 5 vai trò; `x-permission` anyOf.
5. Phát tin `trip` (đổi trạng thái chuyến/điểm hiện tại) và `work-item` (tạo/đổi) từ listener nội bộ của `dispatch`; không đưa nội dung nhạy cảm vào tin, chỉ id (giao diện tải lại qua API).
6. Cập nhật `docs/04-api-su-kien.md` nếu bổ sung trường tin; `pnpm gen:api`.

## P12-T02 · `tracking`: vị trí và nhận vị trí điện thoại

Nhánh `feat/TRK-01-tracking-positions`.

1. Migration `V…__tracking_create_location_points.sql`: `location_points` (phân vùng tháng), `vehicle_last_positions`, hàm `ensure_location_partitions`, `drop_location_partition` (`SECURITY DEFINER`, Đ-09), bảng tra cứu đồng ý của `tracking`.
2. Đỏ: `BR28_trackingDropsPhonePointsAfterWithdraw`, `BR28_trackingStoresPhonePointsWhileConsented`; `LocationPartitionsIT` (tạo trước 2 tháng, chèn vào tháng tương lai không lỗi).
3. Mã: `TrackingConsentListener` của `tracking` (đặt tên riêng vì trùng tên bean với `ConsentLookupListener` của `execution`), listener `PhoneLocationsRecorded` ghi nguồn `PHONE` và upsert `vehicle_last_positions` (chỉ khi còn đồng ý), việc nền 02:00 (`@Scheduled` + ShedLock, `@SystemOnly`).
4. `GET /fleet-map` (`map.view`): một truy vấn SQL cho vị trí mới nhất mỗi xe; không cache Redis; phát tin `position`.
5. Thêm `AuditRecord`/`PERSONAL_DATA_VIEWED` nếu thêm endpoint lịch sử vị trí; nếu chưa có endpoint đó trong phạm vi P12 thì ghi rõ để sau.
6. Kiểm: `EndpointPermissionIT`; `x-permission`; `api/openapi.yaml`.

## P12-T03 · Bản đồ và cập nhật trực tiếp trên web

Nhánh `feat/TRK-01-fleet-map-web`.

1. Đỏ (Vitest): hook `useLiveStream` gọi `invalidateQueries` đúng khoá khi nhận `trip|work-item|position`; tự kết nối lại; không mở hai kết nối.
2. Mã: `apps/admin/src/features/map/FleetMapPage.tsx` (MapLibre + PMTiles trên S3, một nguồn GeoJSON cập nhật bằng `setData`, ghép `/dispatch-board` theo `vehicleId`, hiện nguồn và thời điểm vị trí, ghi công OSM); `EventSource` dùng chung cho dispatch-board, work-items, bản đồ; bỏ `refetchInterval` ở `DispatchBoardPage`, `WorkItemsPanel`.
3. Chữ trong `vi.ts`, nhãn trạng thái từ `packages/domain`, gọi qua `packages/api-client`. Không dùng `tile.openstreetmap.org`.
4. Playwright: 30 xe cập nhật mỗi 30 giây bằng dữ liệu giả, giao diện không giật (đo số lần render/khung hình).

## P12-T04 · DSP-04 đổi xe/tài xế và chuyển chuyến (BR-26)

Nhánh `feat/DSP-04-transfer-trip`.

1. Đỏ: `BR26_transfersUnfinishedTasksToNewDraftTrip`, `BR26_oldTripTransferredThenCompleted`, `BR26_transferredTripCannotBeCancelled`, và ca vi phạm `BR26_cannotTransferCompletedTrip`; `AssignRunningTripIT` (đổi xe/rơ-moóc/tài xế vẫn qua `EligibilityPolicy`, tăng phiên bản giấy vận tải, phát `TripChanged`).
2. Migration nếu cần: cột `transferred_from_trip_id` (kiểm bảng `dispatch.trips` đã có chưa trước khi thêm; không sửa migration cũ).
3. Mã: mở rộng `AssignTripUseCase` cho `DISPATCHED/ACCEPTED/IN_PROGRESS`; `TransferTripUseCase` (`POST /trips/{id}/transfer`, `trip.dispatch`): việc chưa làm sang chuyến mới `DRAFT`, việc/điểm cũ `TRANSFERRED`, chuyến cũ `TRANSFERRED`, rồi `COMPLETED` khi tài xế kết thúc phần đã làm (Đ-04); phát `TripTransferred`, `StopTaskChanged`; `AuditRecord`.
4. `execution` nhận `TripTransferred` (idempotent) để xử lý ca/điểm của chuyến cũ.
5. Màn hình điều phối: nút "Đổi xe/Chuyển chuyến" trong `apps/admin`; Playwright luồng 7.
6. Tab 4 nếu đổi body `transfer`; `api/openapi.yaml`.

## P12-T05 · Xung đột đồng bộ (BR-16)

Nhánh `feat/DRV-09-sync-conflict`.

1. Đỏ: `BR16_eventForCancelledStopCreatesSyncConflict`, `BR16_driverEventNeverUpdatedOrDeleted`, `BR16_eventForTransferredStopKeepsDriverResult`; jqwik thêm thao tác điều phối xen giữa chuỗi sự kiện tài xế (kết quả cuối không mất sự kiện nào).
2. Mã: `execution` đã phát `SyncConflictDetected`; kiểm lại các ca điểm huỷ/chuyển/đổi trả `CONFLICT` nhưng vẫn ghi `driver_events`; thêm listener `@ApplicationModuleListener` trong `dispatch` tạo WorkItem `SYNC_CONFLICT` (idempotent qua `ProcessedEvents`) và phát tin `work-item`.
3. PWA: hiện "Điều phối sẽ kiểm tra" khi nhận `CONFLICT` (chuỗi trong `vi.ts`), không xoá hàng chờ cục bộ.
4. Playwright luồng 5.

## Việc làm trong cùng PR cuối của phase

- Cập nhật `docs/plan/README.md` (trạng thái P12), tab 3/4/5 nếu đổi, và `CLAUDE.md` mục "Current state".
- Tiêu chí ra phase: BR-16, BR-26 có ca đúng và vi phạm; SSE qua Caddy trên `staging` và tắt Redis không làm sai dữ liệu; Playwright luồng 5 và 7 xanh.

## Lệch so với đặc tả

Chưa có. Điểm cần chủ dự án quyết trước T03: file PMTiles Việt Nam trên bucket tĩnh `staging` (chủ dự án tải lên nếu agent không có quyền ghi S3).

## Câu hỏi mở

- Có làm endpoint xem lịch sử vị trí của chuyến (kéo theo `PERSONAL_DATA_VIEWED`) trong P12 hay để P14?
- `TRANSFERRED` đã có ở bảng `dispatch.trips` và CHECK chưa: kiểm trước khi viết migration T04.
