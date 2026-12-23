# EP-003 - Reliable upload queue between phone and server

## Metadata

- ID: EP-003
- Status: ACCEPTED
- Created: 2026-12-22
- Updated: 2026-12-23
- Source: import of docs/improvement-plan (ENG-008, ENG-009, ENG-010, ENG-105, ENG-602, ENG-606)
- Base commit: b7704bb
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: c89e445ffc66
- Implementation: DONE
- Review: APPROVED

## 1. Objective

One refused event, one lost photo or one slow storage call must no longer block or lose the work of a driver.

Out of scope: owner of the queue, handing over events to the office, and logout.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Driver app: classify sync errors and back off | [ENG-008](../../improvement-plan/03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off): IMP-008, AUD-03, GAP-02, TD-10 |
| BRQ2 | Driver app: isolate a refused event | [ENG-009](../../improvement-plan/03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event): IMP-008, AUD-03, GAP-02, T-03 |
| BRQ3 | Server: isolate failures per driver event | [ENG-010](../../improvement-plan/03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event): IMP-007, AUD-03, GAP-02, T-02 |
| BRQ4 | Handle photos that can never be uploaded | [ENG-105](../../improvement-plan/03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded): IMP-009, AUD-03, GAP-02, T-04 |
| BRQ5 | Time limits for storage calls and an explicit connection pool | [ENG-602](../../improvement-plan/03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool): IMP-027, AUD-17, T-15 |
| BRQ6 | Coverage threshold for sync and form code | [ENG-606](../../improvement-plan/03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code): IMP-036, AUD-27, TD-12, TD-13 |

## 3. Existing Implementation

Confirmed in the code on 2026-12-22 by `/verify-plan`, commit b7704bb.

| Fact | Evidence | Label |
| --- | --- | --- |
| In `frontend/apps/driver/src/sync/syncEngine.ts:229-241` any error raises `retryCount`, which nothing reads, and the same batch is sent again at the next trigger. | ENG-008 | VERIFIED |
| There is no batch splitting. The engine deletes an event for every result it does not know (`frontend/apps/driver/src/sync/syncEngine.ts:273-276`). | ENG-009 | VERIFIED |
| The loop in `ProcessDriverEventsBatchUseCase.java:131-150` has one transaction per event but no error handling. | ENG-010 | VERIFIED |
| `uploadPendingBlobs` ignores all errors, and the queue stops at the first event with a pending photo (`syncEngine.ts:211-213`). | ENG-105 | VERIFIED |
| `StorageConfig` builds the clients without timeouts. The pool size is the framework default. | ENG-602 | VERIFIED |
| `pnpm verify` runs tests without coverage. The package `@vitest/coverage-v8` is not installed. | ENG-606; `frontend/package.json` | VERIFIED |
| A full batch of 50 that gets an answer without results is sent again without end (`readyBatch.length < SYNC_BATCH_SIZE` is the only exit). No request has a time limit, and photos are uploaded one by one before any event, also before an SOS. | `syncEngine.ts`, `runLockedSync`, `uploadPendingBlobs` | VERIFIED |
| After an SOS is queued, the phone shows "being sent, call the duty number" while online; that text does not follow the result. | `EmergencyBar.tsx`, `vi.ts:168` | VERIFIED |
| One unknown field, wrong type or missing field in one event makes the whole request 400 or 422, before the use case runs. | `application.yaml:35`, `DriverEventsController.java`, `GlobalExceptionHandler.java` | VERIFIED |
| No error code has status 503, and no lock timeout is configured. | `ErrorCode.java`, `application.yaml` | VERIFIED |
| The server reads each proof photo from S3 (HEAD and GET) inside the database transaction of the event. | `ProofObjectVerifier.java`, `ProcessDriverEventsBatchUseCase.java` | VERIFIED |
| `LOCATION_SAMPLES` is not stored in `driver_events`, so sending it again never returns `DUPLICATE`. Its event gets a new ID each time, and tracking stores the points twice. | `LocationSamplesEventHandler.java`, `PhoneLocationsListener.java`, `TrackingLocationStore.java:55` | VERIFIED |
| Later events of a trip are accepted when an earlier milestone is missing (flag `out_of_order`). `TRIP_COMPLETED` becomes `CONFLICT` while a task is open. Only `TRIP_STARTED` opens the shift; without a shift the server refuses an SOS. | `StopMilestonePolicy.java`, `TripCompletion.java`, `StopMilestoneEventHandler.java:120`, `IncidentEventHandler.java:64` | VERIFIED |
| `driver-offline-sync.spec.ts` calls the API only and opens no page of the app. | `frontend/e2e/driver-offline-sync.spec.ts` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Every failure is treated the same, so a phone repeats a request that can never succeed. |
| BRQ2 | One event that the server refuses with an HTTP error blocks all later work of that driver. |
| BRQ3 | An unexpected error in one event makes the whole batch answer 500, although earlier events are already saved. |
| BRQ4 | One photo that fails permanently holds back every later event. |
| BRQ5 | A slow S3 can hold all database connections, and nothing limits the wait. |
| BRQ6 | Coverage of the most critical client code can fall unnoticed. |

