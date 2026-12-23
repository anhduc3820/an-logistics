# 13 · Implementation Backlog

Phases are defined in [10](10-implementation-roadmap.md) and findings in [07](07-security-and-reliability-audit.md). Size is relative: S, M, L. New rules, tables and events must first be written into the specification tabs, as the project's own process requires. New names in this file are proposals.

## Index

| ID | Title | Priority | Phase | Size | Finding or gap |
| --- | --- | --- | --- | --- | --- |
| IMP-001 | Use S3 in the AWS profile and refuse local storage in production | P0 | R0 | S | AUD-01 |
| IMP-002 | Test the production configuration, including an upload | P0 | R0 | M | AUD-01 |
| IMP-003 | First staging environment and deployment | P0 | R1 | L | AUD-02 |
| IMP-004 | Restore drill | P0 | R1 | M | AUD-02 |
| IMP-005 | Load test and query plans | P1 | R1 | M | AUD-02 |
| IMP-006 | Phone trials and camera fix | P1 | R2 | M | AUD-02, AUD-12 |
| IMP-007 | Isolate failures per driver event | P1 | R2 | M | AUD-03 |
| IMP-008 | Split refused batches and back off | P1 | R2 | M | AUD-03 |
| IMP-009 | Handle photos that can never upload | P1 | R2 | M | AUD-03 |
| IMP-010 | Queue owner and recovery of rejected events | P1 | R2 | M | AUD-04 |
| IMP-011 | Readiness check before closing | P1 | R3 | M | AUD-05 |
| IMP-012 | Record data that arrives after closing | P1 | R3 | M | AUD-05 |
| IMP-013 | Explicit and visible integration state | P1 | R0 | S | AUD-06 |
| IMP-014 | Real GPS provider adapter | P1 | R4 | L | AUD-06 |
| IMP-015 | Enforce the password change on the server | P1 | R2 | S | AUD-07 |
| IMP-016 | Password screen in the driver app | P1 | R2 | S | AUD-07 |
| IMP-017 | Concurrency test suite | P1 | R3 | M | AUD-08 |
| IMP-018 | Written client decisions | P1 | R0 | S | AUD-09 |
| IMP-019 | Contract pricing (if approved) | P1 | R5 | L | AUD-09 |
| IMP-020 | Legal review and data location | P1 | R0 | M | AUD-10 |
| IMP-021 | SOS duty and rehearsal | P1 | R0 | S | AUD-11 |
| IMP-022 | Lock vehicle, trailer and driver during assignment | P2 | R3 | S | AUD-13 |
| IMP-023 | Acknowledge new warnings at dispatch | P2 | R3 | S | AUD-13 |
| IMP-024 | Lock orders during planning | P2 | R3 | S | AUD-14 |
| IMP-025 | Follow-up when a loaded trip is cancelled | P2 | R3 | S | AUD-15 |
| IMP-026 | Measure corrections from the original value | P2 | R3 | S | AUD-16 |
| IMP-027 | Move storage calls out of transactions | P2 | R4 | M | AUD-17 |
| IMP-028 | Replay exhausted events | P2 | R3 | M | AUD-18 |
| IMP-029 | Harden login | P2 | R3 | M | AUD-19 |
| IMP-030 | Separate migration job | P2 | R1 | M | AUD-20 |
| IMP-031 | Backup copy outside the account | P2 | R1 | M | AUD-21 |
| IMP-032 | Corrections for trips without a planned start | P2 | R3 | S | AUD-22 |
| IMP-033 | Idempotency lease and body limit | P3 | R5 | S | AUD-23 |
| IMP-034 | Split oversized classes and pages | P3 | R5 | M | AUD-25 |
| IMP-035 | Bring guidance up to date | P3 | R5 | S | AUD-26 |
| IMP-036 | Frontend quality gates | P3 | R5 | S | AUD-27 |
| IMP-037 | Branch scope | P3 | R5 | M | AUD-24 |
| IMP-038 | Hash session identifiers | P3 | R5 | S | AUD-28 |
| IMP-039 | Misa AMIS export | P2 | R5 | M | AUD-09, GAP-04 |
| IMP-040 | Billable rules on the contract | P2 | R5 | M | AUD-09, GAP-12 |
| IMP-041 | Map pin in the order form | P2 | R4 | M | GAP-07 |
| IMP-042 | Ranked assignment suggestions | P3 | R5 | L | GAP-14 |
| IMP-043 | Claims record | P3 | R5 | M | GAP-15 |
| IMP-044 | Import of the client's initial data | P2 | R4 | M | GAP-25 |
| IMP-045 | Pilot beside the current process | P1 | R4 | M | AUD-02, AUD-09 |

