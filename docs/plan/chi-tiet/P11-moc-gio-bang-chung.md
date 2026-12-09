# Plan chi tiết P11 · Mốc giờ tại điểm, bằng chứng, dẫn đường

> Lập 2026-12-09 từ `master` `7be159b` (sau PR #66). Bản thảo trình chủ dự án duyệt trước khi tạo nhánh và viết mã (`/tms-phase P11-Tyy`), mỗi task một nhánh, một PR (< ~400 dòng không tính mã sinh), TDD (`superpowers:test-driven-development`).

**Goal:** tài xế mở dẫn đường (DRV-03), bắt đầu chuyến với km đầu và ảnh đồng hồ (BR-14, BR-27), ghi các mốc tại điểm dừng kèm kiểm vùng địa lý và thứ tự mốc (DRV-04; BR-10, BR-11), bỏ qua hoặc đổi thứ tự điểm, chụp ảnh trong ứng dụng / ký nhận / tải lên S3 và hoàn thành việc tại điểm theo đúng yêu cầu bằng chứng đã chép lúc gửi chuyến (DRV-05; BR-12).

**Architecture:** `execution` nhận sự kiện qua `POST /api/v1/driver/events:batch` (mỗi sự kiện một giao dịch `REQUIRES_NEW`), kiểm ảnh trên S3 và ghi `execution.proofs`, mở ca / nối `execution.shift_trips`, rồi gọi `DispatchApi` để áp thay đổi lên `dispatch.trips`, `stops`, `stop_tasks` và phát `TripStarted`, `StopTaskChanged`, `StopTaskCompleted`. Khoảng cách Haversine (BR-10), máy trạng thái mốc giờ tại điểm (BR-11) và kiểm tra yêu cầu bằng chứng (BR-12) là hàm thuần trong `domain/`.

**Tech Stack:** Java 25, Spring Boot 4.1, Modulith, `JdbcClient`, AWS SDK S3 (`S3Client`, `S3Presigner`) / RustFS, jqwik; React 19, Dexie 4, `getUserMedia` + Canvas + Web Crypto SHA-256, `signature_pad`, Vitest + `fake-indexeddb`, Playwright.

## Global Constraints

- Phụ thuộc phân hệ: `execution → dispatch, settings`; `dispatch → order, fleet, masterdata, settings` (`docs/01-kien-truc.md:60-61`). `execution` **không** gọi `masterdata` hay `fleet` (yêu cầu bằng chứng đọc từ `stop_tasks` qua `DispatchApi`, Đ-24).
- Sự kiện giữa phân hệ nằm ở `shared.events.<phân hệ phát>` và chỉ phân hệ chủ được khởi tạo (`ArchitectureRulesTest.eventsCreatedOnlyByOwningModule`, ADR-24): `TripStarted` và `StopTaskCompleted` thuộc `shared.events.dispatch`, do `dispatch` tạo và phát.
- Không UPDATE/DELETE trên `execution.driver_events` và `execution.proofs` (`docs/03-co-so-du-lieu.md:386`); `DUPLICATE` và `REJECTED` không lưu vào `driver_events` (Đ-02).
- Không ghi số điện thoại, toạ độ, URL ký sẵn vào log; toạ độ chỉ lưu ở `execution.event_locations` khi đang trong ca và có đồng ý (BR-28, Đ-29).
- Thời gian lấy từ `Clock`, ngày/tháng khoá S3 theo UTC hoặc quy ước cố định giữa máy và máy chủ; không gọi `Instant.now()` không đối số.
- Thư viện mới ở `apps/driver` (`signature_pad`, đã nêu trong `docs/05-ung-dung-tai-xe.md:13,133`): tuân thủ `minimumReleaseAge: 10080` trong `frontend/pnpm-workspace.yaml` và ghi lý do trong PR.
- Kiểm mỗi task: `cd backend && ./mvnw verify -DskipITs`; có giao diện thêm `cd frontend && pnpm verify`; `*IT`, `OpenApiExportIT` và `oasdiff` chạy trên CI khi mở PR vào `master`.

## Căn cứ

| Nội dung | Ở đâu |
| --- | --- |
| Phụ thuộc `execution → dispatch, settings` | `docs/01-kien-truc.md:60-61`, `docs/dinh-chinh-dac-ta.md:1057-1058` |
| Quan hệ `Shift – Trip` (`shift_trips`), `DriverEvent – Proof` | `docs/02-nghiep-vu.md:56-57` |
| Vòng đời chuyến, điểm dừng (gồm quay lại điểm `SKIPPED`) và việc tại điểm | `docs/02-nghiep-vu.md:65-117`, `docs/dinh-chinh-dac-ta.md:1234` |
| BR-10 (`geofence_mismatch`, `geofence.default_radius_m = 200`) | `docs/02-nghiep-vu.md:154`, `docs/dinh-chinh-dac-ta.md:491` |
| BR-11 (thứ tự mốc tại điểm, bỏ qua/đổi thứ tự, cờ `out_of_order`) | `docs/02-nghiep-vu.md:155`, `docs/dinh-chinh-dac-ta.md:477` |
| BR-12 (bằng chứng theo yêu cầu chép vào việc, `PROOF_REQUIRED`) | `docs/02-nghiep-vu.md:156`, `docs/dinh-chinh-dac-ta.md:1036,1718` |
| BR-14 (km đầu + ảnh đồng hồ khi bắt đầu chuyến) | `docs/02-nghiep-vu.md:158` |
| BR-15, BR-16, BR-17, BR-27, BR-28 | `docs/02-nghiep-vu.md:159-161,171-172` |
| DDL `trips`, `stops`, `stop_tasks` | `docs/03-co-so-du-lieu.md:120-178` |
| DDL `driver_events`, `proofs`, `event_locations`, `shifts`, `shift_trips` | `docs/03-co-so-du-lieu.md:197-245`, `docs/dinh-chinh-dac-ta.md:96-103,201-207` |
| Định dạng khoá S3 `proofs/{company}/{yyyy}/{mm}/{proof_id}.jpg` & quyền DB `proofs` | `docs/03-co-so-du-lieu.md:360,386` |
| Endpoint `POST /driver/uploads` (`driver.self`), mã lỗi `PROOF_REQUIRED` | `docs/04-api-su-kien.md:30,147,151` |
| Sự kiện `TripStarted`, `StopTaskChanged`, `StopTaskCompleted` (Đ-07, Đ-24) | `docs/04-api-su-kien.md:176-178`, `docs/dinh-chinh-dac-ta.md:380,1076` |
| Bảng loại sự kiện tài xế, luồng tải ảnh trước sự kiện, camera & `signature_pad` | `docs/05-ung-dung-tai-xe.md:44-45,62-70,111-134` |
| DRV-03, DRV-04, DRV-05 trong báo cáo công nghệ | `docs/bao-cao-cong-nghe.md:381-383` |
| Kiểm thử jqwik, Vitest, Playwright luồng 3 | `docs/09-quy-chuan-phat-trien.md:63,69,77` |

## Quyết định mới → Đ-39 (chủ dự án duyệt 2026-12-09)

1. **`STOPS_REORDERED` lưu thứ tự thực tế ở đâu và có bắt buộc lý do không?**
   - *Hiện trạng đặc tả:* `docs/05-ung-dung-tai-xe.md:69` ghi payload `stopIds[]`, kết quả *"Ghi thứ tự thực tế (thứ tự kế hoạch giữ nguyên)"*, nhưng DDL `dispatch.stops` (`docs/03-co-so-du-lieu.md:143-157`) mới chỉ có một cột `seq smallint not null`. Đồng thời `docs/02-nghiep-vu.md:155` (BR-11) ghi *"đổi thứ tự điểm hoặc bỏ qua điểm kèm lý do"*, trong khi bảng tab 5:69 chỉ ghi `stopIds[]`.
   - *Đề xuất:* thêm cột `actual_seq smallint` vào `dispatch.stops` (mặc định `null`, khi tài xế đổi thứ tự thì gán `1..n` theo `stopIds[]`; `GET /driver/trips` sắp theo `coalesce(actual_seq, seq)` và trả kèm cả hai; `seq` kế hoạch giữ nguyên). Payload `STOPS_REORDERED` nhận `stopIds[]` và `reasonCode` nhóm `SKIP` (bắt buộc trên app theo BR-11, lưu trong `driver_events.payload`).
2. **Xử lý sự kiện sai thứ tự mốc (BR-11) tại máy chủ:**
   - *Hiện trạng đặc tả:* tab 5:64-70 ghi cột Tiền điều kiện (`STOP_WORK_STARTED` cần `ARRIVED`, `TASK_COMPLETED` cần `IN_SERVICE`…), còn BR-11 (`docs/02-nghiep-vu.md:155`) quy định *"Chặn trên ứng dụng; máy chủ nhận sự kiện sai thứ tự thì ghi và gắn cờ"* (`out_of_order` trong `driver_events.flags` → `APPLIED_WITH_FLAGS`).
   - *Đề xuất:* khi chuyến đang của tài xế đó ở `ACCEPTED`/`IN_PROGRESS` và điểm chưa bị `CANCELLED`/`TRANSFERRED`:
     - Nếu mốc đến đúng thứ tự (`PENDING/EN_ROUTE/SKIPPED → ARRIVED → IN_SERVICE → DONE → DEPARTED`): áp bình thường (`APPLIED`). Riêng `SKIPPED → ARRIVED` là quay lại điểm hợp lệ theo Đ-29, không gắn cờ `out_of_order`.
     - Nếu nhảy cóc hoặc đảo thứ tự (ví dụ `STOP_WORK_STARTED` hoặc `TASK_COMPLETED` đến trước `STOP_ARRIVED`, hoặc `STOP_ARRIVED` đến sau khi điểm đã `IN_SERVICE`/`DONE`): vẫn ghi mốc giờ tương ứng, chỉ tiến trạng thái điểm về phía trước (không lùi trạng thái đã qua, không ghi đè mốc đã có), và gắn cờ `out_of_order` (`APPLIED_WITH_FLAGS`).
     - Nếu chuyến không còn ở tài xế / đã `DRAFT`/`CANCELLED` hoặc điểm đã `CANCELLED`/`TRANSFERRED`: trả `CONFLICT` như Đ-37 (BR-16).
3. **Hợp đồng `POST /api/v1/driver/uploads` và định dạng khoá chữ ký:**
   - *Hiện trạng đặc tả:* tab 3:360 ghi mẫu khoá `.jpg`, còn tab 5:129-133 quy định ảnh chụp là JPEG (`image/jpeg`), chữ ký là PNG nền trong suốt (`image/png`), khoá S3 định sẵn trên máy (gồm UUIDv7) để sự kiện ngoại tuyến tham chiếu trước khi tải lên, kích thước ≤ 2 MB, kiểm SHA-256. `/api/v1/me` đã trả `companyId` cho app tài xế.
   - *Đề xuất:* `POST /driver/uploads` nhận `{key, contentType, contentLength, sha256}` (SHA-256 dạng hex hoặc base64 chuẩn hoá), kiểm `key` khớp `^proofs/<caller.companyId>/\d{4}/(0[1-9]|1[0-2])/<uuid>\.(jpg|png)$`, đuôi khớp `contentType` (`image/jpeg` ↔ `.jpg`, `image/png` ↔ `.png`), `1 <= contentLength <= 2_097_152`, ký sẵn `PutObjectRequest` (15 phút, kèm `checksumSHA256`). Khi nhận sự kiện có ảnh/chữ ký, máy chủ `HeadObject` + đọc tối đa 2 MB để kiểm tồn tại, kích thước ≤ 2 MB, magic bytes (`FileMagicValidator`) và tính SHA-256 lưu vào `execution.proofs.sha256`; ảnh chưa lên hoặc sai kiểu/quá cỡ → sự kiện `REJECTED` (không lưu `driver_events`, gửi lại được, Đ-02).
4. **Biểu diễn `captureFallback` cho từng ảnh và mã `PROOF_REQUIRED` trong `events:batch`:**
   - *Đề xuất:* giữ nguyên `photoKeys: string[]`, `documentPhotoKeys: string[]`, `odometerPhotoKey: string` như ví dụ JSON ở `docs/05-ung-dung-tai-xe.md:91-97`; thêm trường tuỳ chọn `captureFallbackKeys?: string[]` liệt kê các khoá chụp qua `<input capture>` (Đ-03). Trong `events:batch`, thiếu bằng chứng BR-12 trả `result = REJECTED` (log `reason=PROOF_REQUIRED`), và có thể thêm trường tuỳ chọn `@Nullable String reasonCode` vào từng phần tử `results[]` của `events:batch` để client/kiểm thử đọc trực tiếp mã `PROOF_REQUIRED` mà không phá vỡ hợp đồng `v1`.
5. **Trạng thái `EN_ROUTE` của điểm dừng khi chuyến bắt đầu / rời điểm trước:**
   - *Hiện trạng đặc tả:* bảng trạng thái điểm (`docs/02-nghiep-vu.md:104`) ghi `EN_ROUTE` vào khi *"Điểm trước đã rời đi hoặc chuyến bắt đầu"*.
   - *Đề xuất:* khi `TRIP_STARTED` hoặc `STOP_DEPARTED` (hoặc `STOP_SKIPPED`), điểm `PENDING` đầu tiên kế tiếp theo thứ tự thực tế `coalesce(actual_seq, seq)` tự chuyển sang `EN_ROUTE` (nếu chưa có điểm nào đang `EN_ROUTE`/`ARRIVED`/`IN_SERVICE`).

## Lệch so với đặc tả

- DDL `dispatch.stops` ở `docs/03-co-so-du-lieu.md:143-157` thiếu cột lưu thứ tự thực tế cho `STOPS_REORDERED` (`docs/05-ung-dung-tai-xe.md:69`), và payload `STOPS_REORDERED` ở tab 5 chưa ghi trường `reasonCode` dù BR-11 (`docs/02-nghiep-vu.md:155`) nêu đổi thứ tự kèm lý do. Sau khi chủ dự án chốt điểm 1 ở trên sẽ cập nhật tab 3, tab 5 và ghi Đ-39 trong PR đầu tiên dùng tới.

## Thứ tự làm

**T02 → T01 → T03 → T04 → T05.**
Làm T02 (`execution.proofs`, `/driver/uploads`, kiểm ảnh trên S3) trước T01 vì `TRIP_STARTED` ở T01 bắt buộc có `odometerPhotoKey` (BR-14) và cần xác thực ảnh đồng hồ + ghi `Proof(ODOMETER_PHOTO)` ngay, không phải viết bản giả tạm thời.

---

### P11-T02 · Bảng `execution.proofs`, `POST /driver/uploads` và xác thực tệp trên S3

**Nhánh:** `feat/DRV-05-driver-uploads`

**Files:**
- `backend/src/main/resources/db/migration/V202612091000__execution_create_proofs.sql`
- `backend/src/main/java/vn/anlogistics/tms/shared/FileStorage.java` + `S3FileStorage.java` + `LocalFileStorage.java` (thêm `presignUpload` có `sha256Base64` tuỳ chọn và `headObject` trả `exists, contentLength, contentType`)
- `backend/src/main/java/vn/anlogistics/tms/execution/domain/{ProofKind,DriverUploadKeyPolicy}.java`
- `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/{ProofStore,S3ProofVerifier}.java`
- `backend/src/main/java/vn/anlogistics/tms/execution/application/CreateDriverUploadUseCase.java`
- `backend/src/main/java/vn/anlogistics/tms/execution/web/DriverUploadsController.java`
- Test: `execution/domain/DriverUploadKeyPolicyTest.java`, `execution/DriverUploadsIT.java`, cập nhật `EndpointPermissionIT.java`.

**Các bước TDD:**
- [ ] Viết unit test đỏ `DriverUploadKeyPolicyTest`: chấp nhận khoá `proofs/{companyId}/{yyyy}/{mm}/{uuid}.jpg` với `image/jpeg` và `.png` với `image/png` (≤ 2 MB, SHA-256 hợp lệ); từ chối khoá khác `companyId`, path traversal, quá 2 MB, sai `contentType`, sai định dạng SHA-256.
- [ ] Viết mã `ProofKind`, `DriverUploadKeyPolicy`, migration `V202612091000__execution_create_proofs.sql` (đúng DDL `docs/03-co-so-du-lieu.md:219-228`, chỉ mục `event_id`, `stop_task_id`, trigger chặn UPDATE/DELETE + `revoke update on execution.proofs from tms_app`).
- [ ] Mở rộng `FileStorage` + `S3FileStorage` / `LocalFileStorage`; viết `CreateDriverUploadUseCase` (`@RequiresPermission(Permission.DRIVER_SELF)`, kiểm `X-App-Version` 426 theo Đ-03) và `DriverUploadsController` (`POST /api/v1/driver/uploads`).
- [ ] Viết `S3ProofVerifier` + `ProofStore`: kiểm tra khoá thuộc `companyId`, `headObject` tồn tại và ≤ 2 MB, đọc nội dung kiểm magic bytes (`FileMagicValidator.detect`) khớp JPEG/PNG và SHA-256.
- [ ] Viết IT trên RustFS (`DriverUploadsIT`) và mẫu thân trong `EndpointPermissionIT`: PUT thành công bằng URL ký sẵn; tệp chưa tải, quá cỡ, sai magic bytes, sai checksum đều bị từ chối.
- [ ] Chạy `./mvnw verify -DskipITs`, kiểm Spotless/ArchUnit/Modulith.

---

### P11-T01 · Bắt đầu chuyến và mốc giờ tại điểm (`TRIP_STARTED`, `STOP_*`, `STOPS_REORDERED`)

**Nhánh:** `feat/DRV-04-stop-timestamps`

**Files:**
- `backend/src/main/resources/db/migration/V202612091100__dispatch_add_stop_actual_seq.sql` (sau khi chốt Đ-39 mục 1)
- `backend/src/main/java/vn/anlogistics/tms/shared/events/dispatch/TripStarted.java`
- `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/{GeoDistance,StopMilestonePolicy}.java`
- `backend/src/main/java/vn/anlogistics/tms/dispatch/DispatchApi.java` + `DispatchFacade.java` + `DriverStopActions.java` + `TripStore.java`
- `backend/src/main/java/vn/anlogistics/tms/execution/domain/DriverEventBatchEngine.java` (bổ sung hook sau khi chèn `driver_events` để ghi `proofs` / `shift_trips` đúng khoá ngoại)
- `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ShiftStore.java` (`linkTripToShift` vào `execution.shift_trips`)
- `backend/src/main/java/vn/anlogistics/tms/execution/application/StopMilestoneEventHandler.java`
- Test: `dispatch/domain/{GeoDistanceTest,StopMilestonePolicyTest}.java`, `execution/StopMilestonesIT.java`.

**Các bước TDD:**
- [ ] Unit test đỏ cho BR-10 (`GeoDistanceTest`): `BR10_flagsOutsideGeofence`, `BR10_noFlagInsideLocationRadius`, `BR10_usesDefaultRadiusWhenLocationHasNone`, `BR10_recordsWithoutCoordinates` (công thức Haversine thuần Java trong `domain/`).
- [ ] Unit test đỏ cho BR-11 & BR-14 (`StopMilestonePolicyTest`): `BR11_appliesInOrderWithoutFlags`, `BR11_flagsOutOfOrder`, `BR11_skipThenReturnGoesToArrived` (Đ-29), `BR11_skipRequiresReasonGroupSkip`, `BR14_startRequiresOdometerAndPhoto`.
- [ ] Viết domain + mở rộng `DispatchApi`: `startTrip`, `arriveStop`, `startStopWork`, `departStop`, `skipStop`, `reorderStops`. Khi `startTrip`: chuyến `ACCEPTED → IN_PROGRESS`, lưu `started_at`, `odometer_start_km`, chuyển điểm `PENDING` đầu tiên sang `EN_ROUTE`, phát `TripStarted` và `StopTaskChanged` (để `order` cập nhật `order_points.status → IN_PROGRESS`, tính lại đơn sang `PICKING_UP`).
- [ ] Trong `StopMilestoneEventHandler`: xử lý `TRIP_STARTED` (xác thực `odometerPhotoKey` qua `S3ProofVerifier`, mở ca nếu chưa có theo BR-27 và chèn `execution.shift_trips`, lưu `Proof(ODOMETER_PHOTO)`), `STOP_ARRIVED` (đọc `geofence.default_radius_m` từ `SettingsApi`, tính cờ `geofence_mismatch`), `STOP_WORK_STARTED` (`handledBy` thuộc `DRIVER|WAREHOUSE|HIRED`), `STOP_DEPARTED`, `STOP_SKIPPED` (kiểm `reasonCode` nhóm `SKIP`), `STOPS_REORDERED`.
- [ ] Viết `StopMilestonesIT` kiểm đủ luồng tích hợp (mở ca tự động BR-27, trạng thái đơn đổi qua `StopTaskChanged`, cờ `geofence_mismatch` và `out_of_order` trả `APPLIED_WITH_FLAGS`).
- [ ] Chạy `./mvnw verify -DskipITs`.

---

### P11-T03 · Hoàn thành việc tại điểm và bằng chứng (`TASK_COMPLETED`, BR-12)

**Nhánh:** `feat/DRV-05-task-completed`

**Files:**
- `backend/src/main/java/vn/anlogistics/tms/shared/events/dispatch/StopTaskCompleted.java` (`CarriedStateEvent`, đủ trường Đ-07 + Đ-24)
- `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/TaskProofPolicy.java`
- `backend/src/main/java/vn/anlogistics/tms/dispatch/DispatchApi.java` + `DriverStopActions.java` + `TripStore.java`
- `backend/src/main/java/vn/anlogistics/tms/execution/application/TaskCompletedEventHandler.java`
- Test: `dispatch/domain/TaskProofPolicyTest.java`, `execution/TaskCompletedIT.java`.

**Các bước TDD:**
- [ ] Unit test đỏ `TaskProofPolicyTest`: `BR12_blocksMissingPhotos`, `BR12_blocksMissingSignature`, `BR12_blocksMissingDocumentPhoto`, `BR12_blocksMissingRecipientName`, `BR12_allowsWhenAllCopiedRequirementsMet`.
- [ ] Unit test / IT đỏ `BR12_usesRequirementCopiedAtDispatch`: gửi chuyến xong, đổi yêu cầu bằng chứng của khách ở `masterdata`, tài xế gửi `TASK_COMPLETED` theo yêu cầu cũ vẫn `APPLIED` (và ngược lại).
- [ ] Viết `TaskCompletedEventHandler`: đọc yêu cầu bằng chứng của `stop_task` qua `DispatchApi`, kiểm BR-12 (thiếu → `REJECTED` với `PROOF_REQUIRED`, không lưu `driver_events`), xác thực mọi `photoKeys`, `signatureKey`, `documentPhotoKeys` trên S3, lưu `execution.proofs` kèm `capture_fallback` (Đ-03) và toạ độ ở `event_locations`, gọi `DispatchApi.completeTask(...)`.
- [ ] Trong `dispatch`: cập nhật `stop_tasks` (`DONE`, `completed_at`, `recipient_name`), tính lại `stops.status` qua `StopStatusCalculator` (mọi việc hiệu lực xong thì `stops.status = DONE`, ghi `done_at`), phát `StopTaskChanged` và `StopTaskCompleted` mang đủ dữ liệu Đ-07 (`status`, mốc giờ, `recipientName`, `[{proofId, kind, s3Key}]`, `paperworkCollected`, `backfilled`).
- [ ] Chạy `./mvnw verify -DskipITs`.

---

### P11-T04 · Kiểm thử thuộc tính jqwik cho máy trạng thái điểm và chuyến

**Nhánh:** `test/DRV-04-stop-state-jqwik`

**Files:**
- `backend/src/test/java/vn/anlogistics/tms/execution/domain/TripStopExecutionPropertyTest.java`

**Các bước TDD:**
- [ ] Sinh chuỗi sự kiện ngẫu nhiên cho một chuyến nhiều điểm/nhiều việc (`TRIP_STARTED`, `STOP_ARRIVED`, `STOP_WORK_STARTED`, `TASK_COMPLETED`, `STOP_SKIPPED`, quay lại `STOP_ARRIVED`, `STOPS_REORDERED`, `STOP_DEPARTED`) kèm biến thể: đúng thứ tự, đảo thứ tự, nhân bản sự kiện ngẫu nhiên, chia thành nhiều lô mất một phần rồi gửi bù.
- [ ] Kiểm bất biến (BR-11, BR-15, BR-16): không mất sự kiện hợp lệ nào, gửi lặp cho kết quả cuối giống hệt gửi một lần, trạng thái cuối của việc và điểm dừng hội tụ giống nhau giữa luồng đúng thứ tự và luồng đảo thứ tự/gửi lại.
- [ ] Chạy `./mvnw verify -DskipITs` (500+ tries mỗi property).

---

### P11-T05 · PWA tài xế: dẫn đường, mốc giờ tại điểm, camera, chữ ký và Playwright luồng 3

**Nhánh:** `feat/DRV-05-driver-stop-pwa`

**Files:**
- `frontend/apps/driver/package.json` (thêm `signature_pad`, ghim bản > 7 ngày tuổi)
- `frontend/apps/driver/src/api/driverApi.ts` (`requestDriverUpload`, tải `PUT` lên URL ký sẵn kèm SHA-256)
- `frontend/apps/driver/src/db/driverDb.ts` (nâng phiên bản Dexie giữ nguyên `outbox` & `blobs`, lưu `sha256`, `captureFallback` trên `LocalBlob`, cập nhật `recordDriverAction` hỗ trợ ghi kèm `blobs` trong một giao dịch)
- `frontend/apps/driver/src/sync/syncEngine.ts` (nối `uploadBlob` mặc định: `POST /driver/uploads` → `PUT` S3 → đánh dấu `UPLOADED`, chỉ gửi sự kiện khi mọi blob của nó đã `UPLOADED`)
- `frontend/apps/driver/src/media/{photoCapture,signaturePad}.ts(x)` (`getUserMedia` `facingMode: 'environment'`, không cho chọn ảnh thư viện; thu cạnh dài ≤ 1.600 px, JPEG 0,75, in giờ + toạ độ + mã chuyến ở góc dưới; `crypto.subtle.digest('SHA-256')`; dự phòng `<input type="file" accept="image/*" capture="environment">` gắn `captureFallback = true`; giải phóng canvas/stream ngay sau mỗi ảnh để chụp 20 ảnh liên tiếp không rò bộ nhớ)
- `frontend/apps/driver/src/trips/stopActions.ts` (ghi sự kiện + cập nhật `trips`/`stops`/`tasks`/`blobs` trong một giao dịch Dexie cho `TRIP_STARTED`, `STOP_ARRIVED`, `STOP_WORK_STARTED`, `TASK_COMPLETED`, `STOP_SKIPPED`, `STOPS_REORDERED`, `STOP_DEPARTED`; hàm dựng link Google Maps `https://www.google.com/maps/dir/?api=1&destination={lat},{lon}&travelmode=driving`)
- `frontend/apps/driver/src/screens/{StartTripSheet,StopDetailScreen,TaskProofForm,ReorderStopsSheet}.tsx`, cập nhật `TripDetailScreen.tsx`, `vi.ts`
- Test: `frontend/apps/driver/src/media/photoCapture.test.ts`, `frontend/apps/driver/src/sync/blobSync.test.ts`, `frontend/apps/driver/src/screens/StopExecution.test.tsx`, `frontend/e2e/driver-trip-execution.spec.ts` (luồng 3 đến hết các điểm; kết thúc chuyến mở ở P13).

**Các bước TDD:**
- [ ] `pnpm gen:api` sau khi `api/openapi.yaml` có `/api/v1/driver/uploads` và trường mới của `DriverTripStop`.
- [ ] Vitest đỏ: nén ảnh + đóng dấu chữ + tính SHA-256 + tạo khoá S3 định sẵn; thứ tự đồng bộ *ảnh lên S3 trước → sự kiện gửi sau* (ảnh lỗi mạng thì sự kiện chờ, ảnh lên xong thì sự kiện đi ở lượt kế); kiểm tiền điều kiện BR-11/BR-12/BR-14 trên giao diện (nút lớn cuối màn hình, chặn hoàn thành khi thiếu ảnh/chữ ký/tên người nhận).
- [ ] Viết các màn hình và hành động Dexie, toàn bộ chữ tiếng Việt đặt trong `vi.ts`, nhãn trạng thái lấy từ `@tms/domain`.
- [ ] Viết Playwright luồng 3 (`frontend/e2e/driver-trip-execution.spec.ts`): nhận chuyến → bật chế độ máy bay mở giấy vận tải → bật mạng, nhập km đầu + chụp đồng hồ bắt đầu chuyến → đi qua các điểm (đến điểm, bắt đầu bốc/dỡ, chụp ảnh + ký nhận + nhập người nhận, rời điểm).
- [ ] Chạy `cd frontend && pnpm verify`.
