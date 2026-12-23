# EP-003 - Implementation

## Batch 1 · 2026-12-22 · T01, T02, T03 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-003-T01 | `apps/driver/src/sync/syncRetry.ts` (new), `syncEngine.ts`, `api/driverApi.ts`, tab 5 | `syncRetry.test.ts` (TC-008-U1 to U4) PASS |
| EP-003-T02 | `syncEngine.ts`, `db/driverDb.ts`, `trips/{tripStore,localEffects,tripActions}.ts`, `SyncStatusBar.tsx`, `DriverHomeScreen.tsx`, `App.tsx`, `vi.ts`, `e2e/driver-offline-sync.spec.ts`, tab 5 | `npx vitest run`: 22 files, 136 tests passed. TC-009-E1 waits for CI |
| EP-003-T03 | `ProcessDriverEventsBatchUseCase`, `DriverEventsController`, `LocationSamplesEventHandler`, `GlobalExceptionHandler`, `ErrorCode`, `S3FileStorage`; new `TemporaryFailure`, `DriverEventItemReader`, `StorageUnavailableException`; tabs 4 and 5, Đ-61 | Four unit test classes PASS. `DriverEventIsolationIT` (TC-010-I1 to I3) waits for CI |

Deviations from the plan:

- Quarantine is stricter than planned: after each quarantined event the server must answer successfully once before the next one may be quarantined. Without this, a server that starts to fail in the middle of the isolation put 49 healthy events aside.
- Temporary database errors are also recognised by SQLState class (08, 40, 53, 55, 57), because not every driver error arrives as one of the listed Spring exceptions.
- S3 answers 401 and 403 count as temporary for the server: they are its own permissions, not a fault of the photo.
- Files that the plan did not list: `syncRetry.ts`, `DriverHomeScreen.tsx`, and new test files. The integration tests are in a new class; `DriverEventsBatchIT` and `DriverEventBatchPropertyTest` are unchanged.
- `api/openapi.yaml` is not changed: a unit test shows that the request schema stays the same. `OpenApiExportIT` confirms it in CI.

Open issues: none new.

Next task: EP-003-T04

## Batch 2 · 2026-12-23 · T04, T05, T06 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-003-T04 | New `sync/photoUpload.ts`, `trips/photoRetake.ts`, `screens/LostPhotos.tsx`; `syncEngine.ts`, `driverApi.ts`, `driverDb.ts`, `SyncStatusBar.tsx`, `DriverHomeScreen.tsx`, `TripDetailScreen.tsx`, `App.tsx`, `vi.ts`, `e2e/driver-trip-execution.spec.ts`, `e2e/support/api.ts`, tab 5 | `npx vitest run`: 24 files, 160 tests passed (TC-105-U1 to U3). TC-105-E1 waits for CI |
| EP-003-T05 | `StorageConfig`, `StorageProperties`, `S3FileStorage`, `pom.xml`, `application.yaml`, `IntegrationTestBase`, tab 8; new `S3FileStorageTest`, `SlowStorageServer`, `StorageTimeoutIT` | `S3FileStorageTest` 7 and `StorageConfigTest` 10 passed (TC-602-U1); 7 of 7 failed before the change. TC-602-I1 waits for CI |
| EP-003-T06 | `vite.config.ts` and `package.json` of both apps, root `package.json`, lock file, `pr.yml`, tab 9 | Without `syncRetry.test.ts` the run exits with 1: lines of `src/sync` 90 % < 91 %, branches 81.04 % < 85 % (TC-606-I1, local) |

Full checks after the batch: `./mvnw -o verify -DskipITs`: 957 tests, 0 failures, coverage checks met, BUILD SUCCESS. The four parts of `pnpm verify` ran separately (`pnpm -r lint`, `typecheck`, `test`, `build`), each exit 0, 268 tests.

Coverage measured on 2026-12-23:

| Part | Lines | Branches | Threshold |
| --- | --- | --- | --- |
| Driver `src/sync` | 91.88 % | 85.31 % | 91 / 85 |
| Driver `src/db` | 100 % | 100 % | 100 / 100 |
| Driver `src/trips` | 94.76 % | 78.21 % | 94 / 78 |
| Admin, all pages with `useForm` and their schemas | 14.1 % | 17.96 % | 14 / 17 |
| Admin `orderForm.ts` | 84.44 % | 70.94 % | 84 / 70 |
| Admin `recurringForm.ts` | 95.38 % | 78.39 % | 95 / 78 |