## P0 tasks

### IMP-001 · Use S3 in the AWS profile and refuse local storage in production
- **Description:** production currently stores files in the container.
- **Domain:** platform, driver. **Dependencies:** none.
- **Files:** `backend/src/main/resources/application-aws.yaml`, `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`, `backend/src/test/java/vn/anlogistics/tms/AwsProfileConfigTest.java`
- **Implementation:** set `tms.storage.mode: s3` in the `aws` profile, and point `bucket-exports` to `${S3_BUCKET_PROOFS}`, as decided in Đ-35. Add local storage to the guard. Reject unknown modes instead of falling back to local. Remove `bucket-static` and the unused documents bucket, or give them a purpose.
- **Tests:** the profile test asserts mode and all bucket values. A guard test asserts that `prod` with `local`, an empty value or an unknown value does not start.
- **Acceptance:** an app started with only the variables written by `infra/bin/render-env.sh` returns `https://` upload addresses for the configured bucket.

### IMP-002 · Test the production configuration, including an upload
- **Description:** no test starts the app the way the server does.
- **Domain:** platform. **Dependencies:** IMP-001.
- **Files:** `infra/tests/app-smoke.test.sh`, `infra/tests/render-env.test.sh`, `infra/bin/smoke.sh`, `docs/runbooks/deploy.md`
- **Implementation:** in CI, start the container from the generated file, with only the storage endpoint replaced. After deployment, use the test driver account to request an address, upload a small image, and request an export download. Clean up by key prefix.
- **Tests:** the script tests cover success, a refused upload and a missing setting.
- **Acceptance:** with IMP-001 reverted, both the CI test and the staging smoke test fail.

### IMP-003 · First staging environment and deployment
- **Description:** nothing has run on AWS. The owner applies the changes.
- **Domain:** infrastructure. **Dependencies:** IMP-001; AWS account, domain.
- **Files:** `infra/terraform/envs/staging`, `docs/runbooks/aws-first-apply.md`
- **Implementation:** follow the runbook and correct it where it differs from reality. Trigger each alarm once, and confirm that a person receives it.
- **Tests:** smoke test; the end-to-end flows against staging with test data.
- **Acceptance:** a release from CI runs on staging; a rollback to the previous version succeeds; alarm delivery is recorded.

### IMP-004 · Restore drill
- **Description:** recovery targets are untested.
- **Domain:** operations. **Dependencies:** IMP-003, and at least one full backup.
- **Files:** `ops/restore-check/`, `docs/runbooks/restore.md`
- **Implementation:** run the existing script, then compare row counts and the newest transaction with the source.
- **Tests:** the drill itself; repeat before go-live on production settings.
- **Acceptance:** the runbook table has a line with date, database size, duration and data age, each compared with RPO 15 minutes and RTO 4 hours.

## P1 tasks