## 5. Proposed Solution

The app learns to tell errors apart and to isolate one event. Only then does the server answer per event. Photos that cannot be uploaded and slow storage get a defined end. A coverage threshold protects the code afterwards.

- **Needs these plans first:** none
- **Why these tasks belong together:** They share the sync engine, the batch endpoint and the meaning of temporary and final errors.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-003-T05 | ENG-010 | EP-003-T03, now a declared dependency (corrected: EP-003-V07) |

## 6. Technical Design

### Architecture

- **EP-003-T01:** driver app
- **EP-003-T02:** driver app
- **EP-003-T03:** execution, shared (error mapping)
- **EP-003-T04:** driver app
- **EP-003-T05:** shared, configuration
- `execution` must not know the S3 library: `S3FileStorage` translates its errors into a new `StorageUnavailableException` in `shared` (corrected: EP-003-V07).
- **EP-003-T06:** frontend, CI

### Database changes

- **EP-003-T02:** None. `status` already is an indexed text field in IndexedDB; only the TypeScript union grows.
- **EP-003-T04:** IndexedDB: new value of `LocalBlobStatus`; no new index.
- No migration on the server.

### API changes

- **EP-003-T03:** No new field and no new result value, because old apps delete events with unknown values. A new `reasonCode` value and a documented 503. The request schema `DriverEventItemRequest` stays the same in `api/openapi.yaml`, although the server now reads each item separately (corrected: EP-003-V06).
- **EP-003-T03:** New `ErrorCode.SERVICE_UNAVAILABLE` (503), listed in tab 4 (corrected: EP-003-V06).

### Compatibility

- **EP-003-T01:** No protocol change. Works with the current server.
- **EP-003-T02:** Older apps do not know `QUARANTINED`, but they never see it because it is local.
- **EP-003-T03:** Release after ENG-009 is on all phones, or raise `driver.min_app_version`. Before the pilot no phone is in use, so both can ship together.
- **EP-003-T04:** No server change. BR rules for required proof stay on the server.
- **EP-003-T05:** Same behaviour with a healthy S3.
- **EP-003-T06:** Build only.

### Transactions, concurrency and failure

- **EP-003-T01:** Clock change while waiting; app killed during the wait; two tabs. A stored wait that ends more than 5 minutes ahead is ignored (corrected: EP-003-V02).
- **All tasks:** An SOS is never set to `QUARANTINED` and never gives up because of a server error (corrected: EP-003-V01).
- **EP-003-T02:** A 500 from a general outage must not quarantine good events: split only when smaller batches succeed or the single event fails alone while another request succeeds. The same rule holds for `REFUSED`: a faulty release or proxy that refuses everything must not empty the queue into quarantine (corrected: EP-003-V03).
- **EP-003-T03:** Error after the handler published an event: the rollback must remove both. Error while recording the refusal itself. A phone location that is sent again must not be stored twice (corrected: EP-003-V06).
- **EP-003-T04:** S3 clock difference gives 403: request a new address before calling it permanent. A photo of a later event must not overtake an earlier event of the same stop (keep the order within one stop). If the finished trip arrives while a task lacks its photo, it becomes `CONFLICT` and the trip stays open; after the photo is retaken the driver finishes the trip again (corrected: EP-003-V05).
- **EP-003-T05:** Large PDF or Excel files to S3 need a longer limit than HEAD requests: set limits per operation.
- **EP-003-T06:** Unstable numbers between machines: measure on CI.

### Security

- **EP-003-T01:** Fewer retries also protect the server when all phones reconnect.
- **EP-003-T02:** None beyond existing rules; the reason must not contain event content in logs.
- **EP-003-T03:** The response must not contain exception text.
- **EP-003-T06:** The coverage tool is a new development dependency: give the reason in the PR and respect the minimum package age.

