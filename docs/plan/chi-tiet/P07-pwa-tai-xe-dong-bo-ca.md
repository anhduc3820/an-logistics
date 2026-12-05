# Kế hoạch chi tiết P07 · Vỏ PWA tài xế, bộ đồng bộ, ca làm việc, lõi `execution`

> Nguồn chuẩn: `docs/plan/P07-pwa-tai-xe-dong-bo-ca.md`, `docs/05-ung-dung-tai-xe.md`, `docs/03-co-so-du-lieu.md`, `docs/04-api-su-kien.md`, `docs/dinh-chinh-dac-ta.md` (Đ-02, Đ-03, Đ-05, Đ-09, Đ-10, Đ-24, Đ-27, Đ-29, Đ-31), `docs/bao-cao-cong-nghe.md` § 2.4 & § 4.5.
> Nhánh thực hiện: `feat/P07-driver-pwa-execution` (từ `master` `de58270`).

## Kiểm tra điều kiện tiên quyết

- `master` sạch tại `de58270` (đã merge PR #52 P04, PR #53 P05, PR #54 P06).
- `shared.events.identity` đã có sẵn `ConsentGranted` và `ConsentWithdrawn` (P04-T06).
- `execution/package-info.java` đã khai báo `allowedDependencies = {"shared", "shared :: security", "shared :: events", "dispatch", "settings"}`.
- `infra/terraform/modules/tms-env/alarms.tf` và `infra/bin/smoke.sh` đã tồn tại, sẵn sàng bổ sung cảnh báo `REJECTED > 1%` và bước kiểm khói sự kiện tài xế.
- Ghi nhận: máy cục bộ không có Docker nên các kiểm thử `*IT` (`DriverEventsImmutabilityIT`, `EndpointPermissionIT`, `OpenApiExportIT`) sẽ được xác minh trên GitHub Actions CI khi tạo PR; toàn bộ unit test (`BR-15`, `BR-17`, `BR-27`, `BR-28`, jqwik, Vitest + `fake-indexeddb`, `pnpm verify`) chạy xanh cục bộ.

## Danh sách task

### P07-T01 · Bảng `execution` và bảng tra cứu đồng ý
- Migration `V202612060900__execution_create_core_tables.sql`:
  - `execution.driver_events` (chỉ cấp `SELECT, INSERT` cho `tms_app`; trigger chặn `UPDATE`/`DELETE` như `audit_log` để đảm bảo bất biến ngay cả ở cấp DB).
  - `execution.event_locations` phân vùng theo tháng (`partition by range (device_time)`), tạo sẵn phân vùng tháng hiện tại + 2 tháng kế tiếp; hai hàm `SECURITY DEFINER`: `execution.ensure_event_location_partitions(months_ahead int)` và `execution.drop_event_location_partition(older_than_month date)` (Đ-09, Đ-29).
  - `execution.shifts` và `execution.shift_trips` (Đ-05, Đ-29).
  - `execution.consent_lookup` (bảng tra cứu đồng ý của `execution`, Đ-24).
- Việc nền ShedLock hằng ngày 02:00 (`EventLocationPartitionJob`) gọi `execution.ensure_event_location_partitions(2)`.
- `@ApplicationModuleListener` idempotent (ghi dấu `shared.processed_events`, Đ-31) lắng nghe `ConsentGranted` / `ConsentWithdrawn` cập nhật `execution.consent_lookup`.
- Kiểm thử tích hợp `ExecutionSchemaIT` (chạy trên CI): `UPDATE`/`DELETE` `driver_events` bị DB từ chối; phân vùng tháng kế tiếp đã tồn tại.

### P07-T02 · `POST /api/v1/driver/events:batch` và `DriverEventProcessor`
- Sự kiện mới trong `shared.events.execution` (ADR-24): `PhoneLocationsRecorded` (`schemaVersion = 1`) và `DataAnomalyDetected`.
- Tách hai enum OpenAPI rõ ràng (Đ-02): `DriverEventBatchResult` (5 giá trị: `APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE`, `CONFLICT`, `REJECTED`) và `DriverEventStoredResult` (3 giá trị: `APPLIED`, `APPLIED_WITH_FLAGS`, `CONFLICT`).
- `execution.domain`:
  - `AppVersionComparator` (so sánh `X-App-Version` với `driver.min_app_version`, Đ-03).
  - `ClockSkewPolicy` (BR-17: lệch quá `sync.clock_skew_min` → gắn cờ `clock_skew`).
  - `LocationPrivacyPolicy` (BR-28: chỉ giữ toạ độ khi đang trong ca và có đồng ý hợp lệ).
  - `DriverEventBatchEngine` (pure Java cho phép kiểm thử unit + jqwik độc lập DB: xử lý theo `deviceTime`, idempotent theo `eventId`, không lưu `REJECTED` để gửi lại được sau khi sửa).
- `execution.application`:
  - `DriverEventHandler` interface + registry theo `type`; cài sẵn handler cho `SHIFT_ENDED` và `LOCATION_SAMPLES` (phát `PhoneLocationsRecorded`, không lưu `driver_events`); loại chưa có handler → `REJECTED` kèm mã `UNSUPPORTED_EVENT_TYPE`.
  - `ProcessDriverEventsBatchUseCase` (`@RequiresPermission(Permission.DRIVER_SELF)`): giới hạn ≤ 50 sự kiện, sắp theo `deviceTime`, mỗi sự kiện chạy trong giao dịch riêng (`TransactionTemplate`), `INSERT … ON CONFLICT (id) DO NOTHING` (BR-15), tăng bộ đếm Micrometer `tms.driver_events.received{result=…}` (Đ-02), hỗ trợ 426 `APP_VERSION_UNSUPPORTED` vẫn xử lý cả lô và trả `results[]` + `serverTime` (Đ-03).
- Hạ tầng: thêm cảnh báo `REJECTED > 1%` trong 1 giờ vào `infra/terraform/modules/tms-env/alarms.tf` và bước kiểm khói vào `infra/bin/smoke.sh`.
- Kiểm thử bắt buộc (unit + jqwik):
  - `BR15_resendSameEventIdReturnsDuplicate`, `BR15_rejectedEventCanBeResentAfterFix`
  - `BR17_flagsClockSkew`, `BR17_noFlagWithinThreshold`
  - `BR28_dropsCoordinatesWithoutConsent`, `BR28_dropsCoordinatesOutsideShift`, `BR28_keepsCoordinatesInShiftWithConsent`
  - jqwik: lô ngẫu nhiên gửi lặp, đảo thứ tự → cùng tập sự kiện đã lưu, không mất, không trùng.

### P07-T03 · Ca làm việc (`Shift`), `/driver/bootstrap`, `/driver/client-logs`
- `execution.domain.ShiftPolicy` (BR-27): kiểm điều kiện đóng ca (không còn chuyến `IN_PROGRESS`), kiểm tự đóng sau `shift.auto_close_idle_h` giờ không thao tác.
- `AutoCloseIdleShiftsJob` (ShedLock, chạy mỗi 15 phút) đóng các ca rỗi vượt ngưỡng.
- `GetDriverBootstrapUseCase` (`GET /api/v1/driver/bootstrap`, `@RequiresPermission(Permission.DRIVER_SELF)`): trả ca đang mở, tham số ứng dụng (`sync.pending_warn_min`, `driver.min_app_version`, `sos.hotline`, ...), danh mục lý do, trạng thái đồng ý; trả 426 nếu `X-App-Version` dưới `driver.min_app_version` (Đ-03).
- `SubmitDriverClientLogsUseCase` (`POST /api/v1/driver/client-logs`, `@RequiresPermission(Permission.DRIVER_SELF)`): ≤ 50 dòng/lần, giới hạn 10 lần/phút/thiết bị (Bucket4j PostgreSQL), chỉ ghi log JSON đã che dữ liệu cá nhân, không lưu DB (Đ-10).
- Kiểm thử: `BR27_autoClosesAfterIdle`, `BR27_doesNotCloseWithTripInProgress`; cập nhật thân yêu cầu vào `EndpointPermissionIT` cho 3 endpoint mới.

### P07-T04 · Vỏ `apps/driver` (PWA)
- Cài `vite-plugin-pwa`, `workbox-precaching`, `workbox-routing`, `dexie`, `dexie-react-hooks`, `uuid`, `fake-indexeddb` (devDep).
- Cấu hình `apps/driver/vite.config.ts`: `base: '/driver/'`, `VitePWA({ strategies: 'injectManifest', srcDir: 'src', filename: 'sw.ts', registerType: 'prompt', injectRegister: null, manifest: ... })` (đăng ký SW qua module JS ngoài trang để hợp lệ CSP `script-src 'self'`).
- `apps/driver/src/sw.ts`: Workbox `precacheAndRoute(self.__WB_MANIFEST)`, không cache `/api/*`, sẵn khung lắng nghe `push` & `notificationclick`.
- Giao diện tối giản không dùng `antd` (báo cáo công nghệ § 2.4: chữ ≥ 17 px, vùng bấm ≥ 48 × 48 px, 1 nút chính lớn cuối màn hình, thanh trạng thái mạng + số thao tác chờ, toàn bộ chữ trong `vi.ts`):
  - Màn hình hướng dẫn cài PWA (Android / iPhone; nhận biết `standalone`; chặn đăng nhập trên iPhone chưa cài).
  - Đăng nhập (`POST /api/v1/auth/login` với `client: 'DRIVER_PWA'` và `deviceId` UUIDv7 lưu IndexedDB), gọi `navigator.storage.persist()` (từ chối thì gửi client-log).
  - Màn hình đồng ý chính sách vị trí hiện **trước** khi xin quyền GPS; nút rút đồng ý (`POST /api/v1/driver/consents`).
  - Thông báo cập nhật bản mới (`registerType: 'prompt'`) chỉ áp dụng khi hàng chờ rỗng và không đứng giữa điểm dừng.

### P07-T05 · Dexie và bộ đồng bộ (`apps/driver`)
- `apps/driver/src/db/driverDb.ts`: Dexie schema v1 với 6 bảng `trips`, `stops`, `tasks`, `outbox`, `blobs`, `meta` kèm cấu trúc nâng cấp giữ nguyên `outbox` và `blobs`.
- Hàm `recordDriverAction`: ghi sự kiện vào `outbox` và cập nhật bản sao cục bộ trong **cùng một giao dịch Dexie**.
- `apps/driver/src/sync/syncEngine.ts`:
  - Khoá Web Locks API (`navigator.locks.request('tms-driver-sync', { ifAvailable: true }, ...)`).
  - Tải ảnh trước (khung cho P11), gửi lô sự kiện ≤ 50 theo `deviceTime` qua `@tms/api-client` kèm header `X-App-Version`.
  - Xử lý đủ 5 `result` theo tab 5 (`APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE`, `CONFLICT` → xoá khỏi `outbox`; `REJECTED` → giữ lại, đánh dấu lỗi, gửi `POST /driver/client-logs`); xử lý 426 vẫn xoá `results[]` đã nhận rồi bật màn hình buộc cập nhật.
  - Kéo `/driver/trips?since=` (tạm bỏ qua 404 vì endpoint triển khai ở P09).
  - Tự chạy sau thao tác, khi `online`, `visibilitychange`, và mỗi 20 giây khi còn việc; nhắc khi chờ quá `sync.pending_warn_min`; chặn đăng xuất khi `outbox.count() > 0`.
- Kiểm thử Vitest + `fake-indexeddb`: thứ tự gửi theo `deviceTime`, gửi lại sau lỗi mạng, không mất sự kiện khi đóng app giữa chừng, `REJECTED` không bị xoá, chặn đăng xuất khi còn hàng chờ.

### P07-T06 · Vị trí điện thoại (`apps/driver`)
- `apps/driver/src/location/locationService.ts`:
  - `captureActionLocation()`: `getCurrentPosition({ enableHighAccuracy: true, timeout: 10_000, maximumAge: 30_000 })`, quá hạn vẫn trả `undefined` để không bao giờ chặn thao tác.
  - `useShiftLocationWatcher`: chỉ gọi `watchPosition` khi đang trong ca **và** có đồng ý (BR-28); tiết lưu tối đa 1 điểm / 60 giây, gom gửi sự kiện `LOCATION_SAMPLES`. Ngoài ca hoặc chưa đồng ý tuyệt đối không gọi Geolocation API.
- Kiểm thử Vitest cho timeout không chặn và điều kiện không gọi Geolocation khi ngoài ca / chưa đồng ý.
- Chạy `./mvnw verify -DskipITs`, `pnpm verify`, `bash infra/tests/terraform-check.sh` xanh toàn bộ và cập nhật `docs/plan/README.md`, `docs/plan/P07-pwa-tai-xe-dong-bo-ca.md`.