### IMP-005 · Load test and query plans
- **Description:** capacity and slow queries are unknown.
- **Domain:** operations. **Dependencies:** IMP-003.
- **Files:** `ops/perf/`, `ops/seed/seed-year.sql`, `docs/runbooks/kiem-thu-tai.md`, `docs/runbooks/hieu-nang-truy-van.md`
- **Implementation:** load one year of data. Test expected use and a synchronisation peak, in which all phones reconnect at once. Record memory, connections and response times.
- **Tests:** the k6 scenario; `explain.sql`.
- **Acceptance:** a dated report exists; no container reaches its memory limit; every query slower than the target in the specification has a task.

### IMP-006 · Phone trials and camera fix
- **Description:** the camera preview is sometimes blank, and behaviour on real phones is unknown.
- **Domain:** driver. **Dependencies:** IMP-003; for the final round, IMP-007 to IMP-010.
- **Files:** `frontend/apps/driver/src/media/PhotoField.tsx`, `frontend/apps/driver/src/platform/camera.ts`
- **Implementation:** attach the stream when the video element is mounted, wait for playback before enabling capture, and stop the tracks on close. Test photos, push, background use, low storage, loss of network and a full day's battery on every phone model in use.
- **Tests:** a component test with delayed mounting; remove the retry in the end-to-end test.
- **Acceptance:** 20 photos in a row succeed on each model; the results are recorded per phone.