## 7. Implementation Tasks

### EP-003-T01 · Driver app: classify sync errors and back off

- Status: ACCEPTED
- Source: [ENG-008](../../improvement-plan/03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) · Driver, offline sync · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/sync/syncEngine.test.ts`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/App.tsx`, `docs/05-ung-dung-tai-xe.md`
- Description: Every failure is treated the same, so a phone repeats a request that can never succeed.
- Implementation: Add a pure function `classifySyncError(err)` with the results `TRANSIENT` (network, 408, 429, 502, 503, 504), `UNAUTHORIZED`, `REFUSED` (400, 413, 422) and `SERVER_ERROR` (500). For transient errors wait with exponential back-off and jitter, up to 5 minutes, and honour `Retry-After`. Keep the wait in `meta`, so that a restart does not reset it. A tap on "sync now" and the `online` event skip the wait. SOS never waits longer than the first step.
  - (corrected: EP-003-V02) `SERVER_ERROR` waits in the same way; any status that is not listed counts as `SERVER_ERROR`. Steps 20, 40, 80, 160 and then 300 seconds, with jitter of at most 10 %.
  - (corrected: EP-003-V02) `syncNow` gets the trigger as a parameter. Only the button, `online` and an SOS skip the wait; the timer, a page that becomes visible, new driver actions and location samples respect it. This changes step 2 of the sync flow in tab 5.
  - (corrected: EP-003-V02) Each request gets a time limit (events and trips 30 seconds, photo 120 seconds), which counts as a network error. The response header `Retry-After` is read in `driverApi.ts`.
  - (corrected: EP-003-V01) An SOS is sent first, alone in its own request, before photos and other events. If that fails or is refused, it stays `PENDING` and is tried again at the first step.
  - (corrected: EP-003-V12) An SOS never shares a request with other events, so its failure cannot hold them up. A batch ends before the place of the SOS in the queue; there the SOS is sent alone once more (after the start and before the end of the shift), and the rest follows whatever the answer.
  - (corrected: EP-003-V12) Only a refusal by a rule in that place, with no `TRIP_STARTED` still on the phone, is final: the SOS becomes `REJECTED` as today and stays visible. EP-007-T01 removes the usual reason (`SHIFT_REQUIRED`). Requests for an SOS do not count for AC1.
- Tests: TC-008-U1, TC-008-U2, TC-008-U3, TC-008-U4 (section 8)
- Acceptance criteria:
  - [x] EP-003-T01-AC1: During a one-hour outage a phone sends at most 20 batch requests
  - [x] EP-003-T01-AC2: After the outage all events are sent in order, and none is lost or marked as refused
  - [x] EP-003-T01-AC3: An SOS leaves the phone before waiting photos, and no server error, time limit or internal error removes it from the queue (added: EP-003-V01, corrected: EP-003-V12)

### EP-003-T02 · Driver app: isolate a refused event

- Status: ACCEPTED
- Source: [ENG-009](../../improvement-plan/03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) · Driver, offline sync · size M · gate G1
- Priority: P1
- Depends on: EP-003-T01
- Files: `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/vi.ts`, `frontend/apps/driver/src/sync/syncEngine.test.ts`, `frontend/apps/driver/src/trips/tripStore.ts`, `frontend/apps/driver/src/trips/localEffects.ts`, `frontend/apps/driver/src/trips/tripActions.ts`, `frontend/apps/driver/src/App.tsx`, `frontend/e2e/driver-offline-sync.spec.ts`, `docs/05-ung-dung-tai-xe.md`
- Description: One event that the server refuses with an HTTP error blocks all later work of that driver.
- Implementation: On `REFUSED`, or on the third consecutive `SERVER_ERROR` for the same first event, halve the batch down to one event and set that one to the new status `QUARANTINED`, with the reason. Continue with the rest. Delete events only for `APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE` and `CONFLICT`; keep and quarantine events with unknown results. Events without a result stay pending, and the loop ends if a response contains no result at all. Show the number of quarantined events in the sync bar.
  - (corrected: EP-003-V03) An event is quarantined only if it failed alone **and** another request of the same run was answered with results. Otherwise it stays `PENDING` and the wait of T01 applies. This rule is for HTTP errors; unknown results and lost photos (T04) quarantine directly.
  - (corrected: EP-003-V11) Isolation starts with single events: the first, then the second and third if the one before failed. If all fail, the fault is general: stop and wait. As soon as one gets results, quarantine the failed ones and halve the rest. After `SERVER_ERROR` the third attempt itself is the first single event, and isolation runs at most once per hour; after `REFUSED` there is no such limit. One hour of 500 then costs at most 18 requests (T01-AC1).
  - (corrected: EP-003-V03) AC1 counts for `REFUSED`. For `SERVER_ERROR` the isolation starts at the third attempt; after T03 the server no longer answers 500 for one event.
  - (corrected: EP-003-V01) An SOS is never quarantined, whatever the answer. `REJECTED` with `INTERNAL_ERROR` keeps it `PENDING` too.
  - (corrected: EP-003-V04) The effect of a quarantined event stays visible on the phone after trips are pulled, as for `PENDING`; otherwise the driver does the work a second time. The bar never shows "all synced" while an event is quarantined. Logout stays blocked until EP-004-T03.
  - (corrected: EP-003-V13) `markTripSeen` also looks for a quarantined `TRIP_SEEN`; otherwise each view of the trip adds a new event.