Deviations from the plan:

- T04: retaking a photo is one component on the home screen and in the trip, not a part of `TaskProofForm` and `StopExecution`. It covers all events with photos in one place. 422 on the address request also counts as permanent.
- T05: TC-602-I1 is in the new `StorageTimeoutIT`, because it needs the S3 mode with a slow server; `TaskCompletedIT` is unchanged and still covers the healthy case.
- T05: integration tests keep a pool of 10. Each test configuration has its own pool, and 20 each would exceed the 100 connections of the test database.
- T05: no test covers the connection timeout of 2 seconds itself; only its configured value is checked.
- T06: `pnpm test` now measures coverage and enforces the thresholds. For one file use `npx vitest run <file>`.
- T06: the summary of size and coverage is written to the page of the CI run. Coverage runs only if the frontend changes.

Open issues:

- The admin form pages have almost no tests; the threshold only prevents a further fall.
- EP-003-V08: the office does not see a missing photo before EP-004-T03 and T04. AC2 of T04 must wait for them.
- EP-003-V10 is met in tab 5 (stored time is the time of the event, printed time is the real one); the review closes it.

Next task: none, `/review-plan EP-003`

## Batch 3 · 2026-12-23 · corrections after review round 1 (T04, T05) · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-003-T04, R01 | `syncEngine.ts`, `db/driverDb.ts` (`failReason`, `failedAt`, optional fields without index), `trips/photoRetake.ts`, `vi.ts`, tab 5 | 3 new tests in `photoLoss.test.ts`, failed before the change |
| EP-003-T04, R02 | `sync/photoUpload.ts`, `media/photoCapture.ts` (`sha256OfBytes`) | 1 new test failed before; a second one keeps S3 400 with intact data temporary |
| EP-003-T04, R03 | `syncEngine.ts` | 1 new test failed before; a second one shows that an answer of S3 does not stop the other photos |
| EP-003-T05, R04 | `ProcessDriverEventsBatchUseCase.java`, Đ-61 point 2, tab 8 | `temporaryErrorBeforeTheFirstEventAnswers503` failed before; 26 tests with `ArchitectureRulesTest` passed |

Full checks: `./mvnw -o verify -DskipITs`: 959 tests, 0 failures, BUILD SUCCESS. `pnpm -r lint`, `typecheck`, `test`, `build`: exit 0, 275 tests; the coverage thresholds are met.

What changed for the driver: a photo that S3 or the server refused, with intact data, is sent again as it is: at a tap on "sync now", and automatically at most once per hour. Only damaged data needs a new photo.

Deviations from the plan:

- The task text treats 403 on two fresh addresses as final. The event is still set aside at once, but the photo gets a way back, as the review recommended.
- In the photo test the checksum of the sample photo is now the real one, because the upload compares it. No assertion was removed.
- R04: loading the login session happens before the use case, so an exhausted pool at that point still answers 500. The app waits and sends again in both cases. Đ-61 says so.

Open issues: R05 and R06 are INFO and stay as they are. EP-003-V08 waits for EP-004.

Next task: none, `/review-plan EP-003`, second round

## Batch 4 · 2026-12-23 · correction after review round 2 (T04) · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-003-T04, R07 | `sync/syncEngine.ts` (`uploadPhotos`, `postponeRefused`), `sync/photoLoss.test.ts`, tab 5 | 3 new tests, failed before the change; `npx vitest run src/sync/photoLoss.test.ts`: 31 passed |

Full checks of the frontend: `pnpm -r lint`, `typecheck`, `test`, `build`: exit 0, 278 tests, coverage thresholds met. The backend is unchanged since batch 3 and was not run again.

What changed: any failed automatic or manual retry of a refused photo counts as an attempt, so the next automatic one comes an hour later. Its error no longer starts the general wait. If S3 cannot be reached, the other refused photos are postponed as well, so that they do not use up one time limit per run.

Deviations from the plan: none.

Open issues: a refused photo whose hourly retry falls into a short loss of signal waits one more hour, unless the driver taps "sync now".

Next task: none, `/review-plan EP-003`, third round (R07 only)