### IMP-007 · Isolate failures per driver event
- **Description:** one unexpected error fails the whole batch.
- **Domain:** driver. **Dependencies:** released after IMP-008.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/web/DriverEventsController.java`
- **Implementation:** catch errors per event. For a temporary database or storage error, return 503 for the batch, since saved events are recognised as duplicates later. For any other error, return `REJECTED` with a new reason code, log it with the event identifier, and continue. Do not add a new result value, because old apps would delete the event. Accept unknown fields in this endpoint only, or refuse only the event concerned.
- **Tests:** T-02: a handler that throws for the third of five events; the other four are applied. A temporary error returns 503 and loses nothing.
- **Acceptance:** no single event can cause the same batch to fail twice for a permanent reason.

### IMP-008 · Split refused batches and back off
- **Description:** the phone repeats a refused batch for ever.
- **Domain:** driver. **Dependencies:** none; must reach phones before IMP-007.
- **Files:** `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/db/driverDb.ts`
- **Implementation:** follow the flow in [06](06-api-and-integration-audit.md#recommended-behaviour). Network errors, 429 and 503 back off with jitter. For 400 and 422, and for repeated 500, halve the batch down to one event and quarantine that one. Stop the loop if an answer contains no results. Keep unknown result values instead of deleting the event.
- **Tests:** T-03 with a server that always refuses one event; 49 of 50 are sent. An outage of any length quarantines nothing.
- **Acceptance:** one permanently refused event delays the others by one synchronisation run at most.

### IMP-009 · Handle photos that can never upload
- **Description:** one failing photo holds all later events.
- **Domain:** driver. **Dependencies:** IMP-008.
- **Files:** `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/media/photoCapture.ts`
- **Implementation:** distinguish permanent errors (invalid data, refused by S3 after a fresh address) from temporary ones. After a permanent error, ask the driver to retake the photo. If that is impossible, quarantine the event and let later ones continue. The server still enforces proof rules, and the office uses the existing later-entry function.
- **Tests:** T-04, with S3 answering 403 and with an unreadable image.
- **Acceptance:** later stops reach the office although one photo failed; the driver and the office both see which photo is missing.

### IMP-010 · Queue owner and recovery of rejected events
- **Description:** rejected events block logout, and queued events have no author.
- **Domain:** driver. **Dependencies:** IMP-008.
- **Files:** `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/session/sessionCache.ts`, `frontend/apps/driver/src/App.tsx`, `backend/src/main/java/vn/anlogistics/tms/execution/application/SubmitDriverClientLogsUseCase.java`
- **Implementation:** add the user to each queued event, in version 2 of the local database, and send only the current user's events. Send rejected or quarantined events with their content to the server, and open a work item so the office can enter the data or dismiss it. Remove the local copy only after the server confirms receipt. Do not log personal data.
- **Tests:** T-09; an upgrade test from version 1 with a full queue; logout after confirmed transfer.
- **Acceptance:** no event is sent under another user, and no state exists in which logout stays blocked while the phone is online.

### IMP-011 · Readiness check before closing
- **Description:** a period can be closed over unfinished work.
- **Domain:** settlement. **Dependencies:** owner's confirmation of the rules.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/dispatch/`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RejectCorrectionUseCase.java`, `frontend/apps/admin/src/features/settlement/SettlementPage.tsx`
- **Implementation:** settlement keeps its own list of pending corrections, from the requested and applied events and a new rejected event. Block closing while settlement events are unprocessed. Ask for acknowledgement of pending corrections, unfinished trips, missing paperwork and a period that has not ended, using the existing 409 warning pattern. Store what was acknowledged.
- **Tests:** one test per condition; a clean period closes without an extra step.
- **Acceptance:** closing with a pending correction returns 409 with that correction listed; after acknowledgement it succeeds and the audit log shows it.

### IMP-012 · Record data that arrives after closing
- **Description:** late data is skipped with a log line.
- **Domain:** settlement. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, new migration for `settlement.period_discrepancies`, `backend/src/main/java/vn/anlogistics/tms/notification/application/SettlementNotificationListener.java`
- **Implementation:** instead of only logging, store period, order, source event and time, once per event. Notify users who may close periods. Reopening resolves the entries, or the accountant marks them as not relevant, with a reason.
- **Tests:** T-07: a correction applied right after closing creates exactly one discrepancy, also when the event is delivered twice.
- **Acceptance:** no event for a closed period disappears without a visible record.

### IMP-013 · Explicit and visible integration state
- **Description:** integrations can be off without anyone knowing.
- **Domain:** platform. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`, `infra/bin/render-env.sh`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`
- **Implementation:** in `prod`, require an explicit value for push, email, tracking and geocoding; `none` is allowed if written. Add the missing tracking parameter to the script. Show the state of each integration to administrators, without secrets, and add it to the smoke test output.
- **Tests:** startup without a value fails in `prod`; the status response contains no key.
- **Acceptance:** an administrator can see within the application that push is off.

### IMP-014 · Real GPS provider adapter
- **Description:** only a simulated source exists.
- **Domain:** tracking. **Dependencies:** provider API and credentials, IMP-003, IMP-013.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/tracking/domain/VehiclePositionProvider.java`, `backend/src/main/java/vn/anlogistics/tms/tracking/infrastructure/`
- **Implementation:** implement the existing interface with timeouts below the polling interval, duplicate handling and an error counter. Keep the provider's distance call short, because it runs inside a listener.
- **Tests:** contract tests against recorded, anonymised answers, including empty, late and malformed ones.
- **Acceptance:** over one working week, positions of all trucks arrive, and distances are compared with the odometer in a short report.