- Tests: TC-009-U1, TC-009-U2, TC-009-U3, TC-009-U4, TC-009-E1 (section 8)
- Acceptance criteria:
  - [x] EP-003-T02-AC1: One permanently refused event delays the others by at most one sync run
  - [x] EP-003-T02-AC2: No code path deletes an event without a known final result

### EP-003-T03 · Server: isolate failures per driver event

- Status: ACCEPTED
- Source: [ENG-010](../../improvement-plan/03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) · Driver, event intake · size M · gate G1
- Priority: P1
- Depends on: EP-003-T02
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/web/DriverEventsController.java`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverEventsBatchIT.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/DriverEventBatchPropertyTest.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/LocationSamplesEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/shared/ErrorCode.java`, `backend/src/main/java/vn/anlogistics/tms/shared/FileStorage.java`, `backend/src/main/java/vn/anlogistics/tms/shared/StorageUnavailableException.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/S3FileStorage.java`, `backend/src/main/java/vn/anlogistics/tms/shared/web/GlobalExceptionHandler.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`, `docs/05-ung-dung-tai-xe.md`, `docs/dinh-chinh-dac-ta.md`
- Description: An unexpected error in one event makes the whole batch answer 500, although earlier events are already saved.
- Implementation: Catch exceptions per event. For temporary errors (connection, lock timeout, serialization, storage unavailable) stop and answer 503 with `Retry-After`; saved events return as `DUPLICATE` later. For any other error roll back that event, return `REJECTED` with `reasonCode=INTERNAL_ERROR`, count it in a metric, log the event ID and exception class, and continue. Unknown JSON fields refuse only the event concerned, not the request.
  - (corrected: EP-003-V06) Temporary means: Spring's `TransientDataAccessException` (this includes optimistic locking and deadlock), `RecoverableDataAccessException`, `DataAccessResourceFailureException`, `CannotCreateTransactionException` and the new `StorageUnavailableException`. Look through the causes.
  - (corrected: EP-003-V06) The controller reads each item separately, with the same strict rules. An invalid item is `REJECTED` with the existing code `MALFORMED_REQUEST` or `VALIDATION_FAILED`. Without a readable `eventId` no result is possible, so the request stays 400; T02 then isolates the event.
  - (corrected: EP-003-V13) The controller hands invalid items to the use case, which counts and logs them as `REJECTED`; otherwise the alarm on refusals would not see them.
  - (corrected: EP-003-V06) `PhoneLocationsRecorded` carries the ID of the driver event, so the existing check in tracking drops a repeated one.
  - (corrected: EP-003-V06) Tab 5 and Đ-02 define `REJECTED` as a fault of the app: add the internal error there, in a new Đ entry.
- Tests: TC-010-U1, TC-010-I1, TC-010-I2, TC-010-I3 (section 8)
- Acceptance criteria:
  - [x] EP-003-T03-AC1: No single event can fail the same batch twice for a permanent reason
  - [x] EP-003-T03-AC2: The metric for received events counts refusals caused by internal errors separately
  - (corrected: EP-003-V06) Use a new counter; the tag `result` of `tms.driver_events.received` stays as it is, because the alarm in `infra/terraform/modules/tms-env/alarms.tf` reads exactly these dimensions.

### EP-003-T04 · Handle photos that can never be uploaded

