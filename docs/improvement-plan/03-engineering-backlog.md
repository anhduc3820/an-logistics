# 03 · Engineering Backlog

99 tasks. Each one is written so that a developer or a coding agent can start without a new design. Phases are explained in [02](02-implementation-phases.md), decisions (`DEC`) in [00](00-overview.md#open-decisions), and the rules for "done" in [05](05-acceptance-criteria.md).

## How to read a task

- **Status** starts as `TODO` or `BLOCKED`. "Decided" names a decision that is already taken and that the task follows. `DONE` needs evidence in [05](05-acceptance-criteria.md#evidence-register).
- **Priority:** P0 production cannot work or data is lost; P1 needed before real use; P2 needed soon; P3 useful.
- **Size:** S is a small PR; M is one PR near the project limit of about 400 changed lines; L is more than one PR, and the task text says how to split it.
- **Gate:** the latest moment, see [02](02-implementation-phases.md#release-gates).
- Test IDs (`TC-…`) and acceptance IDs (`AC-…`) are used in [04](04-testing-strategy.md), [05](05-acceptance-criteria.md) and [06](06-dependency-map.md).
- Names of new classes, tables, events and endpoints are **proposals**. Look up the specification first (the tabs are listed in `CLAUDE.md`), and write the new name into the tab in the same PR.
- Line numbers refer to commit `b7704bb`.

## Rules for every task

1. Branch `feat/<code>-<short-name>`, one purpose, Conventional Commits with the function code.
2. Write the failing test first. A business rule needs one passing and one violating test with its code in the name.
3. Update the specification tab, `docs/dinh-chinh-dac-ta.md` (next free number after Đ-59) and `api/openapi.yaml` in the same PR.
4. Never edit a merged migration. A breaking schema change takes two releases. The previous app version must run on the new schema.
5. Every use case has exactly one of the four permission markers. A new endpoint is added to `EndpointPermissionIT`.
6. Modules exchange data only through the allowed calls or through `shared.events`. No JOIN across schemas, except the views of `reporting`.
7. If the code differs from the task text, stop and correct the task first.

## Phase 0 · Critical defects and production blockers

### ENG-001 · Use S3 in the AWS profile and refuse local storage in production

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P0 | S | G0 | IMP-001, AUD-01, GAP-01, TD-03, TD-04 | None |

- **Business domain:** Platform, proof of delivery
- **Problem:** On AWS the app stores proof photos inside the container, so they are lost at the next deployment. Driver upload addresses are not S3 addresses.
- **Existing implementation:** `tms.storage.mode` defaults to `local` (`backend/src/main/resources/application.yaml:92`). The `aws` profile sets bucket names but not the mode, `infra/bin/render-env.sh` never writes `TMS_STORAGE_MODE`, and `StorageConfig` falls back to local for every value other than `s3`. `FakeAdapterGuard` does not check storage.
- **Expected implementation:** Set `tms.storage.mode: s3` and `bucket-exports: ${S3_BUCKET_PROOFS}` (Đ-35) in the `aws` profile. Make `StorageConfig` accept only `s3` and `local`, and throw for anything else. Extend `FakeAdapterGuard` so that `tms.env=prod` refuses a mode that is missing, empty or not `s3`. Remove the unused `bucket-static` key; keep `S3_BUCKET_STATIC` in `render-env.sh`, because `infra/compose.yaml:11` gives it to Caddy.
- **Affected modules:** shared, configuration
- **Affected files:** `backend/src/main/resources/application-aws.yaml`, `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`, `backend/src/test/java/vn/anlogistics/tms/AwsProfileConfigTest.java`, `backend/src/test/java/vn/anlogistics/tms/shared/FakeAdapterGuardTest.java`, `docs/08-ha-tang-van-hanh.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Local development and CI keep `local`, because only the `aws` profile and the `prod` guard change.
- **Security:** Photos leave the container and rely on the instance role; no access key is added.
- **Failure scenarios:** Missing bucket variable: the app must stop at startup, not at the first upload.
- **Unit tests:**
  - `TC-001-U1` `AwsProfileConfigTest`: the `aws` profile has mode `s3` and all bucket values come from variables
  - `TC-001-U2` `FakeAdapterGuardTest`: `prod` with `local`, empty and unknown mode does not start; `prod` with `s3` starts; `staging` is not affected by the guard
  - `TC-001-U3` `StorageConfig` with mode `S4` throws with the key name in the message
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-001-1` An app started with only the variables written by `infra/bin/render-env.sh` returns `https://` upload addresses for the configured proofs bucket
  - `AC-001-2` `prod` with a local or unknown storage mode does not start

### ENG-002 · CI test that starts the app from the generated server settings

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P0 | M | G0 | IMP-002, AUD-01, GAP-01, TD-05, T-01 | [ENG-001](#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) |

- **Business domain:** Platform, delivery pipeline
- **Problem:** No test starts the app the way the server does, so the storage defect passed every check.
- **Existing implementation:** `infra/tests/app-smoke.test.sh` starts the container with its own hand-written variables. `infra/tests/render-env.test.sh` checks the generated file but does not start the app with it.
- **Expected implementation:** In the smoke test, generate the file with `render-env.sh` from the test parameters in `infra/tests/fixtures`, start the container with it, and override only the addresses of PostgreSQL, Redis and the S3 endpoint (RustFS, as in `infra/ci/e2e-stack.sh`). Log in as a seeded driver, request an upload address, PUT a small JPEG, and check that the object exists in the bucket.
- **Affected modules:** infra tests only
- **Affected files:** `infra/tests/app-smoke.test.sh`, `infra/tests/render-env.test.sh`, `infra/ci/e2e-stack.sh`, `.github/workflows/pr.yml`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Test code only.
- **Security:** Use generated test values. Never read real parameters.
- **Failure scenarios:** The S3 endpoint override must be the only storage setting changed; overriding the mode would hide the defect again.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-002-I1` The script passes on the current branch and fails when `mode: s3` is removed from the `aws` profile (run both once and put the output in the PR)
  - `TC-002-I2` The script fails when a required variable is removed from the generated file
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-002-1` Reverting ENG-001 makes this CI step fail
  - `AC-002-2` The step runs in the PR workflow whenever `backend/` or `infra/` changes

### ENG-003 · Upload and export check after every deployment

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P0 | S | G1 | IMP-002, AUD-01, GAP-01 | [ENG-001](#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) |

- **Business domain:** Platform, operations
- **Problem:** After a deployment nobody knows whether photos can be stored.
- **Existing implementation:** `infra/bin/smoke.sh` checks health, login and an empty event batch.
- **Expected implementation:** With the test driver account, call `POST /api/v1/driver/uploads`, PUT a tiny image and fail if S3 refuses. With the office account, request a small export and download it. Remove or expire test objects through a fixed key prefix or the existing retention rule.
- **Affected modules:** infra scripts
- **Affected files:** `infra/bin/smoke.sh`, `infra/tests/app-smoke.test.sh`, `docs/runbooks/deploy.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** The checks stay optional when the smoke accounts are not configured, but the script then prints that they were skipped.
- **Security:** Never print the presigned address, cookie or password.
- **Failure scenarios:** S3 answers 403; the export job never finishes (limit the wait).
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-003-I1` Script test with a refused upload, a slow export and missing accounts
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-003-1` On staging, a wrong bucket policy makes the smoke test fail
  - `AC-003-2` The log of a successful deployment shows the upload and export lines as `ok`

### ENG-004 · Collect the written client and owner decisions

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | S | G1 | IMP-018, AUD-09, TD-15 | None |

- **Business domain:** Business
- **Problem:** The scope rests on provisional decisions, and several tasks below need an answer first.
- **Existing implementation:** The errata entries Đ-46 to Đ-51 hold the assumed answers. The separate decision file was removed on 2026-12-22 and is only in the git history. Pricing was shelved on 2026-12-14; the owner confirmed this on 2026-12-22.
- **Expected implementation:** The owner answered eleven questions on 2026-12-22, see [decisions taken](00-overview.md#decisions-taken). Record them as a new Đ entry in `docs/dinh-chinh-dac-ta.md`, marked as final or "client has not confirmed". Send the client one page with the answers that are "still to confirm", and with the [open decisions](00-overview.md#open-decisions) that need the client or an adviser. Record each answer with role and date in the Đ entry, then update the affected tab.
- **Affected modules:** documentation
- **Affected files:** `docs/dinh-chinh-dac-ta.md`, `docs/02-nghiep-vu.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Documentation only.
- **Security:** Keep names and phone numbers of client staff out of the repository, except roles.
- **Failure scenarios:** No answer: write the responsible person and a deadline. The dependent tasks stay `BLOCKED`.
- **Unit tests:** Not applicable, no code changes.
- **Integration tests:** Not applicable, no code changes.
- **End-to-end tests:** Not applicable, no code changes.
- **Acceptance criteria:**
  - `AC-004-1` Every decision has an answer with date, or a responsible person with a deadline
  - `AC-004-2` Every answered decision that changes behaviour is merged into its spec tab

### ENG-005 · First staging environment and deployment

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-01) | P0 | L | G1 | IMP-003, AUD-02, GAP-13 | [ENG-001](#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-002](#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings); decision [DEC-01](00-overview.md#open-decisions) |

- **Business domain:** Infrastructure
- **Problem:** Nothing has ever run on AWS.
- **Existing implementation:** Terraform, scripts and `docs/runbooks/aws-first-apply.md` exist and are tested only with mock providers.
- **Expected implementation:** The owner follows the runbook; the engineer corrects it wherever it differs from reality, in small PRs. Run the smoke test and the Playwright flows against staging with test data. Send one real email from staging. An agent must never run `terraform apply`.
- **Affected modules:** infrastructure
- **Affected files:** `infra/terraform/envs/staging`, `docs/runbooks/aws-first-apply.md`, `docs/runbooks/deploy.md`
- **Database migration:** All existing migrations run for the first time on the real server image.
- **API contract:** No change.
- **Backward compatibility:** New environment.
- **Security:** Secrets only in the parameter store. Budget alarm active before the first apply.
- **Failure scenarios:** Partial apply; certificate or DNS delay; image architecture mismatch (ARM).
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-005-I1` Smoke test on staging, including ENG-003 when merged
- **End-to-end tests:**
  - `TC-005-E1` All existing Playwright flows against staging
- **Acceptance criteria:**
  - `AC-005-1` A release built by CI runs on staging and its version is visible
  - `AC-005-2` The runbook contains the date and the corrections found during the run

### ENG-006 · Alarm delivery and rollback rehearsal

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P0 | S | G1 | IMP-003, AUD-02, T-14 | [ENG-005](#eng-005--first-staging-environment-and-deployment) |

- **Business domain:** Operations
- **Problem:** Alarms and rollback exist on paper only.
- **Existing implementation:** Alarms are defined in Terraform; `infra/bin/deploy.sh` keeps the previous version.
- **Expected implementation:** Trigger each alarm once and confirm that a person receives it. Deploy a version with a harmless additive migration, then go back to the previous version and run the smoke test.
- **Affected modules:** operations
- **Affected files:** `docs/runbooks/deploy.md`, `infra/bin/deploy.sh`, `infra/tests/deploy.test.sh`
- **Database migration:** One additive test migration, or the next real additive one. Prove that the old version still starts on the new schema.
- **API contract:** No change.
- **Backward compatibility:** This task proves the rule that a migration must work with the previous version.
- **Security:** Alarm messages must not contain personal data.
- **Failure scenarios:** The old version refuses the newer schema (check the Flyway setting for unknown future migrations).
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-006-I1` Rollback on staging with a changed schema, followed by the smoke test
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-006-1` Every alarm has a recorded delivery time and recipient role
  - `AC-006-2` Rollback after a migration succeeds within the maintenance window

### ENG-007 · Restore drill on staging

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P0 | M | G1 | IMP-004, AUD-02, T-11 | [ENG-005](#eng-005--first-staging-environment-and-deployment) |

- **Business domain:** Operations
- **Problem:** Recovery has never been tried with a real backup.
- **Existing implementation:** `ops/restore-check/restore-check.sh` and `docs/runbooks/restore.md` exist.
- **Expected implementation:** Restore a full backup plus WAL to an empty machine, compare row counts of the main tables and the newest transaction with the source, start the app on the copy, and open one order with its photo.
- **Affected modules:** operations
- **Affected files:** `ops/restore-check/restore-check.sh`, `docs/runbooks/restore.md`, `infra/tests/restore-check.test.sh`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Operates on a copy.
- **Security:** The restored copy holds personal data once production is live: same access rules, delete it after the drill.
- **Failure scenarios:** Missing WAL segment, wrong encryption key, disk too small.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-007-I1` The drill itself; repeat with production settings before go-live
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-007-1` The runbook has a line with date, database size, duration and data age
  - `AC-007-2` Data age is at most 15 minutes and duration at most 4 hours, or a task exists for the difference

### ENG-008 · Driver app: classify sync errors and back off

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | S | G1 | IMP-008, AUD-03, GAP-02, TD-10 | None |

- **Business domain:** Driver, offline sync
- **Problem:** Every failure is treated the same, so a phone repeats a request that can never succeed.
- **Existing implementation:** In `frontend/apps/driver/src/sync/syncEngine.ts:229-241` any error raises `retryCount`, which nothing reads, and the same batch is sent again at the next trigger.
- **Expected implementation:** Add a pure function `classifySyncError(err)` with the results `TRANSIENT` (network, 408, 429, 502, 503, 504), `UNAUTHORIZED`, `REFUSED` (400, 413, 422) and `SERVER_ERROR` (500). For transient errors wait with exponential back-off and jitter, up to 5 minutes, and honour `Retry-After`. Keep the wait in `meta`, so that a restart does not reset it. A tap on "sync now" and the `online` event skip the wait. SOS never waits longer than the first step.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/sync/syncEngine.test.ts`, `docs/05-ung-dung-tai-xe.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** No protocol change. Works with the current server.
- **Security:** Fewer retries also protect the server when all phones reconnect.
- **Failure scenarios:** Clock change while waiting; app killed during the wait; two tabs.
- **Unit tests:**
  - `TC-008-U1` Classification table for each status and for a network error
  - `TC-008-U2` Waiting grows, is limited, is skipped by a manual sync, and survives a new engine instance
- **Integration tests:** None; the server does not change.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-008-1` During a one-hour outage a phone sends at most 20 batch requests
  - `AC-008-2` After the outage all events are sent in order, and none is lost or marked as refused

### ENG-009 · Driver app: isolate a refused event

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | M | G1 | IMP-008, AUD-03, GAP-02, T-03 | [ENG-008](#eng-008--driver-app-classify-sync-errors-and-back-off) |

- **Business domain:** Driver, offline sync
- **Problem:** One event that the server refuses with an HTTP error blocks all later work of that driver.
- **Existing implementation:** There is no batch splitting. The engine deletes an event for every result it does not know (`frontend/apps/driver/src/sync/syncEngine.ts:273-276`).
- **Expected implementation:** On `REFUSED`, or on the third consecutive `SERVER_ERROR` for the same first event, halve the batch down to one event and set that one to the new status `QUARANTINED`, with the reason. Continue with the rest. Delete events only for `APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE` and `CONFLICT`; keep and quarantine events with unknown results. Events without a result stay pending, and the loop ends if a response contains no result at all. Show the number of quarantined events in the sync bar.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/vi.ts`, `frontend/apps/driver/src/sync/syncEngine.test.ts`, `docs/05-ung-dung-tai-xe.md`
- **Database migration:** None. `status` already is an indexed text field in IndexedDB; only the TypeScript union grows.
- **API contract:** No change.
- **Backward compatibility:** Older apps do not know `QUARANTINED`, but they never see it because it is local.
- **Security:** None beyond existing rules; the reason must not contain event content in logs.
- **Failure scenarios:** A 500 from a general outage must not quarantine good events: split only when smaller batches succeed or the single event fails alone while another request succeeds.
- **Unit tests:**
  - `TC-009-U1` One poisoned event out of 50: 49 are sent, one is quarantined
  - `TC-009-U2` A server that answers 500 to everything for 24 simulated hours quarantines nothing
  - `TC-009-U3` Unknown result value and missing results never delete an event
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-009-E1` Extend `frontend/e2e/driver-offline-sync.spec.ts`: a route handler refuses one event, the later stop reaches the office
- **Acceptance criteria:**
  - `AC-009-1` One permanently refused event delays the others by at most one sync run
  - `AC-009-2` No code path deletes an event without a known final result

### ENG-010 · Server: isolate failures per driver event

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | M | G1 | IMP-007, AUD-03, GAP-02, T-02 | [ENG-009](#eng-009--driver-app-isolate-a-refused-event) |

- **Business domain:** Driver, event intake
- **Problem:** An unexpected error in one event makes the whole batch answer 500, although earlier events are already saved.
- **Existing implementation:** The loop in `ProcessDriverEventsBatchUseCase.java:131-150` has one transaction per event but no error handling.
- **Expected implementation:** Catch exceptions per event. For temporary errors (connection, lock timeout, serialization, storage unavailable) stop and answer 503 with `Retry-After`; saved events return as `DUPLICATE` later. For any other error roll back that event, return `REJECTED` with `reasonCode=INTERNAL_ERROR`, count it in a metric, log the event ID and exception class, and continue. Unknown JSON fields refuse only the event concerned, not the request.
- **Affected modules:** execution, shared (error mapping)
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/web/DriverEventsController.java`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverEventsBatchIT.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/DriverEventBatchPropertyTest.java`, `docs/04-api-su-kien.md`
- **Database migration:** None.
- **API contract:** No new field and no new result value, because old apps delete events with unknown values. A new `reasonCode` value and a documented 503.
- **Backward compatibility:** Release after ENG-009 is on all phones, or raise `driver.min_app_version`. Before the pilot no phone is in use, so both can ship together.
- **Security:** The response must not contain exception text.
- **Failure scenarios:** Error after the handler published an event: the rollback must remove both. Error while recording the refusal itself.
- **Unit tests:**
  - `TC-010-U1` Temporary and permanent exception types are mapped as listed
- **Integration tests:**
  - `TC-010-I1` `T-02`: a test handler throws for the third of five events; the other four are applied, the third is refused
  - `TC-010-I2` A lock timeout on the third event gives 503; the same batch sent again applies everything once
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-010-1` No single event can fail the same batch twice for a permanent reason
  - `AC-010-2` The metric for received events counts refusals caused by internal errors separately

### ENG-011 · Return skipped stops to planning when a trip completes

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G1 | DR-01 | None; decided: [DEC-02](00-overview.md#decisions-taken) |

- **Business domain:** Dispatch, order
- **Problem:** A trip can be completed with skipped stops. The tasks stay `PENDING` on a finished trip, so the order can never be planned again. The deep review reproduced this in SQL.
- **Existing implementation:** `StopMilestonePolicy.canComplete` accepts `SKIPPED`. `TripCompletion.java:63-118` does not touch the pending tasks, and the unique index `uq_stop_tasks_active` then refuses a new task for the same order point.
- **Expected implementation:** Inside `TripCompletion.complete`, cancel the `PENDING` tasks of skipped stops with the existing `TripStore.cancelTask`, publish `StopTaskChanged` with `CANCELLED` and trip status `COMPLETED` for each (as `CancelTripUseCase` does), so that `order` recalculates the status, and open one `STOP_ISSUE` work item per order. If goods of that order are on board, the work item must be recognised by `ReturnCargo`. Apply the same to completion through later entry and of transferred trips.
- **Affected modules:** dispatch; order through the existing listener
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripCompletion.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/TripCompletionPolicyTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/StopMilestonesIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- **Database migration:** No schema change. If production already holds trips when this ships, add a one-off repair migration for stranded tasks; before the pilot it is not needed.
- **API contract:** No change.
- **Backward compatibility:** `StopTaskChanged` is unchanged. Check that every listener accepts `CANCELLED` together with trip status `COMPLETED`.
- **Security:** None; the driver may still complete the trip.
- **Failure scenarios:** Duplicate completion event; completion while the order is being cancelled; a stop with one done and one pending task.
- **Unit tests:**
  - `TC-011-U1` Skipped stop with one pending and one done task: only the pending one is cancelled
- **Integration tests:**
  - `TC-011-I1` `DR01`: complete with a skipped delivery; the order is waiting again, can be planned on a second trip, and has one open work item
  - `TC-011-I2` Sending the completion twice creates one work item
- **End-to-end tests:**
  - `TC-011-E1` Extend `frontend/e2e/shortfall-failed-reschedule.spec.ts` with a skipped stop that is planned again
- **Acceptance criteria:**
  - `AC-011-1` The query "PENDING tasks on COMPLETED trips" returns 0 after every completion test
  - `AC-011-2` The order can be put on a new trip without any manual repair

### ENG-012 · Warn the driver before completing with skipped stops

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G1 | DR-01 | None |

- **Business domain:** Driver
- **Problem:** The driver does not notice that work remains when a skipped stop is left behind.
- **Existing implementation:** `activeStop` in `frontend/apps/driver/src/trips/stopActions.ts:307-314` returns to skipped stops last, and `CompleteTripSheet` does not mention them.
- **Expected implementation:** In `CompleteTripSheet` list skipped stops by address, with "go to this stop" as the main action and "complete anyway" as the second one. No new event type.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/screens/CompleteTripSheet.tsx`, `frontend/apps/driver/src/screens/TripActions.test.tsx`, `frontend/apps/driver/src/vi.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Interface only.
- **Security:** None.
- **Failure scenarios:** Stop cancelled by the office while the sheet is open: refresh from the local database.
- **Unit tests:**
  - `TC-012-U1` The sheet lists skipped stops, and lists nothing when there are none
  - `TC-012-U2` "Complete anyway" records exactly one event
- **Integration tests:** None; the server does not change.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-012-1` A driver cannot complete a trip with skipped stops without seeing their names

### ENG-013 · Server: accept SOS outside an open shift

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G1 | DR-02, GAP-20 | None; decided: [DEC-03](00-overview.md#decisions-taken) |

- **Business domain:** Safety
- **Problem:** An SOS sent before the shift starts or after it closed automatically is refused, so nobody is alerted.
- **Existing implementation:** `IncidentEventHandler.java:62-65` refuses `SOS_RAISED` with `SHIFT_REQUIRED`, like ordinary incidents.
- **Expected implementation:** Skip the shift check for `SOS_RAISED` only. Add the flag `OUTSIDE_SHIFT` to the event result. Store a location only if the existing consent and shift rules accept it (`ctx.acceptedLocation()`, BR-28). `INCIDENT_REPORTED` keeps the rule.
- **Affected modules:** execution, dispatch (title of the work item)
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/IncidentEventHandlerTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/TripEventsIT.java`, `docs/02-nghiep-vu.md`, `docs/05-ung-dung-tai-xe.md`
- **Database migration:** None. `driver_events.flags` is free text, and `incidents.trip_id` may be empty.
- **API contract:** A new flag value in the batch result. `flags` is an open list, so this is additive.
- **Backward compatibility:** Old apps gain the behaviour without an update when they send the event.
- **Security:** The account must still be active and own `driver.self`. Rate limiting stays as for other events.
- **Failure scenarios:** Repeated SOS (see ENG-114); driver without a truck.
- **Unit tests:**
  - `TC-013-U1` SOS without a shift is applied with the flag; an incident without a shift is still refused
  - `TC-013-U2` Without a shift no location is stored, even when the phone sends one
- **Integration tests:**
  - `TC-013-I1` SOS outside a shift opens one `SOS` work item and one notification for the people on duty
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-013-1` Every SOS from an active driver account opens a work item, whatever the shift state

### ENG-014 · Driver app: SOS button always available, with an honest result

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G1 | DR-02, GAP-20 | [ENG-013](#eng-013--server-accept-sos-outside-an-open-shift) |

- **Business domain:** Safety, driver
- **Problem:** Outside a shift the button is hidden, and after a refusal the app still says that the alert was sent.
- **Existing implementation:** `App.tsx:186` and `useInShift.ts:6-15` hide the emergency bar. A refused event leaves the local mark untouched.
- **Expected implementation:** Show the emergency bar for every logged-in driver. Show three states: "sending", "received by the office" (after a result other than `REJECTED`) and "not received, call now" with the hotline (after a refusal, or 30 seconds without an answer). If the hotline is empty, show the company number from the bootstrap data, if there is one.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.test.tsx`, `frontend/apps/driver/src/trips/useInShift.ts`, `frontend/apps/driver/src/vi.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** With an older server the refusal is now shown honestly.
- **Security:** The button must not reveal data of the previous user after logout.
- **Failure scenarios:** Offline for a long time; app restarted while sending; refusal after "sending".
- **Unit tests:**
  - `TC-014-U1` The bar is visible without a shift
  - `TC-014-U2` Each of the three states, including restart while offline
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-014-E1` Extend `frontend/e2e/breakdown-transfer.spec.ts` or add a short flow: SOS before the shift starts appears in the office
- **Acceptance criteria:**
  - `AC-014-1` The text "received" is shown only after the server accepted the event
  - `AC-014-2` With no connection the driver sees the phone number within 30 seconds

### ENG-015 · SOS duty list, enforced hotline and night rehearsal

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-11) | P1 | S | G1 | IMP-021, AUD-11, GAP-20 | [ENG-005](#eng-005--first-staging-environment-and-deployment), [ENG-014](#eng-014--driver-app-sos-button-always-available-with-an-honest-result); decision [DEC-11](00-overview.md#open-decisions) |

- **Business domain:** Safety, operations
- **Problem:** Nobody is assigned at night, and empty settings only cause a warning.
- **Existing implementation:** `sos.oncall_user_ids` and `sos.hotline` are empty by default. `infra/bin/smoke.sh` prints a warning.
- **Expected implementation:** Enter the names, substitutes and hotline in the settings, not in the repository. Make the smoke test fail in `prod` when either is empty. Send one alert at night from a real phone and record the times.
- **Affected modules:** operations, infra script
- **Affected files:** `infra/bin/smoke.sh`, `docs/huong-dan/truc-dem.md`, `infra/tests/app-smoke.test.sh`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Staging keeps the warning.
- **Security:** Phone numbers of staff stay in the settings table.
- **Failure scenarios:** The person on duty has notifications switched off or a silent phone; escalation must reach the substitute.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-015-I1` Script test: `prod` with an empty hotline or empty duty list fails, `staging` warns
- **End-to-end tests:**
  - `TC-015-E1` Manual rehearsal at night on a real phone
- **Acceptance criteria:**
  - `AC-015-1` The person on duty confirms the alert within `sos.escalate_after_min`, and the result is recorded in the guide

## Phase 1 · Business correctness and data integrity

### ENG-101 · Local queue version 2 with an owner per event

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | M | G1 | IMP-010, AUD-04, GAP-02, TD-09, T-09 | [ENG-009](#eng-009--driver-app-isolate-a-refused-event) |

- **Business domain:** Driver, offline sync
- **Problem:** Queued events have no author. If the session ends and a colleague logs in on the same phone, events are sent under the wrong name.
- **Existing implementation:** `OutboxEvent` in `frontend/apps/driver/src/db/driverDb.ts:40-54` has no user. `claimLocalTrips` removes trips of the previous user but keeps the queue.
- **Expected implementation:** Add IndexedDB version 2 with the indexed field `ownerUserId`. `recordDriverAction` fills it from the current session. The upgrade fills it from the `tripsOwner` value in `meta`; if there is none, mark the event `QUARANTINED` with reason `OWNER_UNKNOWN`. The engine sends only events of the logged-in user, and the sync bar tells how many events of other users wait on the phone.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/session/sessionCache.ts`, `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `docs/05-ung-dung-tai-xe.md`
- **Database migration:** IndexedDB only: `version(2).stores(...).upgrade(...)`. Keep the version 1 definition so that Dexie can upgrade. No server migration.
- **API contract:** No change.
- **Backward compatibility:** The upgrade must keep a full queue. A downgrade of the app is not possible after the upgrade, so test on staging first.
- **Security:** Fixes wrong attribution. Do not show names of other users, only the number.
- **Failure scenarios:** Upgrade interrupted; second tab still on version 1 (handle `versionchange`); phone storage full.
- **Unit tests:**
  - `TC-101-U1` Upgrade from version 1 with 200 events, photos and a known owner keeps everything
  - `TC-101-U2` Upgrade without an owner quarantines, never sends
  - `TC-101-U3` `T-09`: driver B logs in; events of A are not sent; A logs in again and they are sent in order
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-101-E1` Two drivers on one phone, offline events of the first (extend `driver-offline-sync.spec.ts`)
- **Acceptance criteria:**
  - `AC-101-1` No event is sent in a session of another user
  - `AC-101-2` No event is lost during the upgrade in the tests above

### ENG-102 · Server intake for events that cannot be processed

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | M | G1 | IMP-010, AUD-04, GAP-02 | None |

- **Business domain:** Driver, event intake
- **Problem:** A refused event exists only on the phone. The office cannot see it, and the server log does not contain its content.
- **Existing implementation:** `SubmitDriverClientLogsUseCase` writes a log line without content. Refused events are kept locally and block logout.
- **Expected implementation:** New endpoint that stores the original event once, by event ID, and publishes `UndeliveredEventReceived`; `dispatch` opens a `DATA_ANOMALY` work item that refers to it. New table `execution.undelivered_events`: `id` (the event ID), `company_id`, `driver_user_id`, `device_id`, `trip_id`, `stop_id`, `type`, `payload jsonb`, `device_time`, `app_version`, `reason_code`, `received_at`, `resolution` (`OPEN`, `ENTERED`, `DISMISSED`), `resolved_by`, `resolved_at`, `resolution_note`, `version`.
- **Affected modules:** execution, dispatch, shared.events
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application`, `backend/src/main/java/vn/anlogistics/tms/execution/web/DriverEventsController.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/execution`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DataAnomalyListener.java`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `docs/03-co-so-du-lieu.md`, `docs/04-api-su-kien.md`, `docs/05-ung-dung-tai-xe.md`
- **Database migration:** New table `execution.undelivered_events` with an index on `(company_id, resolution, received_at)`. Additive. Add it to the retention job, with the retention of `driver_events`.
- **API contract:** `POST /api/v1/driver/events/undeliverable`, permission `driver.self`, body `{deviceId, events[≤50]}`, answer 200 with the list of accepted event IDs. Safe to repeat.
- **Backward compatibility:** New endpoint. Old apps do not call it.
- **Security:** The payload may contain a location: apply BR-28, drop the location without consent. Never log the payload. Limit size and rate as for the batch.
- **Failure scenarios:** Event was applied in the meantime: answer accepted, open no work item. Unknown event type: store it as text.
- **Unit tests:**
  - `TC-102-U1` Mapping, size limit and location removal
- **Integration tests:**
  - `TC-102-I1` Sent twice: one row, one work item
  - `TC-102-I2` An event that already exists in `driver_events` creates no work item
  - `TC-102-I3` Permission matrix for the new endpoint
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-102-1` Every accepted event is visible as a work item within one minute
  - `AC-102-2` The endpoint accepts any event the batch endpoint refuses, except invalid JSON

### ENG-103 · Driver app: hand over failed events and unblock logout

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | S | G1 | IMP-010, AUD-04, GAP-02 | [ENG-101](#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-102](#eng-102--server-intake-for-events-that-cannot-be-processed) |

- **Business domain:** Driver, offline sync
- **Problem:** One refused event blocks logout for ever.
- **Existing implementation:** `hasPendingOutbox` counts refused events too, and nothing removes them.
- **Expected implementation:** After each sync, send `REJECTED` and `QUARANTINED` events of the current user to the new endpoint. Delete the local copy and its photos only for IDs that the server confirmed. Upload photos first, if possible. Tell the driver "sent to the office for checking". Logout is blocked only while events wait for the network.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/Logout.test.tsx`, `frontend/apps/driver/src/vi.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** If the server answers 404 (older version), keep the present behaviour.
- **Security:** Photos stay on the phone until the server has the event, then are removed.
- **Failure scenarios:** Confirmation lost: sending again is harmless. Photo cannot be uploaded: hand over the event without it and say so.
- **Unit tests:**
  - `TC-103-U1` Confirmed IDs are deleted, others stay
  - `TC-103-U2` Logout is possible right after the handover, and refused while offline
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-103-E1` A refused event, then logout, in `frontend/e2e/driver-offline-sync.spec.ts`
- **Acceptance criteria:**
  - `AC-103-1` While the phone is online there is no state in which logout stays blocked for more than one sync run

### ENG-104 · Office screen for undelivered driver events

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | M | G1 | IMP-010, AUD-04, GAP-02 | [ENG-102](#eng-102--server-intake-for-events-that-cannot-be-processed) |

- **Business domain:** Dispatch
- **Problem:** The office needs the content of a failed event in order to enter it or dismiss it.
- **Existing implementation:** Work items show a title only. Later entry exists (`BackfillEventsUseCase`, `BackfillDialog.tsx`).
- **Expected implementation:** Read endpoint for one undelivered event, and an action to resolve it as `ENTERED` or `DISMISSED` with a note. In the work item panel show action name, time, stop and reason, with "enter now", which opens the existing later-entry dialog filled in, and "dismiss".
- **Affected modules:** execution, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application`, `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx`, `frontend/apps/admin/src/features/dispatch/BackfillDialog.tsx`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `docs/04-api-su-kien.md`
- **Database migration:** None; uses the table of ENG-102.
- **API contract:** `GET /api/v1/undelivered-events/{id}` and `POST /api/v1/undelivered-events/{id}/resolve`, permission `trip.backfill`.
- **Backward compatibility:** Additive.
- **Security:** Same company only, otherwise 404. Resolution goes to the audit log (BR-30).
- **Failure scenarios:** Two users resolve at the same time: the second gets 409 `VERSION_CONFLICT`.
- **Unit tests:**
  - `TC-104-U1` Component test for both actions and for an event without a stop
- **Integration tests:**
  - `TC-104-I1` Resolve, resolve twice, other company, permission matrix
- **End-to-end tests:**
  - `TC-104-E1` From a refused event on the phone to a completed stop in the office
- **Acceptance criteria:**
  - `AC-104-1` The office can finish every undelivered event without a developer

### ENG-105 · Handle photos that can never be uploaded

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P1 | M | G1 | IMP-009, AUD-03, GAP-02, T-04 | [ENG-009](#eng-009--driver-app-isolate-a-refused-event) |

- **Business domain:** Driver, proof of delivery
- **Problem:** One photo that fails permanently holds back every later event.
- **Existing implementation:** `uploadPendingBlobs` ignores all errors, and the queue stops at the first event with a pending photo (`syncEngine.ts:211-213`).
- **Expected implementation:** Separate temporary errors (network, 5xx, expired address) from permanent ones (unreadable local data, 400 or 413 on the address request, 403 from S3 on two fresh addresses). After a permanent error set the photo to `FAILED`, quarantine its event and continue with the next ones. Offer "take the photo again" on the stop: it replaces the blob under the same event if the event was never sent.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/sync/blobSync.test.ts`, `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/screens/TaskProofForm.tsx`, `frontend/apps/driver/src/vi.ts`
- **Database migration:** IndexedDB: new value of `LocalBlobStatus`; no new index.
- **API contract:** No change.
- **Backward compatibility:** No server change. BR rules for required proof stay on the server.
- **Security:** None.
- **Failure scenarios:** S3 clock difference gives 403: request a new address before calling it permanent. A photo of a later event must not overtake an earlier event of the same stop (keep the order within one stop).
- **Unit tests:**
  - `TC-105-U1` `T-04`: permanent 403 and an unreadable blob; later events are sent
  - `TC-105-U2` Temporary errors never become permanent, whatever their number
  - `TC-105-U3` Retaking the photo sends the event once, with the new key
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-105-E1` S3 route answers 403 for one photo; the next stop still reaches the office
- **Acceptance criteria:**
  - `AC-105-1` Later stops reach the office although one photo failed
  - `AC-105-2` Driver and office both see which stop lacks its photo

### ENG-106 · Concurrency test helper; assignment and cancellation races

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G1 | IMP-017, AUD-08, AUD-13, AUD-14, TD-06, T-05, T-06 | None |

- **Business domain:** Dispatch, order
- **Problem:** Important races are unproven, and locks could be removed without any test failing.
- **Existing implementation:** No test uses two parallel transactions. The deep review reproduced both races in plain SQL.
- **Expected implementation:** Helper `ConcurrentTransactions` for `*IT` classes: two threads with explicit transactions, latches for a fixed order, short `lock_timeout`, a time limit, no `sleep`. Write `T-05` (two trips, same truck and overlapping time) and `T-06` (cancel the order while the trip is planned), each first as a test that documents the present result, marked with the task that will change it.
- **Affected modules:** tests only
- **Affected files:** `backend/src/test/java/vn/anlogistics/tms/IntegrationTestBase.java`, `backend/src/test/java/vn/anlogistics/tms/TripScenario.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripAssignmentIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Test code only.
- **Security:** None.
- **Failure scenarios:** Unstable tests: run each 20 times once in CI before merging.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-106-I1` `T-05` shows two open trips with the same truck before ENG-108
  - `TC-106-I2` `T-06` shows a cancelled order with a pending task before ENG-109, in both orders of events
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-106-1` 20 consecutive CI runs of the new tests give the same result
  - `AC-106-2` The helper is described in `docs/09-quy-chuan-phat-trien.md` with one example

### ENG-107 · Concurrency tests for closing, correction and duplicate batches

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G2 | IMP-017, AUD-08, T-07, T-08, TD-06, TD-11 | [ENG-106](#eng-106--concurrency-test-helper-assignment-and-cancellation-races) |

- **Business domain:** Settlement, execution
- **Problem:** The protections for closing and for duplicate events were only read, not proven.
- **Existing implementation:** `ClosePeriodUseCase` locks per company; `driver_events.id` is the primary key against duplicates.
- **Expected implementation:** Write `T-07` (approve a correction while the period closes, both orders) and `T-08` (the same batch twice in parallel). Correct behaviour that already exists becomes a permanent test; a defect becomes a note in the task that fixes it (ENG-401, ENG-403).
- **Affected modules:** tests only
- **Affected files:** `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/CorrectionIT.java`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverEventsBatchIT.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Test code only.
- **Security:** None.
- **Failure scenarios:** Listeners run after commit: wait for the outbox with the existing helper, not with a pause.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-107-I1` `T-07` in both orders: statement version and trip data agree, or a discrepancy exists once ENG-401 is merged
  - `TC-107-I2` `T-08`: every event has one row and one effect
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-107-1` Each test fails when the related lock or unique key is removed (shown once in the PR)

### ENG-108 · Lock truck, trailer and driver while assigning

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G1 | IMP-022, AUD-13, GAP-10, T-05 | [ENG-106](#eng-106--concurrency-test-helper-assignment-and-cancellation-races) |

- **Business domain:** Dispatch
- **Problem:** Two parallel assignments can both miss the overlap, so one truck gets two trips.
- **Existing implementation:** `AssignTripUseCase` locks only its own trip before the overlap check. The spec treats overlap as a warning (BR-09), but the warning must appear.
- **Expected implementation:** Add `TripStore.lockResources(companyId, ids)` with `pg_advisory_xact_lock` on a hash of company and resource, called with sorted IDs, after the trip lock and before `AssignmentCheck`. Use it in assign, edit, dispatch and transfer. Lock order everywhere: trip, then orders by ID, then resources by ID.
- **Affected modules:** dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UpdateTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TransferTripUseCase.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same results for users working one after the other.
- **Security:** None.
- **Failure scenarios:** Crossed resources of two trips; hash collision (only causes waiting); lock timeout must give a retryable error.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-108-I1` `T-05`: the second assignment gets `WARNINGS_NOT_ACKNOWLEDGED`
  - `TC-108-I2` Crossed case (trip 1 with truck A and driver B, trip 2 with the reverse) ends without a deadlock
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-108-1` Of two parallel overlapping assignments, exactly one succeeds without a warning

### ENG-109 · Lock orders while planning and check them again at dispatch

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G1 | IMP-024, AUD-14, T-06 | [ENG-106](#eng-106--concurrency-test-helper-assignment-and-cancellation-races) |

- **Business domain:** Order, dispatch
- **Problem:** An order cancelled during planning can stay on the trip, and the driver collects cancelled goods.
- **Existing implementation:** `TripPlanning.select` reads orders without a lock; the cancellation listener finds no task yet.
- **Expected implementation:** New operation in `OrderApi`, `lockForPlanning(companyId, orderIds)`: `select … for share` in ID order inside the caller's transaction (`Propagation.MANDATORY`), returning the present status. Use it in create, edit and return cargo. At dispatch check every pending task's order again and answer 409 with the order codes if one is cancelled.
- **Affected modules:** order, dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderFacade.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripDispatchIT.java`
- **Database migration:** None.
- **API contract:** Dispatch can answer 409 `INVALID_STATE_TRANSITION` with details per order (code exists).
- **Backward compatibility:** Internal interface grows; no contract change.
- **Security:** None.
- **Failure scenarios:** Order cancelled between planning and dispatch while the listener is delayed; two trips planned from the same orders.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-109-I1` `T-06` in both orders: no active task belongs to a cancelled order once listeners finish
  - `TC-109-I2` Dispatch with a cancelled order gives 409 and names it
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-109-1` The query "CANCELLED orders with an active task" returns 0 after all race tests

### ENG-110 · One component for recalculating billable facts, under a lock

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G2 | DR-09, DR-21 | [ENG-106](#eng-106--concurrency-test-helper-assignment-and-cancellation-races) |

- **Business domain:** Execution, settlement
- **Problem:** Two listeners recalculate the facts of a trip in parallel, take the same revision number, and settlement ignores the second result. Reproduced in SQL.
- **Existing implementation:** `TripDistanceListener.java:73-91` and `CorrectionAppliedListener.java:68-102` repeat the logic; the revision is `max + 1` without a lock. `saveBillableFactsIfNewer` accepts only a higher revision.
- **Expected implementation:** Extract `BillableFactsRecorder.record(companyId, tripId, sourceEventId, facts)`. It takes a transaction advisory lock for the trip first, then reads, calculates the revision, writes and publishes. Use it for completion, distance and correction. Keep the revision check in settlement.
- **Affected modules:** execution
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/TripDistanceListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/TripEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/BillableFactStore.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListenerTest.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** `BillableFactsRecorded` is unchanged.
- **Security:** None.
- **Failure scenarios:** Distance arrives before completion; correction and distance together; event delivered twice.
- **Unit tests:**
  - `TC-110-U1` The recorder produces increasing revisions and the same facts as before for the existing examples
- **Integration tests:**
  - `TC-110-I1` `DR09`: distance and correction in parallel; settlement holds both changes
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-110-1` The logic for revision numbers exists in one class only
  - `AC-110-2` Km in the open statement equals km in `execution` after every test

### ENG-111 · Nightly consistency check

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G1 | DR-01, DR-04, DR-09, AUD-13, AUD-14 | None |

- **Business domain:** Operations, all modules
- **Problem:** Delayed or lost updates between modules stay invisible until someone complains.
- **Existing implementation:** No job compares the modules. `reporting` may read other schemas through views.
- **Expected implementation:** Read-only views `reporting.v_check_*` and one job at night (after the business-day cutoff) with five checks: pending tasks on completed or cancelled trips; cancelled orders with an active task; unfinished orders on no open trip, not waiting and without an open work item; trips whose km differs between dispatch, execution and an open statement; open trips that share a truck or driver at the same time. Ignore rows younger than 15 minutes. Write the number per check to a metric and the IDs to the log.
- **Affected modules:** reporting
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/reporting/application`, `backend/src/main/java/vn/anlogistics/tms/reporting/infrastructure`, `backend/src/test/java/vn/anlogistics/tms/reporting/ReportingViewsIT.java`, `docs/03-co-so-du-lieu.md`, `docs/08-ha-tang-van-hanh.md`
- **Database migration:** New views only, with the grants used in `V202612121000__reporting_create_views.sql`. Additive.
- **API contract:** No change.
- **Backward compatibility:** Read-only.
- **Security:** Views contain no names or phone numbers; the log contains IDs only. The job is `@SystemOnly` with ShedLock.
- **Failure scenarios:** Long run time on large tables: limit to the last 60 days and set a statement timeout.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-111-I1` One prepared violation per check is found; clean data gives 0 for all five
  - `TC-111-I2` A violation younger than 15 minutes is ignored
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-111-1` All five counts are 0 on the data left behind by the end-to-end suite
  - `AC-111-2` The metrics are visible, and an alarm exists for a count above 0

### ENG-112 · Open a work item for each inconsistency

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G3 | DR-01, DR-04 | [ENG-111](#eng-111--nightly-consistency-check) |

- **Business domain:** Dispatch, operations
- **Problem:** A number in a metric does not tell the office which order to repair.
- **Existing implementation:** Only `dispatch` may write `dispatch.work_items`, and `reporting` publishes no event today.
- **Expected implementation:** New event `shared.events.reporting.ConsistencyIssueFound` (check code, entity type, entity ID, trip and order if known). `dispatch` opens one `DATA_ANOMALY` work item per check and entity, unless one is open. Update the module table in tab 1, because `reporting` becomes a publisher.
- **Affected modules:** reporting, dispatch, shared.events
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/events`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DataAnomalyListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `docs/01-kien-truc.md`, `docs/04-api-su-kien.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** New event. The `event_publication` format does not change.
- **Security:** No personal data in the event.
- **Failure scenarios:** The same issue every night: one open work item only.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-112-I1` Two runs over the same violation give one open work item; after closing it, a new run opens it again only if the violation remains
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-112-1` Every violation leads to exactly one open work item with a link to the order or trip

### ENG-113 · Put "start without accepting" into the trip state machine

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | DR-19 | None |

- **Business domain:** Dispatch
- **Problem:** The driver may start a dispatched trip that was never accepted, but the state machine does not know this transition. The rule lives in another class.
- **Existing implementation:** `Trip.apply` allows `Start` only from `ACCEPTED`. `StopMilestonePolicy.decideStart` allows `DISPATCHED` with an out-of-order flag.
- **Expected implementation:** Add `TripTransition.StartWithoutAccept` (from `DISPATCHED`, own trips) and call `Trip.apply` from the start path in both cases.
- **Affected modules:** dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/Trip.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/TripStateMachineTest.java`, `docs/02-nghiep-vu.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same behaviour.
- **Security:** None.
- **Failure scenarios:** None new.
- **Unit tests:**
  - `TC-113-U1` Full table of states and transitions, including the new one
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-113-1` Every status change of a trip goes through `Trip.apply`

### ENG-114 · One work item for two simultaneous SOS copies

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | DR-14 | [ENG-013](#eng-013--server-accept-sos-outside-an-open-shift), [ENG-106](#eng-106--concurrency-test-helper-assignment-and-cancellation-races) |

- **Business domain:** Safety
- **Problem:** The same SOS sent twice at the same moment can raise two alerts.
- **Existing implementation:** `IncidentEventHandler.java:101-136` publishes before the event row is inserted; the unique key then refuses only the row.
- **Expected implementation:** Move `publishEvent` into the `appliedAfterPersist` action, after the insert. Check that a refused insert publishes nothing.
- **Affected modules:** execution
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/IncidentEventHandlerTest.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same events, later in the same transaction.
- **Security:** None.
- **Failure scenarios:** Insert fails for another reason: the phone sends again.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-114-I1` The same SOS in two parallel requests gives one work item and one notification
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-114-1` Exactly one `SosRaised` exists per event ID

### ENG-115 · Record the real end of a shift

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G3 | DR-15 | None; decided: [DEC-19](00-overview.md#decisions-taken) |

- **Business domain:** Driver, reporting
- **Problem:** Shift hours are too long: the end is the server time, or the time of the idle job.
- **Existing implementation:** `ShiftEndedEventHandler.java:36` uses `ctx.serverTime()`. `AutoCloseIdleShiftsJob.java:43-50` uses the current time.
- **Expected implementation:** Manual end: device time, limited to between `last_activity_at` and server time. Idle end: `last_activity_at`; the closing moment stays in `updated_at` and the audit log.
- **Affected modules:** execution, reporting
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/ShiftEndedEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJob.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJobTest.java`, `backend/src/test/java/vn/anlogistics/tms/reporting/application/ShiftHoursReportAssemblyTest.java`, `docs/02-nghiep-vu.md`
- **Database migration:** None. Old rows stay as they are; say so in the report's help text.
- **API contract:** No change.
- **Backward compatibility:** Report values change from the release date on.
- **Security:** None.
- **Failure scenarios:** Phone clock far wrong: the limit applies. An event with an earlier device time arrives after the end.
- **Unit tests:**
  - `TC-115-U1` End offline at 20:00, sync at 23:00 gives 20:00; clock ahead gives server time
  - `TC-115-U2` Idle closing stores the last activity
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-115-1` The shift report for the examples in the spec shows the real hours

### ENG-116 · Keep a missing loading party empty

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G2 | DR-16 | None |

- **Business domain:** Execution, settlement
- **Problem:** If the driver gives no answer, the statement claims that the warehouse loaded the goods.
- **Existing implementation:** `BillableFactsCalculator.java:142` uses `WAREHOUSE` as the default.
- **Expected implementation:** Produce no `HANDLED_BY` fact when the value is missing, and set the flag that marks a missing fact. Show "not recorded" in the statement and its exports. Check how `ByOrderTemplate` and `ByStopTemplate` print an empty value.
- **Affected modules:** execution, settlement, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculator.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculatorTest.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementCells.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Closed versions do not change. Open lines change at their next recalculation.
- **Security:** None.
- **Failure scenarios:** An old line has the default: it can be corrected with the existing `HANDLED_BY` correction.
- **Unit tests:**
  - `TC-116-U1` Missing value gives no fact; each given value gives its fact
  - `TC-116-U2` Both templates print the text for a missing value
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-116-1` No statement shows a loading party that nobody entered

### ENG-117 · One tested source for issue types on phone and server

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | DR-21 | None |

- **Business domain:** Driver, execution
- **Problem:** Issue types and failure parties are written twice and can drift, which would cause refused events.
- **Existing implementation:** `execution/domain/StopIssuePolicy.java:15-17` and `frontend/apps/driver/src/trips/exceptionActions.ts`.
- **Expected implementation:** Put the allowed types per point type and the failure parties into one JSON file in `frontend/packages/domain/src`, like `waybill-fields.json`. The app imports it, and a backend unit test compares it with `StopIssuePolicy`.
- **Affected modules:** execution (test), domain package, driver app
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/StopIssuePolicyTest.java`, `frontend/apps/driver/src/trips/exceptionActions.ts`, `frontend/packages/domain/src/waybill-fields.json`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same values.
- **Security:** None.
- **Failure scenarios:** The backend build in the Docker image has no `frontend/` folder: run this test only where the repository is complete.
- **Unit tests:**
  - `TC-117-U1` Backend test compares both directions
  - `TC-117-U2` App test reads the lists from the file
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-117-1` Changing one side only makes CI fail

## Phase 2 · Core logistics workflows

### ENG-201 · Password screen in the driver app

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G1 | IMP-016, AUD-07, GAP-09 | None |

- **Business domain:** Driver, identity
- **Problem:** Drivers get a temporary password and cannot change it.
- **Existing implementation:** The server returns `mustChangePassword` and offers `POST /api/v1/me/password`. The driver app ignores the flag.
- **Expected implementation:** Show the screen right after login when the flag is set, before consent and trips, and offer it in the shift tab. It needs a connection; explain this when offline. After success refresh the cached session.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/vi.ts`, `frontend/apps/driver/src/App.test.tsx`, `docs/05-ung-dung-tai-xe.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Uses existing endpoints.
- **Security:** Do not store or log the password. Use the correct `autocomplete` values.
- **Failure scenarios:** Wrong present password; password refused by the policy; connection lost after success.
- **Unit tests:**
  - `TC-201-U1` Forced and voluntary path, wrong password, policy error, offline
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-201-E1` A new driver account logs in, changes the password and opens the first trip
- **Acceptance criteria:**
  - `AC-201-1` A driver with the flag cannot reach the trip list in the app before changing the password

### ENG-202 · Follow-up when a trip with goods on board is cancelled

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G1 | IMP-025, AUD-15, DR-04, GAP-11 | None; decided: [DEC-07](00-overview.md#decisions-taken) |

- **Business domain:** Dispatch
- **Problem:** After cancelling a running trip, orders that are already loaded stay `IN_TRANSIT` and appear on no list.
- **Existing implementation:** `CancelTripUseCase.java:80-101` keeps done tasks and cancels pending ones; no work item is opened. The waiting list shows only `UNASSIGNED` and `RESCHEDULED`.
- **Expected implementation:** As decided in DEC-07: if goods are on board, the first call answers 409 `WARNINGS_NOT_ACKNOWLEDGED` with the orders and the advice to use a transfer. If the user confirms, cancel and open one `STOP_ISSUE` work item per loaded order, usable by `ReturnCargo` or for a new trip. Reuse the function that decides what is on board (`CargoOnBoard`).
- **Affected modules:** dispatch, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `frontend/apps/admin/src/features/dispatch/TripDrawer.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CargoOnBoardTest.java`, `docs/02-nghiep-vu.md`
- **Database migration:** None.
- **API contract:** Optional request field `acknowledgedWarnings` on `POST /api/v1/trips/{id}/cancel`; new warning code `CARGO_ON_BOARD`.
- **Backward compatibility:** Additive. A client without the field gets 409 only when goods are on board.
- **Security:** Permission unchanged. The acknowledgement goes to the audit log.
- **Failure scenarios:** Goods delivered while the dialog is open: recalculate on the second call. `ReturnCargo.attach` needs a running trip, so for a cancelled trip the work item must lead to a new trip.
- **Unit tests:**
  - `TC-202-U1` On board: none, one of two orders, all, already returned
- **Integration tests:**
  - `TC-202-I1` Cancel before pickup (no warning) and after pickup (warning, then one work item per order)
- **End-to-end tests:**
  - `TC-202-E1` Cancel a loaded trip in the office and plan the order again
- **Acceptance criteria:**
  - `AC-202-1` Every loaded order of a cancelled trip has an open work item or an open trip

### ENG-203 · Goods not ready counts as a failed pickup

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G1 | DR-05 | None; decided: [DEC-08](00-overview.md#decisions-taken) |

- **Business domain:** Execution, order
- **Problem:** "Goods not ready" marks the pickup as done with an issue, so the system believes the goods are on the truck.
- **Existing implementation:** `StopIssuePolicy.java:15` lists `NOT_READY` beside `SHORT`. `StopIssueEventHandler.java:144-149` completes the task. `RescheduleOrderUseCase.java:100-105` offers no new pickup attempt.
- **Expected implementation:** Result `FAILED` for `NOT_READY` with failure party `CUSTOMER` by default. Release the later delivery tasks of that order as in ENG-011. Allow rescheduling of a failed pickup, with `attempt_no + 1`. Keep the fact of the vain journey for billing.
- **Affected modules:** execution, dispatch, order, driver app
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/StopIssueEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/RescheduleOrderUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/order/domain`, `frontend/apps/driver/src/trips/localEffects.ts`, `backend/src/test/java/vn/anlogistics/tms/execution/StopIssuesIT.java`, `backend/src/test/java/vn/anlogistics/tms/order/OrderApiIT.java`, `docs/02-nghiep-vu.md`
- **Database migration:** None expected; `attempt_no` exists for all points. Confirm that no CHECK limits it to deliveries.
- **API contract:** Reschedule accepts a failed pickup point. Additive.
- **Backward compatibility:** Old apps show the stop as done until the next pull; the server result wins.
- **Security:** None.
- **Failure scenarios:** Several orders at one stop, only one not ready. The order of events: delivery tasks already started offline.
- **Unit tests:**
  - `TC-203-U1` `NOT_READY` gives `FAILED`, all other pickup types stay as they are
  - `TC-203-U2` Order status after a failed pickup and after the second attempt
- **Integration tests:**
  - `TC-203-I1` Not ready, reschedule, second trip, delivery; one statement line with the vain journey
- **End-to-end tests:**
  - `TC-203-E1` The same flow through phone and office
- **Acceptance criteria:**
  - `AC-203-1` An order whose goods were not ready is never shown as being on a truck

### ENG-204 · Late cancellation of a partly delivered order

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G3 | DR-06 | None |

- **Business domain:** Dispatch
- **Problem:** If one of several deliveries is done, a late cancellation offers no return for the goods still on board.
- **Existing implementation:** `ReturnCargo.java:134-142` returns empty as soon as one delivery is done.
- **Expected implementation:** Return empty only when all deliveries of the order are done. If some are done, open the work item with unknown quantities, so the dispatcher enters them; do not guess.
- **Affected modules:** dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/ReturnCargoTest.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** More work items appear, none disappear.
- **Security:** None.
- **Failure scenarios:** Return order already exists: still nothing is offered.
- **Unit tests:**
  - `TC-204-U1` 0, 1 of 2 and 2 of 2 deliveries done, with and without an existing return order
- **Integration tests:**
  - `TC-204-I1` Cancel an order with one of two deliveries done; the work item can be resolved with a return order
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-204-1` Goods on board after a late cancellation always have a work item

### ENG-205 · Late cancellation after a trip transfer

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G3 | DR-07 | [ENG-204](#eng-204--late-cancellation-of-a-partly-delivered-order) |

- **Business domain:** Dispatch
- **Problem:** After a transfer the pickup is recorded on the first trip, so the system does not find the goods on the second one.
- **Existing implementation:** `TransferTripUseCase.java:105-181` moves open tasks; `ReturnCargo.cargoOf` looks at tasks of one trip only.
- **Expected implementation:** Look for the finished pickup along `transferred_from_trip_id`, with a limit of 10 steps. Attach the return order to the trip that runs now.
- **Affected modules:** dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripTransferIT.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** No change for trips without a transfer.
- **Security:** None.
- **Failure scenarios:** Two transfers in a row; transfer before the pickup.
- **Unit tests:**
  - `TC-205-U1` Chain of length 0, 1 and 2
- **Integration tests:**
  - `TC-205-I1` Pickup, transfer, cancel, return order on the second trip
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-205-1` A late cancellation after a transfer gives the same work item as without one

### ENG-206 · Fix the blank camera preview

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G1 | IMP-006, AUD-12, GAP-01 | None |

- **Business domain:** Driver, proof of delivery
- **Problem:** The preview is sometimes blank, so the driver cannot take the required photo.
- **Existing implementation:** `PhotoField.tsx:61-79` attaches the stream in one animation frame; if the video element is not mounted yet, it is never attached. The end-to-end test repeats the step to hide this.
- **Expected implementation:** Attach the stream in the `ref` callback or in an effect that depends on `live`. Enable capture after `loadedmetadata` and successful `play()`. If no frame arrives within 3 seconds, stop the tracks and switch to the file fallback. Stop tracks on close and unmount.
- **Affected modules:** driver app
- **Affected files:** `frontend/apps/driver/src/media/PhotoField.tsx`, `frontend/apps/driver/src/platform/camera.ts`, `frontend/apps/driver/src/media/photoCapture.test.ts`, `frontend/e2e/driver-trip-execution.spec.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same photos.
- **Security:** The camera must be off when the screen closes.
- **Failure scenarios:** Permission refused; camera used by another app; app in the background and back.
- **Unit tests:**
  - `TC-206-U1` Delayed mounting, no frame within the limit, unmount stops the tracks
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-206-E1` Remove the repeated attempt from the existing test and run it 20 times
- **Acceptance criteria:**
  - `AC-206-1` The end-to-end test passes 20 times without a repeated attempt

### ENG-207 · Trials on every phone model in use

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G1 | IMP-006, AUD-02, GAP-06, GAP-18, T-13 | [ENG-005](#eng-005--first-staging-environment-and-deployment), [ENG-103](#eng-103--driver-app-hand-over-failed-events-and-unblock-logout), [ENG-105](#eng-105--handle-photos-that-can-never-be-uploaded), [ENG-201](#eng-201--password-screen-in-the-driver-app), [ENG-206](#eng-206--fix-the-blank-camera-preview) |

- **Business domain:** Driver
- **Problem:** Behaviour on real phones is unknown.
- **Existing implementation:** Everything was tested in desktop browsers.
- **Expected implementation:** For each model: 20 photos in a row, push with the screen off, one hour in the background, flight mode for one route, low storage, a full shift for the battery, and an update of the app with a full queue. Record results in a table; open one task per defect.
- **Affected modules:** operations, driver app
- **Affected files:** `docs/runbooks/phat-hanh-app-tai-xe.md`, `docs/huong-dan`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** No code.
- **Security:** Use test accounts and test orders. No photos of real people.
- **Failure scenarios:** iOS removes stored data after long disuse: test after 7 days without opening the app.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-207-E1` The manual list above, signed by the tester
- **Acceptance criteria:**
  - `AC-207-1` Every model has a dated result for each line
  - `AC-207-2` No open P0 or P1 defect remains from the trials

### ENG-208 · Extract the point editor of the order form

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G3 | TD-02, IMP-041 | None |

- **Business domain:** Order
- **Problem:** The order form page has over 700 lines, which makes the map pin hard to add safely.
- **Existing implementation:** `OrderFormPage.tsx` contains the editing of points, goods and customer.
- **Expected implementation:** Move the point editor into its own component with the same form fields. No change in behaviour.
- **Affected modules:** admin
- **Affected files:** `frontend/apps/admin/src/features/orders/OrderFormPage.tsx`, `frontend/apps/admin/src/features/orders/orderForm.test.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same interface and same request body.
- **Security:** None.
- **Failure scenarios:** Focus and validation messages after adding or removing points.
- **Unit tests:**
  - `TC-208-U1` Existing tests stay unchanged; one component test for add, remove and move
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-208-E1` The existing order flow passes unchanged
- **Acceptance criteria:**
  - `AC-208-1` The PR moves code only, and the request body for the existing test cases is identical

### ENG-209 · Map pin for one-off addresses

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-21) | P2 | M | G3 | IMP-041, GAP-07 | [ENG-208](#eng-208--extract-the-point-editor-of-the-order-form); decision [DEC-21](00-overview.md#open-decisions) |

- **Business domain:** Order
- **Problem:** An address without a saved location has no exact position, so navigation and arrival checks do not work.
- **Existing implementation:** The order form offers catalogue locations or free text. The locations page has a map (`useMapLibre.ts`).
- **Expected implementation:** "Set on map" in the point editor: search with `GET /api/v1/geocode`, move the pin, store the coordinates in the point fields `lat` and `lng`, which the form model (`orderForm.ts:22-23`) and `ordering.order_points.geo` already have.
- **Affected modules:** admin
- **Affected files:** `frontend/apps/admin/src/features/orders/OrderFormPage.tsx`, `frontend/apps/admin/src/features/masterdata/useMapLibre.ts`, `frontend/apps/admin/src/features/orders/orderForm.ts`, `frontend/apps/admin/src/features/orders/vi.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Orders without a pin work as before.
- **Security:** Never use the public OpenStreetMap tile server. Do not log addresses or coordinates.
- **Failure scenarios:** Map or search not available: the form still saves.
- **Unit tests:**
  - `TC-209-U1` Coordinates survive saving and editing; form without the map service
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-209-E1` Create an order with a pin; the driver's navigation button uses it
- **Acceptance criteria:**
  - `AC-209-1` A dispatcher can set and correct a point for an address that is not in the catalogue

### ENG-210 · Import tool for customers, parties and locations

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-18) | P1 | M | G1 | IMP-044, GAP-25 | None; decision [DEC-18](00-overview.md#open-decisions) |

- **Business domain:** Master data
- **Problem:** The client's lists must be entered before the pilot, and typing them causes errors.
- **Existing implementation:** Only synthetic seed data exists in `ops/seed/`.
- **Expected implementation:** Command-line tool in a new folder `import` below `ops/` that reads the agreed CSV files and calls the public API with an office account. Trial mode first; report per line (created, exists, error). Stable matching by code, so that a repeated run creates nothing twice. Send an `Idempotency-Key` derived from file and line.
- **Affected modules:** operations
- **Affected files:** `ops/seed/README.md`, `ops/seed/run.sh`, `docs/runbooks`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Uses existing endpoints. No direct SQL.
- **Security:** Files contain personal data: keep them out of the repository and delete them after the import. The password comes from the environment.
- **Failure scenarios:** Duplicate lines, missing coordinates, wrong encoding, interruption in the middle.
- **Unit tests:**
  - `TC-210-U1` Parsing and matching rules
- **Integration tests:**
  - `TC-210-I1` Import twice into a test database: the second run creates nothing
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-210-1` The client checked and approved the imported lists in writing
  - `AC-210-2` Each line of the input appears in the report with a result

### ENG-211 · Import of trucks, drivers and recurring orders

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-18) | P1 | M | G1 | IMP-044, GAP-25 | [ENG-210](#eng-210--import-tool-for-customers-parties-and-locations); decision [DEC-18](00-overview.md#open-decisions) |

- **Business domain:** Fleet, order
- **Problem:** As ENG-210, for the fleet and the fixed routes.
- **Existing implementation:** Endpoints exist for vehicles, drivers, documents, accounts and recurring orders.
- **Expected implementation:** Extend the tool with three more file types. Drivers get an account with a temporary password that is printed once. Document expiry dates are required.
- **Affected modules:** operations
- **Affected files:** `ops/seed/README.md`, `docs/runbooks`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Uses existing endpoints.
- **Security:** Temporary passwords are shown once and never written to the report. Licence numbers are personal data.
- **Failure scenarios:** Driver without a phone number; plate already exists; recurring order for an unknown location.
- **Unit tests:**
  - `TC-211-U1` Parsing and matching rules
- **Integration tests:**
  - `TC-211-I1` All three file types, repeated run, wrong references
- **End-to-end tests:**
  - `TC-211-E1` After the import, one trip can be planned, dispatched and accepted
- **Acceptance criteria:**
  - `AC-211-1` 7 trucks and all drivers are ready for dispatch without manual entry

## Phase 3 · Dispatch and real-time

### ENG-301 · Ask for new warnings again at dispatch

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G1 | IMP-023, GAP-10 | None |

- **Business domain:** Dispatch
- **Problem:** A warning that appears after the assignment, such as a new leave day, is never shown.
- **Existing implementation:** `DispatchTripUseCase.java:81` calls `check.requireAssigned(trip)` and drops the returned warnings.
- **Expected implementation:** Compare the present warning codes with `TripStore.acknowledgedWarnings` of the last assignment. If there are new codes and the request does not contain them, answer 409 `WARNINGS_NOT_ACKNOWLEDGED`. Store the acknowledged codes with the `DISPATCHED` entry. Reuse the dialog of the assignment.
- **Affected modules:** dispatch, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `frontend/apps/admin/src/features/dispatch/TripDrawer.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripDispatchIT.java`
- **Database migration:** None.
- **API contract:** Optional field `acknowledgedWarnings` on `POST /api/v1/trips/{id}/dispatch`.
- **Backward compatibility:** Additive. An unchanged trip is dispatched without a question.
- **Security:** Same permission; the acknowledgement is audited.
- **Failure scenarios:** A warning disappears and another one appears between the two calls.
- **Unit tests:**
  - `TC-301-U1` New code, known code, no code
- **Integration tests:**
  - `TC-301-I1` `BR09`: leave added after the assignment gives one warning; the second call with the code succeeds
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-301-1` No trip is dispatched with a warning that nobody acknowledged

### ENG-302 · Alert for trips that are not accepted or not started

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G3 | DR-12 | None; decided: [DEC-10](00-overview.md#decisions-taken) |

- **Business domain:** Dispatch
- **Problem:** The office is told only when a trip is not opened, not when it is opened but not accepted, or accepted but not started.
- **Existing implementation:** `UnseenTripJob` and `WorkItemStore.java:138-145` cover `first_seen_at is null` only.
- **Expected implementation:** Two new settings in minutes before the planned start: `dispatch.not_accepted_alert_min` (default 60) and, after the planned start, `dispatch.not_started_alert_min` (default 15). A new job in the style of `UnseenTripJob` opens one work item per trip and type. Close the item automatically when the trip is accepted, started, recalled or cancelled.
- **Affected modules:** dispatch, settings
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UnseenTripJob.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `frontend/apps/admin/src/features/dispatch/workItemText.ts`, `docs/02-nghiep-vu.md`, `docs/dinh-chinh-dac-ta.md`
- **Database migration:** Extend the CHECK on `dispatch.work_items.type` with `TRIP_NOT_ACCEPTED` and `TRIP_NOT_STARTED` (drop and add the constraint in one migration; the table is small). Partial unique index on `(trip_id, type) where status <> 'CLOSED'` for these two types. The previous app version still works, because it writes only old values.
- **API contract:** Two new enum values for the work item type in the response. Release the admin app first or at the same time, and make it show unknown types by title.
- **Backward compatibility:** Additive in the database. Old screens must not fail on unknown types.
- **Security:** None.
- **Failure scenarios:** Trips without a planned start are ignored. Changing the plan moves the limit.
- **Unit tests:**
  - `TC-302-U1` Time limits just before, at and after; each state that stops the alert
- **Integration tests:**
  - `TC-302-I1` Job run twice gives one item; accepting closes it
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-302-1` A trip that is not accepted at the configured time has exactly one open work item

### ENG-303 · Alert for stops that will miss their time window

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | M | G4 | DR-12 | [ENG-302](#eng-302--alert-for-trips-that-are-not-accepted-or-not-started); decided: [DEC-10](00-overview.md#decisions-taken) |

- **Business domain:** Dispatch
- **Problem:** The office learns about a late delivery only when the customer calls.
- **Existing implementation:** Points have `window_from` and `window_to`; no job looks at them.
- **Expected implementation:** Simple rule without a route forecast: the end of the window is less than `dispatch.late_alert_min` (default 30) away, and the stop has no arrival. One work item per stop, closed on arrival. Copy the window to the stop task during planning if `dispatch` does not hold it yet, as ADR-22 requires.
- **Affected modules:** dispatch, settings
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UnseenTripJob.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `docs/02-nghiep-vu.md`
- **Database migration:** Work item type `STOP_LATE` as in ENG-302. Nullable column for the window on `dispatch.stop_tasks` if needed; no backfill, old trips give no alert.
- **API contract:** New work item type value.
- **Backward compatibility:** Additive.
- **Security:** None.
- **Failure scenarios:** Several orders with different windows at one stop: use the earliest end. Phone offline although the driver has arrived: the text must say "no arrival recorded".
- **Unit tests:**
  - `TC-303-U1` Windows across midnight, no window, several tasks
- **Integration tests:**
  - `TC-303-I1` One item per stop; arrival closes it
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-303-1` On past data of one pilot week the alert is useful in the dispatcher's judgement, otherwise it is switched off by setting

### ENG-304 · Tell the office when a driver with open trips is suspended

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G3 | DR-11 | None; decided: [DEC-09](00-overview.md#decisions-taken) |

- **Business domain:** Fleet, identity, dispatch
- **Problem:** A driver or an account can be disabled during a trip. The trip then has no working driver, and nobody is told.
- **Existing implementation:** `UpdateDriverUseCase.java:47-74` and `UpdateUserUseCase.java:153-155` change the state without an event.
- **Expected implementation:** Events `shared.events.fleet.DriverAvailabilityChanged` and `shared.events.identity.UserDisabled`, published only on a real change. `dispatch` opens one work item per open trip of that driver. The office can still save the change; show a warning in the form after saving.
- **Affected modules:** fleet, identity, dispatch, shared.events
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/fleet/application/UpdateDriverUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/UpdateUserUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/fleet`, `backend/src/main/java/vn/anlogistics/tms/shared/events/identity`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `docs/04-api-su-kien.md`
- **Database migration:** Work item type `DRIVER_UNAVAILABLE` as in ENG-302.
- **API contract:** New work item type value.
- **Backward compatibility:** Additive.
- **Security:** Events contain IDs only. Disabling an account must keep closing its sessions at once.
- **Failure scenarios:** Unsent events on the phone of the disabled driver: they stay on the phone; the work item text mentions it.
- **Unit tests:**
  - `TC-304-U1` Event only on change, not on every save
- **Integration tests:**
  - `TC-304-I1` Disable during a running trip gives one item; no open trip gives none
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-304-1` No open trip belongs to a disabled driver without an open work item

### ENG-305 · Resolve a sync conflict in favour of the driver

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | L | G3 | DR-13 | [ENG-104](#eng-104--office-screen-for-undelivered-driver-events), [ENG-109](#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) |

- **Business domain:** Dispatch, execution
- **Problem:** If the driver delivered goods whose stop the office changed meanwhile, the office can only close the note. The delivery is not recorded unless someone types it again.
- **Existing implementation:** `CloseWorkItemUseCase.java:36-51` closes with text. The event is stored with result `CONFLICT`. Later entry (`BackfillEventsUseCase`) can write results.
- **Expected implementation:** Two outcomes. `KEEP_OFFICE` closes the item as today. `ACCEPT_DRIVER` is allowed only if the task still exists on a trip or can be put back; it calls the later-entry path in `execution` with the original device time, proofs and `source=BACKFILL`, with a new event ID and a reference to the original event. Work in two PRs: the command in `execution`, then the closing of the work item in `dispatch`. Write a short design note first, because the event stays immutable and modules may not call back: the command starts in `execution` and `dispatch` closes the item through the existing event.
- **Affected modules:** execution, dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/BackfillEventsUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/SyncConflictListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CloseWorkItemUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/execution/BackfillIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- **Database migration:** Proposed: nullable column `execution.driver_events.origin_event_id`. The table is append-only, but adding a nullable column is allowed. The design note confirms it.
- **API contract:** `POST /api/v1/driver-events/{id}/accept` with permission `trip.backfill`; answers 409 when the office state does not allow it, with the reason.
- **Backward compatibility:** Additive. The present closing stays available.
- **Security:** Audit entry with both versions. Same company only.
- **Failure scenarios:** The order is on another trip now; the period is closed (`PERIOD_CLOSED`); proofs were deleted; two users decide at once.
- **Unit tests:**
  - `TC-305-U1` Which conflicts can be accepted, per event type and task state
- **Integration tests:**
  - `TC-305-I1` Office cancels a stop, driver delivers offline, office accepts: order completed, one statement line, one proof
  - `TC-305-I2` Second acceptance, closed period and moved order are refused
- **End-to-end tests:**
  - `TC-305-E1` Extend `frontend/e2e/cancel-while-offline.spec.ts` with acceptance
- **Acceptance criteria:**
  - `AC-305-1` A real delivery can be recorded from the conflict without typing it again
  - `AC-305-2` `driver_events` rows are never updated or deleted

### ENG-306 · Conflict dialog in the office

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G3 | DR-13 | [ENG-305](#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) |

- **Business domain:** Dispatch
- **Problem:** The dispatcher sees one line of text and cannot compare.
- **Existing implementation:** `WorkItemsPanel.tsx` shows title and a close button.
- **Expected implementation:** Dialog with "office plan" and "driver's record" side by side (time, stop, quantities, photos) and two buttons. If acceptance is not possible, show why and link to later entry.
- **Affected modules:** admin
- **Affected files:** `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx`, `frontend/apps/admin/src/features/dispatch/workItemText.ts`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `frontend/apps/admin/src/features/dispatch/dispatch.test.tsx`, `docs/huong-dan/dieu-phoi.md`
- **Database migration:** None.
- **API contract:** Uses the endpoints of ENG-305. A read endpoint for the event content can be shared with ENG-104.
- **Backward compatibility:** Interface only.
- **Security:** Photos through short-lived addresses as elsewhere.
- **Failure scenarios:** Conflict resolved by another user while the dialog is open.
- **Unit tests:**
  - `TC-306-U1` Both outcomes, not acceptable, already resolved
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-306-E1` Covered by the flow of ENG-305, done through the dialog
- **Acceptance criteria:**
  - `AC-306-1` The dispatcher resolves a conflict in the dialog without opening another page

### ENG-307 · Choose the GPS provider interface

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-14) | P1 | S | G2 | IMP-014, AUD-06, GAP-05 | None; decision [DEC-14](00-overview.md#open-decisions) |

- **Business domain:** Tracking
- **Problem:** The interface of the real tracking devices is unknown.
- **Existing implementation:** ADR-08 waits for a trial. `VehiclePositionProvider` and a simulated source exist.
- **Expected implementation:** Get the documentation and test credentials of the provider of the installed devices. Record the answers for a normal hour, no signal, unknown device and expired login. Remove real plates and positions from the samples. Write an ADR with limits, update interval, time zone and cost.
- **Affected modules:** documentation
- **Affected files:** `docs/adr/README.md`, `docs/06-tich-hop-ben-ngoai.md`, `backend/src/main/java/vn/anlogistics/tms/tracking/domain/VehiclePositionProvider.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Documentation only.
- **Security:** Credentials only in the parameter store.
- **Failure scenarios:** No interface offered: record the alternatives (file export, other device) and ask the owner.
- **Unit tests:** Not applicable, no code changes.
- **Integration tests:** Not applicable, no code changes.
- **End-to-end tests:** Not applicable, no code changes.
- **Acceptance criteria:**
  - `AC-307-1` An accepted ADR names the interface, and anonymised samples are in the test resources

### ENG-308 · Adapter for the real GPS provider

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-14) | P1 | M | G2 | IMP-014, AUD-06, GAP-05 | [ENG-307](#eng-307--choose-the-gps-provider-interface), [ENG-504](#eng-504--require-an-explicit-state-for-every-integration-in-production); decision [DEC-14](00-overview.md#open-decisions) |

- **Business domain:** Tracking
- **Problem:** Without real positions the map is empty and trip distance rests on the odometer only.
- **Existing implementation:** `tms.tracking.provider` knows `none` and `simulated`.
- **Expected implementation:** Implement `VehiclePositionProvider` behind `@ConditionalOnProperty`, with connect and total timeouts below half the polling interval, removal of duplicates by device and time, and counters for errors and age of data. `distanceKm` runs inside a listener: total timeout 2 seconds, then return empty, so that the own calculation is used.
- **Affected modules:** tracking
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/tracking/infrastructure/SimulatedPositionProvider.java`, `backend/src/main/java/vn/anlogistics/tms/tracking/domain/VehiclePositionProvider.java`, `backend/src/test/java/vn/anlogistics/tms/tracking/DeviceTrackingIT.java`, `backend/src/main/resources/application.yaml`, `infra/bin/render-env.sh`, `docs/06-tich-hop-ben-ngoai.md`
- **Database migration:** None expected; `tracking` tables hold provider data already.
- **API contract:** No change.
- **Backward compatibility:** `none` stays possible.
- **Security:** Do not log positions or credentials. Validate all values from outside.
- **Failure scenarios:** Empty, late, malformed, slow and doubled answers; time without zone; login expired during the day.
- **Unit tests:**
  - `TC-308-U1` Mapping of each recorded sample
- **Integration tests:**
  - `TC-308-I1` Contract tests against the samples through a local HTTP server, including a slow answer
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-308-1` All contract tests pass, and a slow provider never delays trip completion by more than 2 seconds

### ENG-309 · Compare GPS distance with the odometer for a week

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G2 | IMP-014, GAP-05 | [ENG-005](#eng-005--first-staging-environment-and-deployment), [ENG-308](#eng-308--adapter-for-the-real-gps-provider) |

- **Business domain:** Tracking, settlement
- **Problem:** Nobody knows how exact the measured distance is.
- **Existing implementation:** The setting `odometer.deviation_pct` has an assumed default of 15.
- **Expected implementation:** After one working week, list per trip: odometer km, provider km, own calculation. Explain each difference above 10%, and propose a value for the setting.
- **Affected modules:** operations
- **Affected files:** `docs/06-tich-hop-ben-ngoai.md`, `ops/perf/README.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Only a setting may change.
- **Security:** Only plates and km in the report, no routes.
- **Failure scenarios:** Trucks without signal for hours: mark them, do not leave them out.
- **Unit tests:** Not applicable, no code changes.
- **Integration tests:** Not applicable, no code changes.
- **End-to-end tests:** Not applicable, no code changes.
- **Acceptance criteria:**
  - `AC-309-1` The report covers all 7 trucks, and the client confirmed the setting

### ENG-310 · Show when the waiting list is cut off

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | DR-20 | None |

- **Business domain:** Dispatch
- **Problem:** The board shows at most 200 waiting orders and says nothing about the rest.
- **Existing implementation:** `DispatchBoardUseCase.java:69` has a fixed limit, oldest first.
- **Expected implementation:** Return `waitingTotal` and show "200 of N" with a link to the filtered order list.
- **Affected modules:** order, dispatch, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchBoardUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `frontend/apps/admin/src/features/dispatch/DispatchBoardPage.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/DispatchBoardIT.java`
- **Database migration:** None.
- **API contract:** New response field `waitingTotal`.
- **Backward compatibility:** Additive.
- **Security:** None.
- **Failure scenarios:** Count and list read at slightly different moments: acceptable.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-310-I1` 201 waiting orders give 200 rows and the total 201
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-310-1` The dispatcher can see that more orders exist

### ENG-311 · Move fixed targets and the 750 kg limit to settings

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | DR-20 | None |

- **Business domain:** Reporting, fleet
- **Problem:** Business values are fixed in the code, against the project rule.
- **Existing implementation:** `ReportReader.java:24-28` holds four targets. `LicenseClassMatcher.java:23` holds the 750 kg default.
- **Expected implementation:** Four setting keys `kpi.target_*` with the present values as defaults. The 750 kg value is a legal limit: move it to the licence rule table with its source, after ENG-512.
- **Affected modules:** reporting, fleet, settings
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/reporting/application/ReportReader.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `backend/src/main/java/vn/anlogistics/tms/fleet/domain/LicenseClassMatcher.java`, `docs/dinh-chinh-dac-ta.md`
- **Database migration:** Repeatable migration for the licence rules only if ENG-512 confirms the value.
- **API contract:** No change.
- **Backward compatibility:** Same values by default.
- **Security:** None.
- **Failure scenarios:** Setting outside 0 to 100.
- **Unit tests:**
  - `TC-311-U1` Report uses the setting; matcher uses the rule value
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-311-1` No percentage or weight limit stays in these two classes

## Phase 4 · Settlement and financial consistency

### ENG-401 · Record data that arrives after a period was closed

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G2 | IMP-012, AUD-05, DR-03, GAP-08, TD-11 | None |

- **Business domain:** Settlement
- **Problem:** Changes for a closed period are dropped with one log line. A redelivery finished after closing is lost for billing in this way.
- **Existing implementation:** `SettlementLineMaterializer.java:71-83` returns early when the period is closed.
- **Expected implementation:** At that place, build the new line in memory, compare it with the stored one, and if it differs insert one row into `settlement.period_discrepancies`: period, order, source event ID and type, changed fields (old, new), `detected_at`, `status` (`OPEN`, `RESOLVED`, `IGNORED`), `resolved_by`, `resolved_at`, `note`, `version`. Unique on `(period_id, order_id, source_event_id)`. The line itself stays unchanged (Đ-43g).
- **Affected modules:** settlement
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/OrderLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/TripLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/FactsListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/StatementLineIT.java`, `docs/03-co-so-du-lieu.md`, `docs/02-nghiep-vu.md`
- **Database migration:** New table `settlement.period_discrepancies` with an index on `(company_id, status, detected_at)`. Additive.
- **API contract:** No change.
- **Backward compatibility:** The previous version simply does not write the table.
- **Security:** Changed fields contain no contact data; `StatementLineData` has none, confirm in review.
- **Failure scenarios:** Listeners must pass the source event; a duplicate event creates no second row; an event without a real difference creates none.
- **Unit tests:**
  - `TC-401-U1` Difference calculation: km, times, quantity, new trip
- **Integration tests:**
  - `TC-401-I1` Correction applied right after closing gives exactly one row, also when delivered twice
  - `TC-401-I2` `DR03`: failed delivery, closing, redelivery done: one row that names the new trip
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-401-1` No event for a closed period disappears without a row or a proof that nothing changed
  - `AC-401-2` Closed versions keep their checksum in all tests

### ENG-402 · List, notify and resolve discrepancies

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G2 | IMP-012, AUD-05, GAP-08 | [ENG-401](#eng-401--record-data-that-arrives-after-a-period-was-closed) |

- **Business domain:** Settlement
- **Problem:** The accountant must see late changes and decide about them.
- **Existing implementation:** No screen shows them. `SettlementNotificationListener` informs about reopening requests only.
- **Expected implementation:** List and resolve operations. Publish `PeriodDiscrepancyDetected`; notify users with `period.close` once per period and day. Reopening a period sets its open rows to `RESOLVED` when the line is rebuilt. "Ignore" needs a note. Show a count on the settlement page.
- **Affected modules:** settlement, notification, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `backend/src/main/java/vn/anlogistics/tms/shared/events/settlement`, `backend/src/main/java/vn/anlogistics/tms/notification/application/SettlementNotificationListener.java`, `frontend/apps/admin/src/features/settlement/SettlementPage.tsx`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `docs/04-api-su-kien.md`
- **Database migration:** None beyond ENG-401.
- **API contract:** `GET /api/v1/settlement/discrepancies?status=&periodId=` (`statement.read`) and `POST /api/v1/settlement/discrepancies/{id}/ignore` (`statement.manage`).
- **Backward compatibility:** Additive.
- **Security:** Company scope in SQL; audit entry for "ignore".
- **Failure scenarios:** Period reopened while a user ignores a row: 409.
- **Unit tests:**
  - `TC-402-U1` Component test for list, empty list and ignore
- **Integration tests:**
  - `TC-402-I1` Notification once per day; reopening resolves; permission matrix
- **End-to-end tests:**
  - `TC-402-E1` Extend `frontend/e2e/settlement.spec.ts`: close, correct, see the discrepancy, reopen
- **Acceptance criteria:**
  - `AC-402-1` The accountant sees a late change at the latest one minute after it happened

### ENG-403 · Track pending corrections in settlement; allow rejection after closing

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G2 | IMP-011, DR-08, AUD-05 | None; decided: [DEC-04](00-overview.md#decisions-taken) |

- **Business domain:** Settlement, dispatch
- **Problem:** Settlement does not know about pending corrections, and after closing they can neither be approved nor rejected.
- **Existing implementation:** `CorrectionRequested` and `CorrectionApplied` exist; no event tells about a rejection. `CorrectionPolicy.assertCanDecide` (`CorrectionPolicy.java:89-100`) blocks both decisions in a locked period.
- **Expected implementation:** New event `CorrectionRejected`. Table `settlement.pending_corrections` (`correction_id` as key, `company_id`, `trip_id`, `field`, `requested_at`, `state`), maintained from the three events in any order. Split the policy: approval stays blocked in a closed period, rejection is allowed.
- **Affected modules:** dispatch, settlement, shared.events
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RejectCorrectionUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/dispatch`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/FactsListener.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/CorrectionIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- **Database migration:** New table `settlement.pending_corrections`. No backfill from another module's table: before the pilot there is no data; afterwards publish the open ones once from `dispatch`.
- **API contract:** `POST /api/v1/corrections/{id}/reject` succeeds in a closed period, where it answered 422 before.
- **Backward compatibility:** Additive.
- **Security:** The requester still cannot decide on their own correction.
- **Failure scenarios:** `CorrectionApplied` arrives before `CorrectionRequested`: a final state must not be overwritten.
- **Unit tests:**
  - `TC-403-U1` Policy table: approve and reject, open and closed period, own and other request
- **Integration tests:**
  - `TC-403-I1` Any order of the three events ends in the right state
  - `TC-403-I2` Reject after closing works; approve gives `PERIOD_CLOSED`
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-403-1` No correction can stay pending for ever

### ENG-404 · Readiness report for a period

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G2 | IMP-011, AUD-05, GAP-08 | [ENG-402](#eng-402--list-notify-and-resolve-discrepancies), [ENG-403](#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing); decided: [DEC-04](00-overview.md#decisions-taken) |

- **Business domain:** Settlement
- **Problem:** The accountant cannot see what is unfinished in a period.
- **Existing implementation:** `ClosePeriodUseCase` checks version and state only.
- **Expected implementation:** Domain class `PeriodReadiness` with a list of findings: code, severity (`BLOCKER`, `WARNING`), count, example orders. Findings in this task: settlement events not yet processed (blocker; count unfinished publications for settlement listeners through a small service in `shared`), pending corrections, open discrepancies, lines without a completed trip snapshot, missing paperwork, missing loading party, period end in the future. Read endpoint for the page.
- **Affected modules:** settlement, shared
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/domain/SettlementPeriodPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/SettlementPeriodDomainTest.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- **Database migration:** None.
- **API contract:** `GET /api/v1/settlement/periods/{id}/readiness`, permission `statement.read`.
- **Backward compatibility:** Additive.
- **Security:** Company scope; codes and order codes only.
- **Failure scenarios:** Events arrive all the time in a busy hour: count only publications older than 30 seconds or failed ones.
- **Unit tests:**
  - `TC-404-U1` One test per finding, plus a clean period
- **Integration tests:**
  - `TC-404-I1` Report for a prepared period with each finding; permission matrix
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-404-1` A clean period gives an empty list
  - `AC-404-2` Each finding names at least one order that the user can open

### ENG-405 · Closing requires acknowledgement of the findings

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G2 | IMP-011, AUD-05, GAP-08 | [ENG-404](#eng-404--readiness-report-for-a-period); decided: [DEC-04](00-overview.md#decisions-taken) |

- **Business domain:** Settlement
- **Problem:** Closing succeeds silently although work is unfinished.
- **Existing implementation:** `ClosePeriodBody` contains only `version`.
- **Expected implementation:** Calculate the readiness inside the closing transaction, after `lockCompany`. Blockers give 422. Warnings that are not in `acknowledgedWarnings` give 409 `WARNINGS_NOT_ACKNOWLEDGED`, as in the assignment. Store the acknowledged codes and counts in the audit entry.
- **Affected modules:** settlement
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`, `docs/02-nghiep-vu.md`
- **Database migration:** None.
- **API contract:** Optional field `acknowledgedWarnings` on `POST /api/v1/settlement/periods/{id}/close`; new answers 409 and 422.
- **Backward compatibility:** Release together with ENG-406, otherwise the old screen shows an error it cannot resolve.
- **Security:** Permission `period.close` unchanged.
- **Failure scenarios:** A new finding appears between report and closing: 409 again with the new list.
- **Unit tests:**
  - `TC-405-U1` Blocker, unacknowledged warning, acknowledged warning, new warning
- **Integration tests:**
  - `TC-405-I1` Closing with a pending correction gives 409 and lists it; with acknowledgement it succeeds and the audit log shows it
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-405-1` No period with findings closes without a recorded acknowledgement

### ENG-406 · Closing dialog in the office

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G2 | IMP-011, GAP-08 | [ENG-404](#eng-404--readiness-report-for-a-period); decided: [DEC-04](00-overview.md#decisions-taken) |

- **Business domain:** Settlement
- **Problem:** The accountant needs the findings on the screen, with links.
- **Existing implementation:** `PeriodDialogs.tsx` asks for a simple confirmation.
- **Expected implementation:** Load the readiness when the dialog opens. Show blockers and warnings in two groups with links to the orders. One checkbox per warning. Send the acknowledged codes, and reload the list after a 409.
- **Affected modules:** admin
- **Affected files:** `frontend/apps/admin/src/features/settlement/PeriodDialogs.tsx`, `frontend/apps/admin/src/features/settlement/settlement.test.tsx`, `frontend/apps/admin/src/features/settlement/vi.ts`, `docs/huong-dan/ke-toan.md`
- **Database migration:** None.
- **API contract:** Uses ENG-404 and ENG-405.
- **Backward compatibility:** Works with a server that has no readiness endpoint (404) as before.
- **Security:** None.
- **Failure scenarios:** The list changes while the dialog is open.
- **Unit tests:**
  - `TC-406-U1` Clean period, warnings, blockers, 409 after sending
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-406-E1` Extend `frontend/e2e/settlement.spec.ts`: close with a warning and see the version
- **Acceptance criteria:**
  - `AC-406-1` A clean period closes with the same number of clicks as today

### ENG-407 · Readiness: unfinished redeliveries and data anomalies

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G2 | DR-03, DR-18, IMP-011 | [ENG-404](#eng-404--readiness-report-for-a-period); decided: [DEC-05](00-overview.md#decisions-taken) |

- **Business domain:** Settlement
- **Problem:** An order in this period can have a new delivery attempt under way, and some times come from a phone with a wrong clock. Both should be known before closing.
- **Existing implementation:** Settlement does not follow the order status after `OrderCompleted`. `DataAnomalyDetected` goes to `dispatch` only.
- **Expected implementation:** Keep `current_status` and `current_status_at` per order from `OrderStatusChanged` (newer event wins), and anomaly codes per trip from `DataAnomalyDetected`. Two more findings: orders with a line in this period whose present status is not final; lines whose trip has anomalies.
- **Affected modules:** settlement
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/OrderLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/order/OrderStatusChanged.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/execution/DataAnomalyDetected.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/StatementLineIT.java`, `docs/04-api-su-kien.md`
- **Database migration:** Two nullable columns on `settlement.order_snapshots`, and `anomaly_codes text[] not null default '{}'` on `settlement.trip_snapshots`. Additive.
- **API contract:** No change.
- **Backward compatibility:** Rows from before the release have no status and give no finding.
- **Security:** Store codes, never the detail text, because it may contain coordinates.
- **Failure scenarios:** Events out of order; anomaly of a trip that is not known yet.
- **Unit tests:**
  - `TC-407-U1` Newer and older status events; final and other statuses
- **Integration tests:**
  - `TC-407-I1` Failed delivery, rescheduled, period not closed yet: the finding names the order
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-407-1` A period with a redelivery under way cannot be closed without acknowledgement

### ENG-408 · Supplementary line for work finished after closing

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | L | G3 | DR-03, IMP-012 | [ENG-402](#eng-402--list-notify-and-resolve-discrepancies), [ENG-407](#eng-407--readiness-unfinished-redeliveries-and-data-anomalies); decided: [DEC-05](00-overview.md#decisions-taken) |

- **Business domain:** Settlement
- **Problem:** A later redelivery has to be billed somewhere. One order can have only one line today.
- **Existing implementation:** `unique (company_id, order_id)` on `settlement.statement_lines`.
- **Expected implementation:** As decided in DEC-05: add `line_kind` (`MAIN`, `SUPPLEMENT`) and `supplement_no`; the accountant creates the supplement from a discrepancy, and it goes to the next open period with only the new work. Update both templates, exports and the comparison of versions.
- **Affected modules:** settlement, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByOrderTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByStopTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/VersionDiff.java`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `docs/03-co-so-du-lieu.md`
- **Database migration:** Two steps. Release 1: add the columns with defaults and the new unique index `(company_id, order_id, supplement_no)`; keep the old constraint. Release 2: remove the old constraint and allow supplements. The old version must never run with supplements present.
- **API contract:** `POST /api/v1/settlement/discrepancies/{id}/supplement` (`statement.manage`); new response fields `lineKind` and `supplementNo`.
- **Backward compatibility:** `upsertLine` uses `on conflict (company_id, order_id)`: change it in release 1.
- **Security:** Audit entry; the main line stays unchanged.
- **Failure scenarios:** Paid twice: the supplement must contain only trips that are not in the closed version. Reopening the first period afterwards must not include the supplement again.
- **Unit tests:**
  - `TC-408-U1` Split of work between main line and supplement; two supplements
- **Integration tests:**
  - `TC-408-I1` `DR03` complete: closed, redelivered, supplement in the next period, both totals right
- **End-to-end tests:**
  - `TC-408-E1` The same flow in the office
- **Acceptance criteria:**
  - `AC-408-1` No trip or waiting time appears in two closed statements

### ENG-409 · Measure corrections from the original value

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G2 | IMP-026, AUD-16, GAP-22 | None; decided: [DEC-06](00-overview.md#decisions-taken) |

- **Business domain:** Dispatch, settlement
- **Problem:** Several small corrections can change km or waiting time by any amount without approval.
- **Existing implementation:** `RequestCorrectionUseCase` compares with the present value only.
- **Expected implementation:** Base value: the value before the first correction of the same trip, stop and field since the last approved one. Take it from `dispatch.corrections`. Pass it to `CorrectionPolicy` as a separate argument, and show base and total deviation in the dialog.
- **Affected modules:** dispatch, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RequestCorrectionUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `frontend/apps/admin/src/features/corrections/CorrectionDialog.tsx`, `docs/02-nghiep-vu.md`
- **Database migration:** None; the index `ix_corrections_trip` covers the query.
- **API contract:** No change.
- **Backward compatibility:** Stricter rule from the release on.
- **Security:** Closes a way around the approval.
- **Failure scenarios:** Two corrections in parallel: the trip lock already orders them; prove it. Base value empty.
- **Unit tests:**
  - `TC-409-U1` `BR22`: two edits of 9% each, the second needs approval; after an approval the base is new; change back to the base needs none
- **Integration tests:**
  - `TC-409-I1` Two parallel edits; the second one sees the first
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-409-1` The unapproved total change of a field never exceeds `edit.approval_threshold_pct`

### ENG-410 · Approval when a corrected time changes the business date

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G2 | DR-10 | [ENG-409](#eng-409--measure-corrections-from-the-original-value); decided: [DEC-06](00-overview.md#decisions-taken) |

- **Business domain:** Dispatch, settlement
- **Problem:** One person can move an order into another period by changing its delivery time.
- **Existing implementation:** `CorrectionPolicy.java:180-182` gives every field except two a deviation of zero.
- **Expected implementation:** For `DONE_AT` and `ARRIVED_AT` compare the business date (cutoff `business_day.cutoff_time`, Vietnam time) before and after. A different date needs approval, whatever the percentage. Update BR-22 first.
- **Affected modules:** dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `docs/02-nghiep-vu.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Stricter rule from the release on.
- **Security:** Separation of duties is improved.
- **Failure scenarios:** 03:59 and 04:00; change of the cutoff setting between two edits.
- **Unit tests:**
  - `TC-410-U1` `BR22`: same date applies at once; 1 December to 30 November needs approval; both sides of the cutoff
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-410-1` No order changes its period through a correction without a second person

### ENG-411 · Find every completed trip on the correction page

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G2 | IMP-032, AUD-22, GAP-22 | None |

- **Business domain:** Settlement
- **Problem:** Trips without a planned start, mostly outsourced ones, are missing on the correction page.
- **Existing implementation:** The date filter in `TripStore` (line 171) uses `planned_start_at`, which can be empty. `CorrectionsPage.tsx:138-145` always sends a date.
- **Expected implementation:** Filter by `coalesce(planned_start_at, started_at, created_at)`. Add a search by trip code to the page. Sort by the same expression.
- **Affected modules:** dispatch, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`, `frontend/apps/admin/src/features/corrections/CorrectionsPage.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/OutsourcedTripIT.java`
- **Database migration:** Only if the query plan of ENG-601 asks for it: an index on the expression.
- **API contract:** No change.
- **Backward compatibility:** The same endpoint returns more rows for a date. Check the other users of the filter (board, trip list).
- **Security:** None.
- **Failure scenarios:** Trip over midnight.
- **Unit tests:**
  - `TC-411-U1` Component test for the search
- **Integration tests:**
  - `TC-411-I1` Outsourced trip without a planned start appears on the day it started
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-411-1` Every completed trip of an open period can be found on the page

### ENG-412 · Say that trip km is shared between orders

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G2 | DR-17 | None |

- **Business domain:** Settlement
- **Problem:** Each order line shows the km of the whole trip. A reader may add them up.
- **Existing implementation:** `StatementLineAssembler.java:162-172` copies the trip km to every line.
- **Expected implementation:** Rename the column to "Km chuyến (chung)" in the page, Excel and PDF, and add the number of orders on the trip. Do not divide km until DEC-13 gives a rule.
- **Affected modules:** settlement, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementCells.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementPdfWriter.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/StatementTemplateTest.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Closed versions keep their data; only the heading of new exports changes.
- **Security:** None.
- **Failure scenarios:** Customer template with fixed headings: confirm with the accountant.
- **Unit tests:**
  - `TC-412-U1` Two orders on one trip: same km, number of orders 2
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-412-1` No total row adds shared km

### ENG-413 · Warn when a billing setting changes in an open period

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | DR-22 | None |

- **Business domain:** Settings, settlement
- **Problem:** A change of the cutoff or of a threshold affects open periods without anyone noticing.
- **Existing implementation:** Settings have no start date; the audit log records the change.
- **Expected implementation:** Mark the keys that affect billing in `SettingKey` (`business_day.cutoff_time`, period defaults, approval threshold, odometer deviation). The settings page shows "affects all open periods" and asks for a confirmation. No start dates in this phase.
- **Affected modules:** settings, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `frontend/apps/admin/src/features/platform/settingsAudit.test.tsx`, `docs/02-nghiep-vu.md`
- **Database migration:** None.
- **API contract:** New response field `affectsBilling` in the settings list.
- **Backward compatibility:** Additive.
- **Security:** None.
- **Failure scenarios:** None new.
- **Unit tests:**
  - `TC-413-U1` The warning appears for marked keys only
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-413-1` Every key used by `settlement` or by the billable facts is marked

### ENG-414 · Billable rules on the contract

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-13) | P2 | M | G3 | IMP-040, GAP-12, AUD-09 | None; decision [DEC-13](00-overview.md#open-decisions) |

- **Business domain:** Master data
- **Problem:** Free waiting time and similar rules are applied by hand.
- **Existing implementation:** `masterdata.contracts` has period and template fields only.
- **Expected implementation:** Optional values confirmed by the client, for example free waiting minutes per stop, rounding step, late-cancellation rule, and a fee code for vain journeys. Validation in the domain, form fields, audit.
- **Affected modules:** masterdata, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/masterdata/application/UpdateContractUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/masterdata/MasterdataApi.java`, `frontend/apps/admin/src/features/masterdata/ContractsPage.tsx`, `docs/02-nghiep-vu.md`, `docs/03-co-so-du-lieu.md`
- **Database migration:** Nullable columns on `masterdata.contracts` with CHECK constraints. Additive.
- **API contract:** New optional fields on contract requests and responses.
- **Backward compatibility:** Empty means "no rule": the statement shows raw values as today.
- **Security:** Permission `contract.write` unchanged.
- **Failure scenarios:** Rule changed in the middle of a period: ENG-415 stores the rule with the line.
- **Unit tests:**
  - `TC-414-U1` Limits and combinations; empty rule
- **Integration tests:**
  - `TC-414-I1` Save, read, permission matrix, version conflict
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-414-1` Every confirmed rule from DEC-13 can be stored without free text

### ENG-415 · Raw and billable quantities in the statement

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-13) | P2 | M | G3 | IMP-040, GAP-12 | [ENG-116](#eng-116--keep-a-missing-loading-party-empty), [ENG-414](#eng-414--billable-rules-on-the-contract); decision [DEC-13](00-overview.md#open-decisions) |

- **Business domain:** Settlement
- **Problem:** The accountant calculates billable time from raw time by hand.
- **Existing implementation:** Lines hold raw facts.
- **Expected implementation:** Pure domain function from raw fact and rule to billable quantity. Store the raw value, the billable value and the rule in the line data, so that closed versions explain themselves. Show both in the page and exports.
- **Affected modules:** settlement, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineData.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/StatementLineAssemblerTest.java`
- **Database migration:** None; the data is JSON. New fields are optional, so old versions can still be read.
- **API contract:** New optional response fields.
- **Backward compatibility:** The checksum of old versions must not change: they are read as stored.
- **Security:** None.
- **Failure scenarios:** Missing raw value gives an empty billable value, never 0.
- **Unit tests:**
  - `TC-415-U1` Waiting just below, at and above the limit; several stops; rounding step
- **Integration tests:**
  - `TC-415-I1` Contract change in an open period rebuilds the lines at the next event; closed ones stay
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-415-1` For one past period the client's own calculation gives the same quantities

### ENG-416 · Price lists with validity dates (only if approved)

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-12) | P2 | L | G4 | IMP-019, AUD-09, GAP-03 | [ENG-414](#eng-414--billable-rules-on-the-contract); decision [DEC-12](00-overview.md#open-decisions) |

- **Business domain:** Finance
- **Problem:** Amounts are calculated outside the system.
- **Existing implementation:** Pricing was shelved by the owner on 2026-12-14. No price table exists.
- **Expected implementation:** `BLOCKED`: outside the first release (DEC-12). Start only when the client asks for pricing in writing. Then write the spec and an ADR first (price types, currency, rounding), split this task into table and rules, API, and screen, and only then write code. Price lists belong to a contract, have validity dates without overlap, and cannot be changed after use, only replaced.
- **Affected modules:** masterdata, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/masterdata/application`, `backend/src/main/java/vn/anlogistics/tms/masterdata/domain`, `frontend/apps/admin/src/features/masterdata/ContractsPage.tsx`, `docs/02-nghiep-vu.md`, `docs/adr/README.md`
- **Database migration:** New tables in `masterdata`; amounts as `numeric`, exclusion constraint against overlap.
- **API contract:** New endpoints under `/api/v1/contracts/{id}/price-lists`.
- **Backward compatibility:** Additive.
- **Security:** New permission for prices needed: the permission table, the matrix tests and the default roles change.
- **Failure scenarios:** Gap between two lists; list changed after a closing.
- **Unit tests:**
  - `TC-416-U1` Validity and overlap; rounding rule
- **Integration tests:**
  - `TC-416-I1` Constraint, permission matrix
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-416-1` The price lists of two real contracts can be entered completely

### ENG-417 · Calculate amounts when closing (only if approved)

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-12) | P2 | L | G4 | IMP-019, GAP-03 | [ENG-405](#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-415](#eng-415--raw-and-billable-quantities-in-the-statement), [ENG-416](#eng-416--price-lists-with-validity-dates-only-if-approved); decision [DEC-12](00-overview.md#open-decisions) |

- **Business domain:** Finance
- **Problem:** As ENG-416.
- **Existing implementation:** The statement version holds quantities only.
- **Expected implementation:** `BLOCKED`: outside the first release (DEC-12). Pure calculation from line and price list to amount, with rule and price list ID stored in the version. Preview before closing. A missing price is a blocker in the readiness report. Split preview and closing into two PRs.
- **Affected modules:** settlement, masterdata
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/domain`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain`
- **Database migration:** None for versions (JSON); possibly a total column for lists.
- **API contract:** New optional fields for amounts.
- **Backward compatibility:** Old versions show no amount, not 0.
- **Security:** Amounts visible only with the new permission.
- **Failure scenarios:** Rounding of lines against the total; negative supplement.
- **Unit tests:**
  - `TC-417-U1` Example calculations from real contracts; jqwik properties for totals and rounding
- **Integration tests:**
  - `TC-417-I1` A price change after closing does not alter the closed version
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-417-1` One past period is reproduced to the exact amount

### ENG-418 · Manual price adjustments with approval (only if approved)

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-12) | P2 | M | G4 | IMP-019, GAP-03 | [ENG-417](#eng-417--calculate-amounts-when-closing-only-if-approved); decision [DEC-12](00-overview.md#open-decisions) |

- **Business domain:** Finance
- **Problem:** Discounts and special cases need a record with a reason and a second person.
- **Existing implementation:** Nothing exists.
- **Expected implementation:** `BLOCKED`: outside the first release (DEC-12). Adjustment lines with amount, reason code, requester and approver, following the pattern of corrections (BR-22) and reopening (BR-25).
- **Affected modules:** settlement, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`
- **Database migration:** New table `settlement.statement_adjustments`, never deleted.
- **API contract:** New endpoints below the period.
- **Backward compatibility:** Additive.
- **Security:** The requester cannot approve their own adjustment.
- **Failure scenarios:** Approval after closing is refused.
- **Unit tests:**
  - `TC-418-U1` Policy table for requester, approver and state
- **Integration tests:**
  - `TC-418-I1` Two parallel approvals; closed period
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-418-1` Every difference between calculated and final amount has a reason and two names

### ENG-419 · Export for Misa AMIS

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-17) | P2 | M | G4 | IMP-039, GAP-04 | [ENG-405](#eng-405--closing-requires-acknowledgement-of-the-findings); decision [DEC-17](00-overview.md#open-decisions) |

- **Business domain:** Finance
- **Problem:** Statements are typed again into the accounting product.
- **Existing implementation:** Excel and PDF exports exist.
- **Expected implementation:** `BLOCKED` until the client's import template is received. One more export format, created from a closed version only. Without ENG-417 it contains quantities; amounts follow later.
- **Affected modules:** settlement, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/ExportStatementUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `frontend/apps/admin/src/features/settlement/ExportBar.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`
- **Database migration:** None.
- **API contract:** New value for the `format` parameter.
- **Backward compatibility:** Additive.
- **Security:** Permission `statement.export`. Write names as text cells, so that a value starting with `=` is never read as a formula.
- **Failure scenarios:** Customer code missing in the accounting product.
- **Unit tests:**
  - `TC-419-U1` Comparison with a reference file
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:**
  - `TC-419-E1` Trial import by the accountant
- **Acceptance criteria:**
  - `AC-419-1` The accounting product imports the file without manual changes

## Phase 5 · Security and operational reliability

### ENG-501 · Enforce the password change on the server

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G1 | IMP-015, AUD-07, GAP-09, T-10 | [ENG-201](#eng-201--password-screen-in-the-driver-app) |

- **Business domain:** Identity
- **Problem:** A user with a temporary password can use the whole API; the flag is only a hint for the screen.
- **Existing implementation:** `LoginUseCase` returns the flag. No server check reads it later.
- **Expected implementation:** Check the flag for each logged-in request in one place (filter or interceptor beside the session check in `SecurityConfig`), with the value from the database, not from Redis. Allowed while the flag is set: `GET /me`, `POST /me/password`, logout, `POST /driver/events:batch`, `POST /driver/uploads` and the endpoint of ENG-102, so that recorded work and SOS are never lost. Other requests get 403 with the new code `PASSWORD_CHANGE_REQUIRED`. Both apps lead the user to the password page on that code.
- **Affected modules:** identity, shared (error code), admin, driver app
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/SecurityConfig.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/ChangeOwnPasswordUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/ErrorCode.java`, `backend/src/test/java/vn/anlogistics/tms/AuthFlowIT.java`, `frontend/packages/domain/src/errors.ts`, `docs/04-api-su-kien.md`, `docs/07-bao-mat.md`
- **Database migration:** None.
- **API contract:** New error code `PASSWORD_CHANGE_REQUIRED` (403) in tab 4 and in the domain package.
- **Backward compatibility:** Drivers with an old app would be locked out. Release after ENG-201 is on all phones, and raise `driver.min_app_version`.
- **Security:** Closes AUD-07. Changing the password must end the other sessions of the user, as today.
- **Failure scenarios:** One extra query per request: read it together with the session check. Load-test accounts must not have the flag.
- **Unit tests:**
  - `TC-501-U1` List of allowed paths
- **Integration tests:**
  - `TC-501-I1` `T-10` for all 5 roles: business endpoint 403, allowed ones work, everything works right after the change without a new login
- **End-to-end tests:**
  - `TC-501-E1` New office user: login, forced page, then the board
- **Acceptance criteria:**
  - `AC-501-1` A user with the flag cannot read any order, trip or statement through the API

### ENG-502 · Same login answer time for unknown and known accounts

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G1 | IMP-029, AUD-19 | None |

- **Business domain:** Identity
- **Problem:** The answer is faster for unknown, inactive or locked accounts, so an attacker can find valid phone numbers.
- **Existing implementation:** `LoginUseCase.java:94-107` leaves before the hash is calculated.
- **Expected implementation:** Keep one fixed dummy hash with the same parameters, and call `passwordEncoder.matches` on every path, including a wrong phone format.
- **Affected modules:** identity
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/LoginUseCaseTest.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same answers.
- **Security:** Slightly more load for wrong logins; the rate limiter runs first.
- **Failure scenarios:** Password `null` or very long: limit the length before hashing.
- **Unit tests:**
  - `TC-502-U1` The encoder is called exactly once on each of the five paths
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-502-1` Every refused login runs one hash calculation

### ENG-503 · Count failed logins per source before locking the account

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G4 | IMP-029, AUD-19 | None |

- **Business domain:** Identity
- **Problem:** Anyone who knows a phone number can lock that user out with a few wrong attempts, also at night during a trip.
- **Existing implementation:** `failed_login_count` counts for the account, whatever the source. `LoginRateLimiter` counts per address.
- **Expected implementation:** First count per account and address in the existing `shared.rate_limit_buckets` and block only that pair. Lock the whole account at a much higher number. Notify administrators when an account is locked. New limits go to the configuration beside the existing ones.
- **Affected modules:** identity, notification
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/LoginRateLimiter.java`, `backend/src/test/java/vn/anlogistics/tms/AuthFlowIT.java`, `docs/07-bao-mat.md`
- **Database migration:** None; the bucket table is generic.
- **API contract:** No change.
- **Backward compatibility:** Same error answers.
- **Security:** Many drivers may share one mobile operator address: limits per pair, not per address only.
- **Failure scenarios:** Address changes during attempts; attack from many addresses reaches the account limit.
- **Unit tests:**
  - `TC-503-U1` Limits for pair and account
- **Integration tests:**
  - `TC-503-I1` 5 wrong attempts from one address; login from another address works
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-503-1` Wrong attempts from one address do not stop the user from logging in elsewhere

### ENG-504 · Require an explicit state for every integration in production

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | S | G1 | IMP-013, AUD-06, GAP-06, GAP-13, TD-03 | [ENG-001](#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) |

- **Business domain:** Platform
- **Problem:** Push, email, tracking and geocoding are off by default, and nobody notices.
- **Existing implementation:** `application.yaml` uses `none`. `render-env.sh` writes optional parameters only if they exist and does not know `TMS_TRACKING_PROVIDER`.
- **Expected implementation:** In `prod`, `FakeAdapterGuard` requires `TMS_PUSH_SENDER`, `TMS_MAIL_SENDER`, `TMS_TRACKING_PROVIDER` and `TMS_GEOCODING_PROVIDER` to be written; `none` is allowed. To notice a missing value, remove the default in the `aws` profile. Add the tracking parameter to the script, and the parameters to Terraform with their value.
- **Affected modules:** shared, infrastructure
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`, `backend/src/main/resources/application-aws.yaml`, `infra/bin/render-env.sh`, `infra/tests/render-env.test.sh`, `backend/src/test/java/vn/anlogistics/tms/shared/FakeAdapterGuardTest.java`, `docs/runbooks/aws-first-apply.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Deployment fails until the four parameters exist: put this into the runbook, and release it before production is created.
- **Security:** The error names the key, never a value of a secret.
- **Failure scenarios:** `webpush` without a key pair must fail at startup too.
- **Unit tests:**
  - `TC-504-U1` Each missing value, `none`, fake value, real value
- **Integration tests:**
  - `TC-504-I1` The test of ENG-002 with and without the four values
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-504-1` A production server does not start while the state of an integration is unknown

### ENG-505 · Show the state of integrations to administrators

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | S | G3 | IMP-013, AUD-06 | [ENG-504](#eng-504--require-an-explicit-state-for-every-integration-in-production) |

- **Business domain:** Platform
- **Problem:** An administrator cannot see that push or email is switched off.
- **Existing implementation:** The settings page shows business settings only.
- **Expected implementation:** Read endpoint with name, state (`OFF`, `ON`) and time of the last success and last error, taken from existing counters or tables where they exist. Card on the settings page. Print the states in the smoke test.
- **Affected modules:** settings or notification (owner of the endpoint), admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/settings/application`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `frontend/apps/admin/src/features/platform/vi.ts`, `infra/bin/smoke.sh`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`
- **Database migration:** None.
- **API contract:** `GET /api/v1/integrations`, permission `settings.manage`.
- **Backward compatibility:** Additive.
- **Security:** No keys, addresses or error texts from providers.
- **Failure scenarios:** `settings` may not call other modules: take the state from the configuration (`Environment`) through `shared`.
- **Unit tests:**
  - `TC-505-U1` Mapping of configuration to state; no secret in the answer
- **Integration tests:**
  - `TC-505-I1` Permission matrix
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-505-1` An administrator sees within the application that push is off

### ENG-506 · Replay events that used up their retries

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G3 | IMP-028, AUD-18, GAP-21 | None |

- **Business domain:** Platform
- **Problem:** After ten attempts an event stays failed for ever. Only SQL can help.
- **Existing implementation:** `EventRepublisher` counts exhausted events in the metric `tms.events.exhausted`.
- **Expected implementation:** List operation: listener, event type, number of attempts, age; without content. Replay operation for one publication ID: puts it back into the retry path and writes an audit entry. Check in the library how a single failed publication is resubmitted (`FailedEventPublications` with a filter by ID).
- **Affected modules:** shared or audit (web), admin optional
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java`, `backend/src/test/java/vn/anlogistics/tms/shared/EventOutboxIT.java`, `docs/runbooks/deploy.md`, `docs/04-api-su-kien.md`
- **Database migration:** None.
- **API contract:** `GET /api/v1/system/failed-events` and `POST /api/v1/system/failed-events/{id}/replay`, permission `settings.manage`.
- **Backward compatibility:** Additive.
- **Security:** Event content can hold business data: never return it. Replay is audited.
- **Failure scenarios:** The event fails again; replayed twice; class of the event no longer exists.
- **Unit tests:**
  - `TC-506-U1` Filter by ID and attempts
- **Integration tests:**
  - `TC-506-I1` Listener fails until the cause is removed, then the replay succeeds; replay twice has one effect; other roles get 403
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-506-1` The runbook describes the whole procedure without a database console

### ENG-507 · Run migrations in a separate job

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G3 | IMP-030, AUD-20, TD-07 | [ENG-006](#eng-006--alarm-delivery-and-rollback-rehearsal) |

- **Business domain:** Infrastructure
- **Problem:** The running app holds the password of the database owner.
- **Existing implementation:** `application-aws.yaml` gives Flyway the owner account; `render-env.sh:82` writes the password for the app container.
- **Expected implementation:** Service `migrate` in the compose file: same image, own settings file, runs once and ends. `deploy.sh` runs it before the app starts and stops on failure. The app starts with Flyway off and compares the schema version, read-only.
- **Affected modules:** infrastructure, configuration
- **Affected files:** `infra/compose.yaml`, `infra/bin/deploy.sh`, `infra/bin/render-env.sh`, `backend/src/main/resources/application-aws.yaml`, `infra/tests/deploy.test.sh`, `infra/tests/compose.test.sh`, `docs/runbooks/deploy.md`
- **Database migration:** Same files, different place of execution.
- **API contract:** No change.
- **Backward compatibility:** Local development and CI keep running migrations in the app.
- **Security:** The owner password is in the file of the job only.
- **Failure scenarios:** Failed migration: the old version keeps running. `R__` files and repeated start.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-507-I1` Failed migration in the script test; the app refuses to start on a schema that is too old
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-507-1` The environment of the app container has no owner password

### ENG-508 · Backup copy outside the account

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-15) | P2 | M | G3 | IMP-031, AUD-21 | [ENG-007](#eng-007--restore-drill-on-staging); decision [DEC-15](00-overview.md#open-decisions) |

- **Business domain:** Infrastructure
- **Problem:** One stolen or closed account loses the data and all backups.
- **Existing implementation:** Backups are in one bucket in the same account.
- **Expected implementation:** After the cost decision, replicate the backup bucket to a second account, or use object lock in a bucket that the server role cannot change. Repeat the restore drill from the copy.
- **Affected modules:** infrastructure
- **Affected files:** `infra/terraform/modules/tms-env/s3.tf`, `infra/tests/terraform-check.sh`, `docs/runbooks/restore.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Additive.
- **Security:** Encryption key must be usable from the copy; location according to ENG-512.
- **Failure scenarios:** Replication stops silently: alarm on its age.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-508-I1` Terraform test with mock providers; restore from the copy
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-508-1` A person with full rights on the server cannot delete the copy

### ENG-509 · Store session identifiers as hashes

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | M | G4 | IMP-038, AUD-28, TD-19 | None |

- **Business domain:** Identity
- **Problem:** `identity.user_sessions` holds session identifiers in clear text, which can leak through a backup.
- **Existing implementation:** The primary key is `session_primary_id`.
- **Expected implementation:** First check whether the stored value (primary ID of Spring Session) is enough to use a session, or whether the cookie carries another value (`NEEDS_VERIFICATION`). If it is not usable, write this into tab 7 and close the task as `NOT_NEEDED`. If it is, store SHA-256 in three releases: add a column and write both, read the hash, remove the clear value.
- **Affected modules:** identity
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/UserSessionStore.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/UserSessionCleanupIT.java`, `docs/07-bao-mat.md`
- **Database migration:** Only if needed: nullable column with a unique index, then change of the key, then removal, each in its own release.
- **API contract:** No change.
- **Backward compatibility:** Sessions stay valid through each step.
- **Security:** Reduces the effect of a leaked backup.
- **Failure scenarios:** Closing a session needs the real ID: look it up through the session store by user.
- **Unit tests:**
  - `TC-509-U1` Hash function
- **Integration tests:**
  - `TC-509-I1` Close one and all sessions in each step
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-509-1` Either a written proof that the value is harmless, or no usable value in the table

### ENG-510 · Release idempotency keys after a crash

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | IMP-033, AUD-23, TD-18 | None |

- **Business domain:** Platform
- **Problem:** If the server stops during a request, the key stays taken for the full retention time and the user gets 409.
- **Existing implementation:** `IdempotencyStore.claim` returns `Conflict` while `response_status` is empty.
- **Expected implementation:** Treat a claim without an answer that is older than 5 minutes as expired: take it over with one conditional UPDATE. The limit must be longer than the longest request.
- **Affected modules:** shared
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/application/IdempotencyStore.java`, `backend/src/test/java/vn/anlogistics/tms/shared/application/IdempotencyStoreIT.java`
- **Database migration:** None; `created_at` exists.
- **API contract:** No change.
- **Backward compatibility:** Same contract.
- **Security:** None.
- **Failure scenarios:** The first request was finished, but the answer was not stored: the repeated request can create a second object. Unique codes protect most objects; name the rest in the PR.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-510-I1` Old claim is taken over once by two parallel requests; young claim gives 409
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-510-1` A retry succeeds at most 5 minutes after a crash

### ENG-511 · Limit the request size at the proxy

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | IMP-033, AUD-23 | None |

- **Business domain:** Platform
- **Problem:** Request bodies have no limit at the proxy.
- **Existing implementation:** `infra/Caddyfile` sets no `request_body` limit.
- **Expected implementation:** Measure the largest valid batch (50 events) and the largest order. Set `request_body max_size` for `/api/*` to about ten times that, for example 2 MB. Photos go directly to S3 and are not affected.
- **Affected modules:** infrastructure
- **Affected files:** `infra/Caddyfile`, `infra/tests/caddy.test.sh`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Valid requests are far below the limit.
- **Security:** Protects memory of the small server.
- **Failure scenarios:** The phone must treat 413 as `REFUSED` (ENG-008), so that it splits the batch.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-511-I1` Script test: body above the limit gives 413, largest valid batch passes
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-511-1` An oversized body never reaches the app

### ENG-512 · Legal review of licence rules, waybill, retention and hosting

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-16) | P1 | M | G1 | IMP-020, AUD-10, GAP-19 | None; decision [DEC-16](00-overview.md#open-decisions) |

- **Business domain:** Business, compliance
- **Problem:** Rules that decide who may drive, and the printed waybill, are not confirmed by a professional.
- **Existing implementation:** `R__fleet_license_class_rules.sql`, `frontend/packages/domain/src/waybill-fields.json` and the privacy text hold assumptions.
- **Expected implementation:** Give the adviser the rule table, a sample waybill, the retention periods and the description of the hosting place. Enter corrections with source and effective date. Change tests to the confirmed table. Claude or another agent gives no legal opinion.
- **Affected modules:** fleet, documents, documentation
- **Affected files:** `backend/src/main/resources/db/migration/R__fleet_license_class_rules.sql`, `docs/02-nghiep-vu.md`, `docs/phap-ly/chinh-sach-quyen-rieng-tu.html`, `backend/src/test/java/vn/anlogistics/tms/fleet/domain/LicenseClassMatcherTest.java`
- **Database migration:** Change of the repeatable migration, if the table changes.
- **API contract:** No change.
- **Backward compatibility:** Stricter rules can make present assignments ineligible: list the drivers concerned before the release.
- **Security:** Personal data and location of storage are part of the review.
- **Failure scenarios:** No answer before the pilot: the owner accepts the risk in writing.
- **Unit tests:**
  - `TC-512-U1` Eligibility tests for each confirmed row
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-512-1` A dated written answer exists for each of the four topics

### ENG-513 · Office screen for the company's licence data

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G2 | IMP-020, GAP-19 | [ENG-512](#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) |

- **Business domain:** Platform, documents
- **Problem:** The transport licence number on the waybill can only be entered with SQL.
- **Existing implementation:** `shared.companies` has `transport_license_no`, which `JdbcCompanyProfiles` reads. No use case writes it.
- **Expected implementation:** Use case in `settings` to read and change the company profile, with a form on the settings page. The waybill keeps reading `CompanyProfiles`.
- **Affected modules:** settings, shared, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/CompanyProfiles.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/JdbcCompanyProfiles.java`, `backend/src/main/java/vn/anlogistics/tms/settings/application`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `docs/04-api-su-kien.md`
- **Database migration:** Check the rights of `tms_app` on `shared.companies`; add a grant for UPDATE if it is missing.
- **API contract:** Read and update of `/api/v1/company-profile`, permission `settings.manage`, with `version`.
- **Backward compatibility:** Additive.
- **Security:** Audit entry.
- **Failure scenarios:** Empty number: the waybill shows an empty field as today.
- **Unit tests:**
  - `TC-513-U1` Validation
- **Integration tests:**
  - `TC-513-I1` Save, conflict, permission matrix, waybill shows the value
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-513-1` The waybill shows the number entered on the screen

### ENG-514 · Bring the guidance in line with the code

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P3 | S | G1 | IMP-035, AUD-26, TD-14 | None |

- **Business domain:** Documentation
- **Problem:** `CLAUDE.md` said that some built features do not exist, so agents work on wrong facts. The part about phases P18 to P26 is still not checked.
- **Existing implementation:** Corrected on 2026-12-22 in the working tree, not yet merged: errata range up to Đ-59, tracking page `/t/{code}`, photo retention per customer, and the references to the removed phase plans. Still open: the section "Current state" dates from 2026-12-14, and a runbook and an end-to-end test point to removed files.
- **Expected implementation:** Merge the corrections. Check the rest of "Current state" against the code, mainly the work of phases P18 to P26. Remove the two references to `docs/plan/`. Add "`CLAUDE.md` still true?" to "Done means" in `CLAUDE.md`.
- **Affected modules:** documentation
- **Affected files:** `CLAUDE.md`, `docs/runbooks/phat-hanh-app-tai-xe.md`, `frontend/e2e/driver-trip-execution.spec.ts`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Documentation only.
- **Security:** None.
- **Failure scenarios:** None.
- **Unit tests:** Not applicable, no code changes.
- **Integration tests:** Not applicable, no code changes.
- **End-to-end tests:** Not applicable, no code changes.
- **Acceptance criteria:**
  - `AC-514-1` Each statement about unbuilt features was checked against the code, with the class or migration named in the PR

### ENG-515 · Pilot beside the present process

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | L | G3 | IMP-045, AUD-02, AUD-09 | [ENG-003](#eng-003--upload-and-export-check-after-every-deployment), [ENG-006](#eng-006--alarm-delivery-and-rollback-rehearsal), [ENG-007](#eng-007--restore-drill-on-staging), [ENG-010](#eng-010--server-isolate-failures-per-driver-event), [ENG-011](#eng-011--return-skipped-stops-to-planning-when-a-trip-completes), [ENG-014](#eng-014--driver-app-sos-button-always-available-with-an-honest-result), [ENG-015](#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal), [ENG-111](#eng-111--nightly-consistency-check), [ENG-207](#eng-207--trials-on-every-phone-model-in-use), [ENG-211](#eng-211--import-of-trucks-drivers-and-recurring-orders), [ENG-405](#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-406](#eng-406--closing-dialog-in-the-office), [ENG-501](#eng-501--enforce-the-password-change-on-the-server), [ENG-504](#eng-504--require-an-explicit-state-for-every-integration-in-production), [ENG-512](#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting), [ENG-601](#eng-601--load-test-and-query-plans-with-one-year-of-data); decided: [DEC-12](00-overview.md#decisions-taken) |

- **Business domain:** Business
- **Problem:** Only real use can show that the statements are right.
- **Existing implementation:** The present process works with paper and spreadsheets.
- **Expected implementation:** The pilot starts when gate G1 is passed. ENG-405 and ENG-406 are needed only before its first closing (gate G2). Start with two trucks for one week, then all. Keep the present statement for at least one full period. Once a week review refused events, conflicts, discrepancies and the five consistency counts. Compare both statements line by line.
- **Affected modules:** operations
- **Affected files:** `docs/runbooks/deploy.md`, `docs/huong-dan/README.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** The present process stays the valid one until acceptance.
- **Security:** Consent of the drivers is recorded in the app before location is used.
- **Failure scenarios:** Stop rule: any lost delivery proof or lost SOS stops the pilot until the cause is fixed.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:**
  - `TC-515-E1` One full period in real use
- **Acceptance criteria:**
  - `AC-515-1` Every difference between the two statements is explained
  - `AC-515-2` No P0 or P1 defect is open, and the client accepts in writing

## Phase 6 · Performance and scalability

### ENG-601 · Load test and query plans with one year of data

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P1 | M | G1 | IMP-005, AUD-02, T-12 | [ENG-005](#eng-005--first-staging-environment-and-deployment) |

- **Business domain:** Operations
- **Problem:** Capacity of the small server and slow queries are unknown.
- **Existing implementation:** `ops/perf/k6/tms-load.js`, `ops/perf/explain.sql` and `ops/seed/seed-year.sql` exist but were never run on a real stack.
- **Expected implementation:** Load one year of data on staging. Run expected use, then the peak in which all phones connect again at once with full queues. Record memory per container, connections, response times and plans. Open one task per query that misses the target.
- **Affected modules:** operations
- **Affected files:** `ops/perf/k6/tms-load.js`, `ops/perf/explain.sql`, `ops/seed/seed-year.sql`, `docs/runbooks/kiem-thu-tai.md`, `docs/runbooks/hieu-nang-truy-van.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Staging only; clean up with `seed-year-clean.sql`.
- **Security:** Synthetic data only.
- **Failure scenarios:** Backup runs during the test; disk nearly full.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-601-I1` k6 scenario with limits taken from the NFR list in the spec
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-601-1` A dated report shows each NFR as met or not, with a task for each miss
  - `AC-601-2` No container reaches its memory limit during the peak

### ENG-602 · Time limits for storage calls and an explicit connection pool

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P2 | S | G1 | IMP-027, AUD-17, T-15 | None |

- **Business domain:** Platform
- **Problem:** A slow S3 can hold all database connections, and nothing limits the wait.
- **Existing implementation:** `StorageConfig` builds the clients without timeouts. The pool size is the framework default.
- **Expected implementation:** Connection timeout 2 seconds, total time per call 10 seconds, 2 attempts. Set the pool size and the wait for a connection in the configuration, with the reason in a comment. Map storage timeouts to the temporary errors of ENG-010.
- **Affected modules:** shared, configuration
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`, `backend/src/main/resources/application.yaml`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverUploadsIT.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same behaviour with a healthy S3.
- **Security:** None.
- **Failure scenarios:** Large PDF or Excel files to S3 need a longer limit than HEAD requests: set limits per operation.
- **Unit tests:**
  - `TC-602-U1` Configuration values reach the client
- **Integration tests:**
  - `TC-602-I1` `T-15`: storage with 15 seconds delay: the call fails within the limit, other requests continue
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-602-1` No storage call lasts longer than its limit

### ENG-603 · Verify photos before opening the transaction

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P2 | M | G4 | IMP-027, AUD-17, TD-08 | [ENG-010](#eng-010--server-isolate-failures-per-driver-event), [ENG-601](#eng-601--load-test-and-query-plans-with-one-year-of-data), [ENG-602](#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) |

- **Business domain:** Execution
- **Problem:** Each photo is downloaded from S3 while a database connection is held.
- **Existing implementation:** `ProofObjectVerifier.verify` calls `headObject` and `getObject` inside the transaction of the event.
- **Expected implementation:** Before the transaction of an event, verify the keys from its payload and pass the results through `DriverEventContext`. The handler uses the result and calls no storage. Do this only if the report of ENG-601 shows waiting connections; otherwise close it as `NOT_NEEDED`, with the numbers.
- **Affected modules:** execution
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/ProofCollector.java`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ProofObjectVerifier.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/DriverEventContext.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/BackfillEventsUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/execution/TaskCompletedIT.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same reason codes for refused proofs.
- **Security:** Keys of other companies are refused before any storage call.
- **Failure scenarios:** Object deleted between check and commit: the same small window as today. A duplicate event must not download photos again.
- **Unit tests:**
  - `TC-603-U1` No storage call inside the transaction (test double that checks `TransactionSynchronizationManager`)
- **Integration tests:**
  - `TC-603-I1` Existing proof tests stay unchanged
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-603-1` No storage request happens while a connection is held in the driver event path

### ENG-604 · Split the largest backend classes

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | M | G4 | IMP-034, AUD-25, TD-01 | [ENG-108](#eng-108--lock-truck-trailer-and-driver-while-assigning), [ENG-109](#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) |

- **Business domain:** Dispatch, order
- **Problem:** `TripStore` has over 1,200 lines, which makes reviews slow and errors likely.
- **Existing implementation:** One class holds trips, stops, tasks, assignments and overlap queries.
- **Expected implementation:** Move code only, one table group per PR: stops and tasks, assignments, then `OrderStore`. Do it just before the next change in the same place, never as a large project.
- **Affected modules:** dispatch, order
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** No change in behaviour.
- **Security:** None.
- **Failure scenarios:** Conflicts with open branches: agree on the moment.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-604-I1` All existing tests stay unchanged and pass
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-604-1` The diff contains moved code and new constructors only
  - `AC-604-2` Each new class has one stated purpose

### ENG-605 · Split the largest admin pages

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | M | G4 | IMP-034, AUD-25, TD-02 | [ENG-606](#eng-606--coverage-threshold-for-sync-and-form-code) |

- **Business domain:** Fleet, admin
- **Problem:** `VehiclesPage.tsx` and `DriversPage.tsx` have over 700 lines each.
- **Existing implementation:** Table, dialogs and forms are in one file.
- **Expected implementation:** Move dialogs into their own files, one page per PR, just before the next change there.
- **Affected modules:** admin
- **Affected files:** `frontend/apps/admin/src/features/fleet/VehiclesPage.tsx`, `frontend/apps/admin/src/features/fleet/DriversPage.tsx`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same interface.
- **Security:** None.
- **Failure scenarios:** State shared between table and dialog.
- **Unit tests:**
  - `TC-605-U1` Existing tests unchanged; one component test per moved dialog
- **Integration tests:** None; the server does not change.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-605-1` No page file has more than 400 lines after its PR

### ENG-606 · Coverage threshold for sync and form code

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| IN_REVIEW | P3 | S | G1 | IMP-036, AUD-27, TD-12, TD-13 | None |

- **Business domain:** Frontend
- **Problem:** Coverage of the most critical client code can fall unnoticed.
- **Existing implementation:** `pnpm verify` runs tests without coverage.
- **Expected implementation:** Measure first. Set the present value as threshold for `apps/driver/src/sync`, `db` and `trips`, and for form logic in the admin app. Print the size of each PR in CI as information.
- **Affected modules:** frontend, CI
- **Affected files:** `frontend/apps/driver/vite.config.ts`, `frontend/apps/admin/vite.config.ts`, `.github/workflows/pr.yml`, `docs/09-quy-chuan-phat-trien.md`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Build only.
- **Security:** The coverage tool is a new development dependency: give the reason in the PR and respect the minimum package age.
- **Failure scenarios:** Unstable numbers between machines: measure on CI.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-606-I1` Removing one sync test makes CI fail
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-606-1` The coverage value is visible in every PR, and a fall below the threshold fails the job

### ENG-607 · Measure the first load and split routes if needed

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| TODO | P3 | S | G4 | IMP-036, AUD-27, TD-17 | None |

- **Business domain:** Frontend
- **Problem:** All admin pages are in the first load; the size is not known.
- **Existing implementation:** `frontend/apps/admin/src/router.tsx:1-34` imports every page directly.
- **Expected implementation:** Print the compressed size of the first load for both apps in CI. If the admin app is above the limit chosen by the owner, load map, reports and settlement on demand.
- **Affected modules:** admin, CI
- **Affected files:** `frontend/apps/admin/src/router.tsx`, `frontend/apps/admin/vite.config.ts`, `.github/workflows/pr.yml`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** Same pages.
- **Security:** None.
- **Failure scenarios:** A page file is missing after a deployment while the tab is open: reload once.
- **Unit tests:**
  - `TC-607-U1` Loading state and reload on a missing file
- **Integration tests:** None; the server does not change.
- **End-to-end tests:**
  - `TC-607-E1` Existing flows pass unchanged
- **Acceptance criteria:**
  - `AC-607-1` The size is printed in every PR that changes the frontend

## Phase 7 · Advanced logistics capabilities

### ENG-701 · Branch scope for orders and trips

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-20) | P3 | M | G4 | IMP-037, AUD-24, GAP-16, TD-16 | None; decision [DEC-20](00-overview.md#open-decisions) |

- **Business domain:** Platform
- **Problem:** Every office user sees all branches.
- **Existing implementation:** `AccessScope` exists, but the searches filter by company only (`SearchOrdersUseCase.java:46`).
- **Expected implementation:** `BLOCKED` until a second branch is planned. Fill `AccessScope` with the branches of the user and filter in SQL for list, detail and all changes of orders and trips. Objects of another branch give 404.
- **Affected modules:** shared, order, dispatch
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/shared/AccessScope.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `docs/07-bao-mat.md`
- **Database migration:** Set a branch on rows without one before the filter is switched on (repair migration).
- **API contract:** No change.
- **Backward compatibility:** Users without a branch keep full access; define this in tab 7.
- **Security:** Main purpose of the task.
- **Failure scenarios:** Trip with orders of two branches: needs a rule.
- **Unit tests:**
  - `TC-701-U1` Scope of a user with none, one and two branches
- **Integration tests:**
  - `TC-701-I1` Each operation with an object of another branch gives 404
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-701-1` The permission test covers branch as well as role for orders and trips

### ENG-702 · Branch scope for board, map, reports and exports

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-20) | P3 | M | G4 | IMP-037, AUD-24, GAP-16 | [ENG-701](#eng-701--branch-scope-for-orders-and-trips); decision [DEC-20](00-overview.md#open-decisions) |

- **Business domain:** Platform
- **Problem:** A filter in lists only would leak through the board, live updates and exports.
- **Existing implementation:** The board, fleet map, reports, exports and SSE use the company only.
- **Expected implementation:** `BLOCKED` with ENG-701. Same scope for these operations. SSE carries IDs only, so the following read decides.
- **Affected modules:** dispatch, tracking, reporting, settlement
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchBoardUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/tracking/application`, `backend/src/main/java/vn/anlogistics/tms/reporting/application/ReportReader.java`, `backend/src/test/java/vn/anlogistics/tms/reporting/ReportApiIT.java`
- **Database migration:** None.
- **API contract:** No change.
- **Backward compatibility:** As ENG-701.
- **Security:** Exports in the background must store the scope of the person who asked.
- **Failure scenarios:** Export requested, then branch rights removed.
- **Unit tests:** None; the behaviour exists only with the real database, script or server.
- **Integration tests:**
  - `TC-702-I1` Every operation of the list with a user of another branch
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-702-1` A user of branch A finds no data of branch B in any screen or file

### ENG-703 · Ranked suggestions for truck and driver

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-20) | P3 | M | G4 | IMP-042, GAP-14 | [ENG-515](#eng-515--pilot-beside-the-present-process); decision [DEC-20](00-overview.md#open-decisions) |

- **Business domain:** Dispatch
- **Problem:** With more trucks, choosing by hand becomes slow. With 7 trucks and one dispatcher this is not a problem today.
- **Existing implementation:** `ListEligibleVehiclesUseCase` returns an unsorted list with reasons.
- **Expected implementation:** `BLOCKED` until the fleet grows to about 20 trucks and several months of data exist. Then sort the list by free capacity, distance and hours worked, and show why. No solver, no automatic assignment.
- **Affected modules:** dispatch, admin
- **Affected files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleVehiclesUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleDriversUseCase.java`, `frontend/apps/admin/src/features/dispatch/AssignDialog.tsx`
- **Database migration:** None.
- **API contract:** New optional response fields `rank` and `rankReasons`.
- **Backward compatibility:** Additive.
- **Security:** Driver positions follow the consent rules.
- **Failure scenarios:** Missing position: rank without distance and say so.
- **Unit tests:**
  - `TC-703-U1` Examples agreed with the dispatcher
- **Integration tests:** None new; the existing ones must stay green.
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-703-1` On past trips the first three suggestions contain the chosen truck in the share agreed with the dispatcher

### ENG-704 · Record of damage claims

| Status | Priority | Size | Gate | Findings | Depends on |
| --- | --- | --- | --- | --- | --- |
| BLOCKED (DEC-20) | P3 | M | G4 | IMP-043, GAP-15 | [ENG-515](#eng-515--pilot-beside-the-present-process); decision [DEC-20](00-overview.md#open-decisions) |

- **Business domain:** Customer
- **Problem:** Damage is recorded as an exception, but the claim and its result are not.
- **Existing implementation:** `execution.stop_issues` and proofs hold the facts. No claim object exists.
- **Expected implementation:** `BLOCKED` until the client asks for it. Then write the spec first (module, states, permission), with a small record: order, cause, amount claimed, status, linked proof.
- **Affected modules:** to be decided in the spec
- **Affected files:** `docs/02-nghiep-vu.md`, `docs/10-ke-hoach-dot.md`
- **Database migration:** One new table; decided in the spec.
- **API contract:** New endpoints; decided in the spec.
- **Backward compatibility:** Additive.
- **Security:** Claims contain amounts: a permission of their own.
- **Failure scenarios:** Proof deleted by retention while a claim is open: keep it.
- **Unit tests:**
  - `TC-704-U1` State changes
- **Integration tests:**
  - `TC-704-I1` Permission matrix; proofs of open claims survive the retention job
- **End-to-end tests:** None new; the existing flows must stay green.
- **Acceptance criteria:**
  - `AC-704-1` All open claims of a customer can be listed with their evidence