### IMP-015 · Enforce the password change on the server
- **Description:** the flag is only a hint.
- **Domain:** identity. **Dependencies:** IMP-016 deployed to all phones; raise the minimum app version.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/SecurityConfig.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`
- **Implementation:** while the flag is set, allow only the profile, password change and logout operations, and answer 403 with a specific code. Allow the driver event batch, so that recorded work and SOS are never lost.
- **Tests:** T-10 for each role; access is restored right after the change without a new login.
- **Acceptance:** a user with the flag cannot read orders through the API.

### IMP-016 · Password screen in the driver app
- **Description:** drivers cannot change their password.
- **Domain:** driver. **Dependencies:** none.
- **Files:** `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/screens/`, `frontend/apps/driver/src/api/driverApi.ts`
- **Implementation:** show the screen after login when the flag is set, and offer it in the shift tab. It needs a connection, so explain this when offline.
- **Tests:** component tests for the forced and voluntary paths, wrong current password and offline state.
- **Acceptance:** a new driver account can log in, change the password and open the first trip.

### IMP-017 · Concurrency test suite
- **Description:** important races are unproven.
- **Domain:** dispatch, settlement, execution. **Dependencies:** none.
- **Files:** `backend/src/test/java/vn/anlogistics/tms/dispatch/`, `backend/src/test/java/vn/anlogistics/tms/settlement/`, `backend/src/test/java/vn/anlogistics/tms/execution/`
- **Implementation:** cover T-05 to T-08 with the method in [08](08-testing-and-quality-audit.md#7-how-to-write-the-concurrency-tests). First show the current behaviour, then keep the tests with the fixes.
- **Tests:** this task is the tests. Run each 20 times in CI once, to show that they are stable.
- **Acceptance:** each test fails when its lock, index or version check is removed.

### IMP-018 · Written client decisions
- **Description:** scope rests on provisional decisions.
- **Domain:** business. **Dependencies:** none.
- **Files:** `docs/khao-sat/2026-12-quyet-dinh.md`, `docs/dinh-chinh-dac-ta.md`
- **Implementation:** ask for confirmation of pricing in or out of the first release, the 04:00 cutoff, free waiting time, late-cancellation charge, closing rules, correction rule and cancellation with goods on board. Show the effect of each answer.
- **Tests:** none.
- **Acceptance:** each question has a written answer with name and date, or a named person and a deadline.

### IMP-019 · Contract pricing (if approved)
- **Description:** amounts are calculated by hand.
- **Domain:** finance. **Dependencies:** IMP-018, IMP-011, IMP-012, IMP-040.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/masterdata/`, `backend/src/main/java/vn/anlogistics/tms/settlement/`
- **Implementation:** price lists with validity dates belong to the contract. When closing, calculate amounts from the snapshot, and store amount, rule and price list version in the statement version. Use `numeric` and one documented rounding rule. Manual adjustments need a reason and an approver.
- **Tests:** example calculations from real contracts; property tests for rounding and totals; a price change must not alter closed versions.
- **Acceptance:** one past period is reproduced to the exact amount.

### IMP-020 · Legal review and data location
- **Description:** licence rules, waybill fields and hosting are unconfirmed.
- **Domain:** business, fleet, documents. **Dependencies:** adviser, client.
- **Files:** `backend/src/main/resources/db/migration/R__fleet_license_class_rules.sql`, `docs/02-nghiep-vu.md`, `docs/phap-ly/`
- **Implementation:** give the adviser the rule table, a sample waybill, retention periods and the hosting description. Enter corrections with source and effective date. Add an input screen for the company's licence data.
- **Tests:** update the eligibility tests to the confirmed table.
- **Acceptance:** a dated written answer exists for each of the four topics.

### IMP-021 · SOS duty and rehearsal
- **Description:** nobody is assigned at night.
- **Domain:** operations. **Dependencies:** client. The final rehearsal needs IMP-003 and working push.
- **Files:** `docs/huong-dan/truc-dem.md`, settings `sos.oncall_user_ids` and `sos.hotline`
- **Implementation:** record names, substitutes and phone numbers. Make the smoke test fail in production, instead of warning, when either value is empty.
- **Tests:** send one test alert at night from a real phone.
- **Acceptance:** the person on duty confirms the alert within the escalation time, and the result is recorded.

### IMP-045 · Pilot beside the current process
- **Description:** real use must confirm the statements before the old process ends.
- **Domain:** business. **Dependencies:** R1, R2 and R3 complete; IMP-018, IMP-020, IMP-021, IMP-044.
- **Files:** `docs/runbooks/`, `docs/huong-dan/`
- **Implementation:** start with a few trucks, then all of them. Keep the manual statement for at least one full period. Hold a short weekly review of rejected events, conflicts and discrepancies.
- **Tests:** comparison of the two statements, line by line.
- **Acceptance:** all differences are explained, no P0 or P1 defect is open, and the client accepts in writing.