- Status: ACCEPTED
- Source: [ENG-105](../../improvement-plan/03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) · Driver, proof of delivery · size M · gate G1
- Priority: P1
- Depends on: EP-003-T02
- Files: `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/sync/blobSync.test.ts`, `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/screens/TaskProofForm.tsx`, `frontend/apps/driver/src/screens/StopExecution.tsx`, `frontend/apps/driver/src/screens/TripDetailScreen.tsx`, `frontend/apps/driver/src/screens/ProofParts.tsx`, `frontend/apps/driver/src/trips/stopActions.ts`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/vi.ts`, `frontend/e2e/driver-trip-execution.spec.ts`, `docs/05-ung-dung-tai-xe.md`
- Description: One photo that fails permanently holds back every later event.
- Implementation: Separate temporary errors (network, 5xx, expired address) from permanent ones (unreadable local data, 400 or 413 on the address request, 403 from S3 on two fresh addresses). After a permanent error set the photo to `FAILED`, quarantine its event and continue with the next ones. Offer "take the photo again" on the stop: it replaces the blob under the same event if the event was never sent.
  - (corrected: EP-003-V05) Photos also belong to the start and end of a trip, failed deliveries, shortfalls and incidents. "Take the photo again" is offered for each of them, on the trip if there is no stop. For `TRIP_STARTED` the app asks at once, because without it there is no shift, no SOS and no location on the server.
  - (corrected: EP-003-V05) The S3 key is part of the event content. Replace the blob, every key field that names it (`photoKeys`, `documentPhotoKeys`, `signatureKey`, `odometerPhotoKey`, `captureFallbackKeys`) and the status in one IndexedDB transaction. `deviceTime` stays.
  - (corrected: EP-003-V05) `putToPresignedUrl` throws a typed error with the status instead of a text.
- Tests: TC-105-U1, TC-105-U2, TC-105-U3, TC-105-E1 (section 8)
- Acceptance criteria:
  - [x] EP-003-T04-AC1: Later stops reach the office although one photo failed
  - [x] EP-003-T04-AC2: Driver and office both see which stop lacks its photo
  - Condition (EP-003-V08): the office part needs EP-004-T03 and EP-004-T04, because this task changes nothing on the server.

### EP-003-T05 · Time limits for storage calls and an explicit connection pool

- Status: ACCEPTED
- Source: [ENG-602](../../improvement-plan/03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) · Platform · size S · gate G1
- Priority: P2
- Depends on: EP-003-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageProperties.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/S3FileStorage.java`, `backend/pom.xml`, `backend/src/main/resources/application.yaml`, `backend/src/test/java/vn/anlogistics/tms/shared/infrastructure/StorageConfigTest.java`, `backend/src/test/java/vn/anlogistics/tms/shared/infrastructure/S3FileStorageTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/TaskCompletedIT.java`, `docs/08-ha-tang-van-hanh.md`
- Description: A slow S3 can hold all database connections, and nothing limits the wait.
- Implementation: Connection timeout 2 seconds, total time per call 10 seconds, 2 attempts. Set the pool size and the wait for a connection in the configuration, with the reason in a comment. Map storage timeouts to the temporary errors of ENG-010.
  - (corrected: EP-003-V07) The connection timeout is a setting of the HTTP client. `apache5-client` is already in the application, but only with scope `runtime`: declare it in `pom.xml` without a version of its own.
  - (corrected: EP-003-V07) Upload and download of files: 60 seconds in total. HEAD and proof photos (up to 2 MB): 10 seconds.
  - (corrected: EP-003-V07) Pool of 20 connections and a wait of 5 seconds: PostgreSQL allows 50 (`infra/compose.yaml:81`), and one application runs. A timeout while waiting is a temporary error of T03.
  - (corrected: EP-003-V07) `DriverUploadsIT` only signs addresses and never calls the storage; the tests use `S3FileStorageTest` with a slow local HTTP server and `TaskCompletedIT`.
- Tests: TC-602-U1, TC-602-I1 (section 8)
- Acceptance criteria:
  - [x] EP-003-T05-AC1: No storage call lasts longer than its limit

### EP-003-T06 · Coverage threshold for sync and form code