## P2 tasks

### IMP-022 · Lock vehicle, trailer and driver during assignment
- **Description:** parallel assignments can both miss an overlap.
- **Domain:** dispatch. **Dependencies:** IMP-017.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UpdateTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`
- **Implementation:** after locking the trip, take transaction advisory locks for the resource identifiers in sorted order, then run the checks. Apply the same in dispatch and transfer.
- **Tests:** T-05; a crossed case (trip 1 with truck A and driver B, trip 2 with the reverse) finishes without a deadlock.
- **Acceptance:** exactly one of two parallel overlapping assignments succeeds without a warning.

### IMP-023 · Acknowledge new warnings at dispatch
- **Description:** dispatch ignores the warnings it calculates.
- **Domain:** dispatch. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java:81`, `frontend/apps/admin/src/features/dispatch/`
- **Implementation:** compare with the acknowledgement stored at assignment (`TripStore.acknowledgedWarnings`). Return 409 for new codes only. The new request field is optional, so the contract stays compatible.
- **Tests:** a leave day added after assignment causes one warning; an unchanged trip is dispatched without a question.
- **Acceptance:** no trip is dispatched with an unacknowledged warning.

### IMP-024 · Lock orders during planning
- **Description:** a cancelled order can stay on a trip.
- **Domain:** order, dispatch. **Dependencies:** IMP-017.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderFacade.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`
- **Implementation:** add an operation that locks the orders with a shared row lock in sorted order, inside the caller's transaction, and then returns their state. Check the order state again at dispatch, as a second barrier.
- **Tests:** T-06 in both orders of events.
- **Acceptance:** after both transactions and the listener finish, no active task belongs to a cancelled order.

### IMP-025 · Follow-up when a loaded trip is cancelled
- **Description:** picked-up goods have no next step.
- **Domain:** dispatch. **Dependencies:** IMP-018.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`
- **Implementation:** proposal: if goods are on board, refuse and suggest a transfer, or cancel and open one work item per order. The owner chooses.
- **Tests:** cancellation before and after pickup, and with several orders of which one is delivered.
- **Acceptance:** goods on a cancelled trip always have an open work item or a new trip.

### IMP-026 · Measure corrections from the original value
- **Description:** small steps avoid approval.
- **Domain:** dispatch, settlement. **Dependencies:** IMP-018.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RequestCorrectionUseCase.java`
- **Implementation:** use the old value of the first correction since the last approval, which `dispatch.corrections` already stores, as the base for the percentage.
- **Tests:** two edits of 9% each: the second needs approval; after approval the base is renewed.
- **Acceptance:** the total unapproved deviation of a field never exceeds the threshold.

### IMP-027 · Move storage calls out of transactions
- **Description:** slow storage holds connections.
- **Domain:** execution. **Dependencies:** IMP-005 for evidence, IMP-007.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/execution/application/ProofCollector.java`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ProofObjectVerifier.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`
- **Implementation:** set connection and total timeouts first. Then verify the photos of an event before its transaction and pass the result in. Set the connection pool size explicitly.
- **Tests:** T-15, with storage delayed by several seconds while other requests continue.
- **Acceptance:** no storage request occurs while a database connection is held in the driver event path.

### IMP-028 · Replay exhausted events
- **Description:** nothing can be done after ten retries, except SQL.
- **Domain:** platform. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java`, `docs/runbooks/`
- **Implementation:** an administrator operation lists failed events by listener, type and age, without content, and replays a chosen one with an audit entry. Listeners already tolerate duplicates.
- **Tests:** an exhausted event succeeds after the cause is removed; replaying twice has one effect; other roles are refused.
- **Acceptance:** the runbook describes the full procedure without a database console.

### IMP-029 · Harden login
- **Description:** known numbers can be locked, and response time reveals accounts.
- **Domain:** identity. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/LoginRateLimiter.java`
- **Implementation:** verify a fixed dummy hash for unknown, inactive and locked accounts. Count failures per account and source first, and lock the whole account only at a higher number. Alert the administrator when an account is locked.
- **Tests:** failures from one source do not block another source; the hash function is called on every path.
- **Acceptance:** five wrong attempts from one address do not prevent the user from logging in elsewhere.

### IMP-030 · Separate migration job
- **Description:** the app holds the owner password.
- **Domain:** infrastructure. **Dependencies:** IMP-003.
- **Files:** `infra/compose.yaml`, `infra/bin/deploy.sh`, `infra/bin/render-env.sh`, `backend/src/main/resources/application-aws.yaml`
- **Implementation:** run the same image once in migration mode, with its own settings file, before starting the app. The app starts with Flyway disabled and checks the schema version.
- **Tests:** extend `infra/tests/deploy.test.sh`: a failed migration leaves the old version running.
- **Acceptance:** the app container's environment contains no owner password.

### IMP-031 · Backup copy outside the account
- **Description:** all backups share one account.
- **Domain:** infrastructure. **Dependencies:** IMP-003; the owner's decision on cost.
- **Files:** `infra/terraform/modules/tms-env/s3.tf`, `docs/runbooks/restore.md`
- **Implementation:** replicate backups to a bucket in a second account, or a locked bucket that the instance role cannot change. Keep the location consistent with IMP-020.
- **Tests:** a restore from the copy.
- **Acceptance:** a person with full rights on the main server cannot delete the copy.

### IMP-032 · Corrections for trips without a planned start
- **Description:** such trips are missing from the correction screen.
- **Domain:** settlement. **Dependencies:** none.
- **Files:** `frontend/apps/admin/src/features/corrections/CorrectionsPage.tsx`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`
- **Implementation:** filter by actual start or creation time when no planned start exists. The filter's exact location needs confirmation.
- **Tests:** an outsourced trip without a planned start appears in the list.
- **Acceptance:** every completed trip of an open period can be found.

### IMP-039 · Misa AMIS export
- **Description:** statements are typed again in accounting.
- **Domain:** finance. **Dependencies:** client's template; IMP-019 for amounts.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/settlement/application/ExportStatementUseCase.java`
- **Implementation:** one more export format, created from the closed version only.
- **Tests:** comparison with a reference file; a trial import by the accountant.
- **Acceptance:** the accounting product imports the file without manual changes.

### IMP-040 · Billable rules on the contract
- **Description:** waiting time, late cancellation, routes and backhaul are applied by hand.
- **Domain:** settlement, master data. **Dependencies:** IMP-018.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/masterdata/application/UpdateContractUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`
- **Implementation:** store the agreed values per contract and show the billable quantity next to the raw one. Copy the rule into the snapshot.
- **Tests:** waiting just below, at and above the limit; cancellation before and after the vehicle left.
- **Acceptance:** the statement shows raw and billable waiting time, with the rule used.

### IMP-041 · Map pin in the order form
- **Description:** one-off addresses have no exact position.
- **Domain:** order. **Dependencies:** map tiles and the Vietmap key.
- **Files:** `frontend/apps/admin/src/features/orders/OrderFormPage.tsx`
- **Implementation:** reuse the map used for locations. Extract the point editor first (TD-02).
- **Tests:** coordinates survive saving and editing; the form works without the map service.
- **Acceptance:** a dispatcher can set and correct a point for an address without a saved location.

### IMP-044 · Import of the client's initial data
- **Description:** customers, locations, vehicles and routes must be entered before the pilot.
- **Domain:** master data, orders. **Dependencies:** client's files.
- **Files:** `ops/seed/`, `backend/src/main/java/vn/anlogistics/tms/masterdata/application/`, `backend/src/main/java/vn/anlogistics/tms/order/application/CreateRecurringOrderUseCase.java`
- **Implementation:** a one-off tool that calls the existing use cases or API, with a trial mode and a report per line. No direct SQL.
- **Tests:** duplicate, incomplete and repeated files.
- **Acceptance:** the client checks and approves the imported lists.

## P3 tasks

### IMP-033 · Idempotency lease and body limit
- **Description:** a stopped server leaves a key locked; bodies have no limit.
- **Domain:** platform. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/shared/application/IdempotencyStore.java`, `backend/src/main/java/vn/anlogistics/tms/shared/web/IdempotencyFilter.java`, `infra/Caddyfile`
- **Implementation:** a claim in progress expires after a few minutes. Set a proxy limit above the largest valid batch.
- **Tests:** a claim older than the lease can be taken over; an oversized body gets 413.
- **Acceptance:** a retry succeeds within the lease time after a crash.