- Status: ACCEPTED
- Source: [ENG-606](../../improvement-plan/03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) · Frontend · size S · gate G1
- Priority: P3
- Depends on: EP-003-T02, EP-003-T04
- Files: `frontend/apps/driver/vite.config.ts`, `frontend/apps/admin/vite.config.ts`, `frontend/package.json`, `frontend/apps/driver/package.json`, `frontend/apps/admin/package.json`, `frontend/pnpm-lock.yaml`, `.github/workflows/pr.yml`, `docs/09-quy-chuan-phat-trien.md`
- Description: Coverage of the most critical client code can fall unnoticed.
- Implementation: Measure first. Set the present value as threshold for `apps/driver/src/sync`, `db` and `trips`, and for form logic in the admin app. Print the size of each PR in CI as information.
  - (corrected: EP-003-V09) New development dependency `@vitest/coverage-v8` 5.1.2, the version of `vitest`; it is older than the minimum age of 7 days. The threshold is measured after T02 and T04, so that it includes the new code.
  - (corrected: EP-003-V09) "Form logic" in the admin app means the pages that use `useForm` and their schemas.
- Tests: TC-606-I1 (section 8)
- Acceptance criteria:
  - [x] EP-003-T06-AC1: The coverage value is visible in every PR, and a fall below the threshold fails the job

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-008-U1` Classification table for each status and for a network error | unit | EP-003-T01 | here |
| `TC-008-U2` Waiting grows, is limited, is skipped by a manual sync, and survives a new engine instance | unit | EP-003-T01 | here |
| `TC-008-U3` An SOS with 5 photos waiting and a wait running: it is sent first and alone; after 500, `REJECTED` or a time limit it is still `PENDING` | unit | EP-003-T01 | here |
| `TC-008-U4` The server answers 500 to an SOS and accepts everything else: the other events are sent in the same run, the SOS stays `PENDING`. An SOS before `SHIFT_ENDED` is sent between start and end of the shift | unit | EP-003-T01 | here |
| `TC-009-U1` One poisoned event out of 50: 49 are sent, one is quarantined | unit | EP-003-T02 | here |
| `TC-009-U2` A server that answers 500 to everything for 24 simulated hours quarantines nothing, and sends at most 20 batch requests in the first hour | unit | EP-003-T02 | here |
| `TC-009-U4` A server that refuses everything with 400 quarantines nothing; a quarantined event keeps its effect after trips are pulled; an SOS is never quarantined | unit | EP-003-T02 | here |
| `TC-009-U3` Unknown result value and missing results never delete an event | unit | EP-003-T02 | here |
| `TC-009-E1` Extend `frontend/e2e/driver-offline-sync.spec.ts` with a flow that opens the app (today it calls the API only): a route handler refuses one event, the later stop reaches the office | e2e or manual | EP-003-T02 | CI, staging or device |
| `TC-010-U1` Temporary and permanent exception types are mapped as listed | unit | EP-003-T03 | here |
| `TC-010-I1` `T-02`: a test handler throws for the third of five events; the other four are applied, the third is refused | integration | EP-003-T03 | CI |
| `TC-010-I3` One item with an unknown field and one without `deviceTime` among five: both are refused, three are applied. The same `LOCATION_SAMPLES` sent twice stores its points once | integration | EP-003-T03 | CI |
| `TC-010-I2` (the test sets a lock timeout, none is configured) A lock timeout on the third event gives 503; the same batch sent again applies everything once | integration | EP-003-T03 | CI |
| `TC-105-U1` `T-04`: permanent 403 and an unreadable blob; later events are sent | unit | EP-003-T04 | here |
| `TC-105-U2` Temporary errors never become permanent, whatever their number | unit | EP-003-T04 | here |
| `TC-105-U3` Retaking the photo sends the event once, with the new key in every field that named the old one, also for `TRIP_STARTED` | unit | EP-003-T04 | here |
| `TC-105-E1` S3 route answers 403 for one photo; the next stop still reaches the office | e2e or manual | EP-003-T04 | CI, staging or device |
| `TC-602-U1` Configuration values reach the client | unit | EP-003-T05 | here |
| `TC-602-I1` `T-15`: storage with 15 seconds delay: the call fails within the limit, other requests continue | integration | EP-003-T05 | CI |
| `TC-606-I1` Removing one sync test makes CI fail | integration | EP-003-T06 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED | The design may not fit | `/verify-plan`, 2026-12-22 |
| Pool of 20 with a wait of 5 seconds is enough for one application | ASSUMED | Requests fail under load; measure with `ops/perf` | Staging |
| With slow but successful storage calls one event with many photos can still hold a connection for longer than one limit | VERIFIED | Fewer free connections; the pool and the first error limit the effect. Reading photos outside the transaction would be a separate change | - |
| The new app is on all phones before the server change of ENG-010 is released | ASSUMED | Old apps would lose events with unknown results. Before the pilot no real phone is in use, so both may go out together | Project owner |

## 10. Implementation Progress

- Branch: `fix/ENG-001-production-storage` (not committed, together with EP-001 and EP-002)
- Changed files: see `reports/EP-003-implementation.md`
- Blockers: -
- Next action: None. After the merge of pull request 115 set ENG-008, 009, 010, 105, 602 and 606 to `DONE`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-22 | EP-003-T01 | `npx vitest run src/sync` in `apps/driver` | PASS | TC-008-U1 to U4 in `syncRetry.test.ts`; 61 tests with T02 |
| 2026-12-22 | EP-003-T02 | `npx vitest run` in `apps/driver` | PASS | 22 files, 136 tests; TC-009-U1 to U4 in `quarantine.test.ts` |
| 2026-12-22 | EP-003-T02 | Playwright `driver-offline-sync.spec.ts` | CI_PENDING | TC-009-E1 |
| 2026-12-22 | EP-003-T03 | `./mvnw -o test -Dtest=TemporaryFailureTest,ProcessDriverEventsBatchUseCaseTest,DriverEventItemReaderTest,LocationSamplesEventHandlerTest` | PASS | TC-010-U1; also ModularityTests and ArchitectureRulesTest |
| 2026-12-22 | EP-003-T03 | `DriverEventIsolationIT`, `DriverEventsBatchIT`, `OpenApiExportIT` | CI_PENDING | TC-010-I1, I2, I3; `api/openapi.yaml` must stay unchanged |
| 2026-12-22 | EP-003-T04 | `npx vitest run` in `apps/driver` | PASS | 24 files, 160 tests; TC-105-U1 to U3 in `photoLoss.test.ts`, screens in `LostPhotos.test.tsx` |
| 2026-12-22 | EP-003-T04 | Playwright `driver-trip-execution.spec.ts` | CI_PENDING | TC-105-E1 |
| 2026-12-23 | EP-003-T05 | `./mvnw -o test -Dtest=S3FileStorageTest,StorageConfigTest,ArchitectureRulesTest,ModularityTests` | PASS | 39 tests; TC-602-U1; before the change 7 of 7 `S3FileStorageTest` failed |
| 2026-12-23 | EP-003-T05 | `StorageTimeoutIT`, `TaskCompletedIT` | CI_PENDING | TC-602-I1 |
| 2026-12-23 | EP-003-T06 | `npx vitest run --coverage --exclude src/sync/syncRetry.test.ts` in `apps/driver` | PASS | TC-606-I1 done locally: exit 1, `src/sync` below its threshold |
| 2026-12-23 | EP-003-T06 | `pr.yml`, job `frontend` with coverage and PR size | CI_PENDING | Values visible in the run summary |
| 2026-12-23 | EP-003-T06 | `./mvnw -o verify -DskipITs`; `pnpm -r lint`, `typecheck`, `test`, `build` | PASS | All tasks: 957 backend and 268 frontend tests, BUILD SUCCESS, exit 0 |
| 2026-12-23 | EP-003-T01 | `npx vitest run src/sync src/trips` in `apps/driver` (review) | PASS | 9 files, 96 tests |
| 2026-12-23 | EP-003-T04 | `npx vitest run` in `apps/driver` after R01, R02, R03 | PASS | 24 files, 167 tests; the 5 new tests for the findings failed before the change |
| 2026-12-23 | EP-003-T04 | Playwright `driver-trip-execution.spec.ts` after R01, R02, R03 | CI_PENDING | TC-105-E1 |
| 2026-12-23 | EP-003-T05 | `./mvnw -o test -Dtest=ProcessDriverEventsBatchUseCaseTest,ArchitectureRulesTest` after R04 | PASS | 26 tests |
| 2026-12-23 | EP-003-T06 | `./mvnw -o verify -DskipITs`; `pnpm -r lint`, `typecheck`, `test`, `build` after R01 to R04 | PASS | All tasks: 959 backend and 275 frontend tests, exit 0 |
| 2026-12-23 | EP-003-T04 | `npx vitest run` in `apps/driver` (review, round 2) | PASS | 167 tests; R01, R02, R03 also repeated independently |
| 2026-12-23 | EP-003-T05 | `./mvnw -o test` with the 8 unit and architecture test classes of T03 and T05 (review, round 2) | PASS | 74 tests, 0 failures |
| 2026-12-23 | EP-003-T04 | `npx vitest run src/sync/photoLoss.test.ts` in `apps/driver` after R07 | PASS | 31 tests; the 3 new tests failed before the change |
| 2026-12-23 | EP-003-T04 | `pnpm -r lint`, `typecheck`, `test`, `build` after R07 | PASS | 278 frontend tests, coverage thresholds met, exit 0 |
| 2026-12-23 | EP-003-T02 | Playwright `driver-offline-sync.spec.ts` | PASS | [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471): TC-009-E1 |
| 2026-12-23 | EP-003-T03 | `DriverEventIsolationIT`, `DriverEventsBatchIT`, `OpenApiExportIT` | PASS | [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512): 5 and 3 tests; [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704477): 1 test, `api/openapi.yaml` equals the generated file |
| 2026-12-23 | EP-003-T04 | Playwright `driver-trip-execution.spec.ts` | PASS | [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471): TC-105-E1 |
| 2026-12-23 | EP-003-T04 | Playwright `driver-trip-execution.spec.ts` after R01, R02, R03 | PASS | [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471): TC-105-E1 |
| 2026-12-23 | EP-003-T04 | `npx vitest run src/sync/photoLoss.test.ts` in `apps/driver` (review, round 3) | PASS | 31 tests passed |
| 2026-12-23 | EP-003-T05 | `StorageTimeoutIT`, `TaskCompletedIT` | PASS | [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512): 1 and 1 test |
| 2026-12-23 | EP-003-T06 | `pr.yml`, job `frontend` with coverage and PR size | PASS | [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582): driver 94.74% lines, 86.24% branches; admin 14.1% and 17.96%; PR size printed by job `changes` |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-003-V01 | CRITICAL | CLOSED | One server error could take an SOS out of the queue for good, and photos delay it |
| EP-003-V02 | MAJOR | CLOSED | The back-off covered neither 500 nor automatic triggers, and no request had a time limit |
| EP-003-V03 | MAJOR | CLOSED | A server or proxy that refuses everything would quarantine the whole queue |
| EP-003-V04 | MAJOR | CLOSED | The work of a quarantined event would disappear from the phone |
| EP-003-V05 | MAJOR | CLOSED | Retaking a photo ignored the keys in the event and photos without a stop |
| EP-003-V06 | MAJOR | CLOSED | Server isolation: error types, invalid items, 503, repeated locations and documents were incomplete |
| EP-003-V07 | MAJOR | CLOSED | Storage limits: missing dependency on T03, HTTP client, values and a test that never calls the storage |
| EP-003-V08 | MAJOR | CLOSED | The office cannot see a missing photo yet. Condition for EP-003-T04: accept AC2 only after EP-004-T03 and EP-004-T04 |
| EP-003-V09 | MINOR | CLOSED | Coverage package, lock file and order of T06 were missing |
| EP-003-V10 | MINOR | CLOSED | The proof stores `deviceTime` as capture time, also for a photo taken again later. Condition for EP-003-T04: tab 5 says so, and the time printed on the photo is the real one |
| EP-003-V11 | MAJOR | CLOSED | Isolation by halving would send about 100 requests in an hour of 500 and break T01-AC1 |
| EP-003-V12 | MAJOR | CLOSED | An SOS that fails inside a shared batch would hold up all other events |
| EP-003-V13 | MINOR | CLOSED | Refusals by the controller were not counted; three files and the check for `TRIP_SEEN` were missing |
| EP-003-R01 | MAJOR | CLOSED | A general 403 of S3, or 400 on every address request, makes all waiting photos lost for good. Correct in EP-003-T04 |
| EP-003-R02 | MAJOR | CLOSED | A photo with damaged data gets 400 from S3 without end and blocks all later events. Correct in EP-003-T04 |
| EP-003-R03 | MINOR | CLOSED | A hanging S3 delays events without photos by 2 minutes per photo. Correct in EP-003-T04 |
| EP-003-R04 | MINOR | CLOSED | Exhausted connections before the first event give 500, not the documented 503. Belongs to EP-003-T05 |
| EP-003-R05 | INFO | OPEN | No test shows the effect of the connection timeout |
| EP-003-R06 | INFO | OPEN | Files outside the lists of the plan, all explained |
| EP-003-R07 | MINOR | CLOSED | A refused photo that is sent again during an S3 outage delays unrelated events by up to 5 minutes. Correct in EP-003-T04 |

## 13. Final Acceptance

- [x] All tasks are ACCEPTED or dropped with agreement
- [x] Every acceptance criterion is VERIFIED
- [x] CI is green: [run on ebb76f0](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489)
- [x] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: project owner, 2026-12-23