### IMP-034 · Split oversized classes and pages
- **Description:** see TD-01 and TD-02.
- **Domain:** all. **Dependencies:** IMP-017, as a safety net.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`, `frontend/apps/admin/src/features/fleet/VehiclesPage.tsx`
- **Implementation:** move code only, by table group or dialog, in the PR before a functional change.
- **Tests:** existing tests stay unchanged.
- **Acceptance:** no behaviour or contract change; each new class has one stated purpose.

### IMP-035 · Bring guidance up to date
- **Description:** `CLAUDE.md` contradicts the code.
- **Domain:** documentation. **Dependencies:** none.
- **Files:** `CLAUDE.md`, `docs/plan/README.md`
- **Implementation:** correct the state of the tracking page, recurring orders and phases, and add a check to the project's done list.
- **Tests:** none.
- **Acceptance:** each statement about unbuilt features matches the code.

### IMP-036 · Frontend quality gates
- **Description:** no coverage threshold, and no measured bundle size.
- **Domain:** frontend. **Dependencies:** none.
- **Files:** `frontend/apps/admin/`, `frontend/apps/driver/`, `.github/workflows/pr.yml`
- **Implementation:** measure first. Set a threshold at the current level for the sync and form code, and a size report for the first load.
- **Tests:** CI fails when coverage falls below the threshold.
- **Acceptance:** both values are visible in every PR.

### IMP-037 · Branch scope
- **Description:** all office users see all branches.
- **Domain:** platform. **Dependencies:** a second branch.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`
- **Implementation:** copy the user's branches into the access scope and filter in SQL, including exports, board, map and reports.
- **Tests:** a user of branch A gets 404 for objects of branch B, on every operation.
- **Acceptance:** the permission test covers scope as well as role.

### IMP-038 · Hash session identifiers
- **Description:** see AUD-28.
- **Domain:** identity. **Dependencies:** none.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/UserSessionStore.java`, `backend/src/main/resources/db/migration/`
- **Implementation:** first examine whether the stored value is usable for access. If so, add a hashed column, write both, switch, and remove the old one in a later release.
- **Tests:** revoking one or all sessions works during the change.
- **Acceptance:** the table contains no value that identifies a live session.

### IMP-042 · Ranked assignment suggestions
- **Description:** an aid for larger fleets.
- **Domain:** dispatch. **Dependencies:** several months of data and a clear need.
- **Files:** `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleVehiclesUseCase.java`
- **Implementation:** sort the existing list by free capacity, distance and hours worked, and show the reasons. The dispatcher decides.
- **Tests:** ranking examples agreed with the dispatcher.
- **Acceptance:** on past trips, the first three suggestions contain the chosen truck in an agreed share of cases.

### IMP-043 · Claims record
- **Description:** damage and complaints are not recorded.
- **Domain:** customer. **Dependencies:** client's decision.
- **Files:** to be decided; probably `backend/src/main/java/vn/anlogistics/tms/dispatch/`, beside work items
- **Implementation:** a small record with order, cause, amount claimed, status and linked proof.
- **Tests:** state changes and permissions.
- **Acceptance:** all open claims of a customer can be listed with their evidence.
