# 07 · Security and Reliability Audit

This file holds the **master register of findings**. Other reports refer to these IDs. Tasks (`IMP-xxx`) are in [13-implementation-backlog.md](13-implementation-backlog.md).

## Master findings register

| ID | Priority | Finding | Type | Tasks |
| --- | --- | --- | --- | --- |
| [AUD-01](#aud-01) | P0 | AWS deployment stores files on local disk | Verified fact | IMP-001, IMP-002 |
| [AUD-02](#aud-02) | P0 | Nothing deployed, restored or load-tested | Verified fact | IMP-003, IMP-004, IMP-005, IMP-006, IMP-045 |
| [AUD-03](#aud-03) | P1 | Driver queue can jam permanently | Verified fact (code path) | IMP-007, IMP-008, IMP-009 |
| [AUD-04](#aud-04) | P1 | Rejected events are a dead end; queue has no owner | Verified fact | IMP-010 |
| [AUD-05](#aud-05) | P1 | Period close ignores unfinished data | Verified fact | IMP-011, IMP-012 |
| [AUD-06](#aud-06) | P1 | Integrations can be off in production, silently | Verified fact | IMP-013, IMP-014 |
| [AUD-07](#aud-07) | P1 | Forced password change not enforced | Verified fact | IMP-015, IMP-016 |
| [AUD-08](#aud-08) | P1 | Critical races are untested | Verified fact | IMP-017 |
| [AUD-09](#aud-09) | P1 | No pricing or invoicing | Verified fact, business risk | IMP-018, IMP-019, IMP-039, IMP-040, IMP-045 |
| [AUD-10](#aud-10) | P1 | Legal rules and data location unconfirmed | Verified fact (open item) | IMP-020 |
| [AUD-11](#aud-11) | P1 | Night SOS duty not assigned | Verified fact (open item) | IMP-021 |
| [AUD-12](#aud-12) | P1 | Driver camera sometimes blank | `NEEDS_VERIFICATION` | IMP-006 |
| [AUD-13](#aud-13) | P2 | Double booking can escape the overlap warning | Verified fact (code path) | IMP-022, IMP-023 |
| [AUD-14](#aud-14) | P2 | Cancelled order can remain on a new trip | Potential risk | IMP-024 |
| [AUD-15](#aud-15) | P2 | Cancelling a trip with goods on board opens no follow-up | Verified fact, rule unclear | IMP-025 |
| [AUD-16](#aud-16) | P2 | Repeated small corrections bypass approval | Verified fact | IMP-026 |
| [AUD-17](#aud-17) | P2 | S3 calls run inside a database transaction | Verified fact | IMP-027 |
| [AUD-18](#aud-18) | P2 | No operator tool for exhausted events | Verified fact | IMP-028 |
| [AUD-19](#aud-19) | P2 | Login allows account lock-out abuse and leaks timing | Verified fact (code path) | IMP-029 |
| [AUD-20](#aud-20) | P2 | App container holds the database owner password | Verified fact | IMP-030 |
| [AUD-21](#aud-21) | P2 | One host; backups in the same account and region | Verified fact (design) | IMP-031 |
| [AUD-22](#aud-22) | P2 | Trips without a planned start are missing from corrections | Documented by the project | IMP-032 |
| [AUD-23](#aud-23) | P3 | Idempotency key can stick; request body is unbounded | Verified fact | IMP-033 |
| [AUD-24](#aud-24) | P3 | Branch scope is not applied | Verified fact, deferred | IMP-037 |
| [AUD-25](#aud-25) | P3 | Oversized classes and pages | Verified fact | IMP-034 |
| [AUD-26](#aud-26) | P3 | Documentation drift | Verified fact | IMP-035 |
| [AUD-27](#aud-27) | P3 | No frontend coverage gate; very large PRs | Verified fact | IMP-036 |
| [AUD-28](#aud-28) | P3 | Session identifiers stored in clear text | Verified fact | IMP-038 |

## Findings in detail

### AUD-01
**AWS deployment stores files on local disk (P0)**

- **Evidence**
  - `tms.storage.mode` defaults to `local`: `backend/src/main/resources/application.yaml:94`.
  - The `aws` profile sets bucket names but not the mode: `backend/src/main/resources/application-aws.yaml`.
  - The server's `.env` is generated and has no `TMS_STORAGE_MODE`, not even as an optional parameter: `infra/bin/render-env.sh:64-107`. `infra/.env.server.example` and `infra/compose.yaml` do not set it either.
  - Any mode other than `s3` returns `LocalFileStorage`: `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`. Its own comment says it is not for real deployment.
  - Local mode hands out `local://upload/...` addresses, which a phone cannot use: `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/LocalFileStorage.java`.
  - A second fault sits behind the first. Exports use `bucket-exports`, which falls back to the literal `anl-tms-proofs` because the server provides `S3_BUCKET_PROOFS`, not `TMS_S3_BUCKET_PROOFS`: `backend/src/main/resources/application.yaml:101`.
- **Why it was not caught**
  - `FakeAdapterGuard` checks four integrations but not storage: `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java:11-15`.
  - `AwsProfileConfigTest` checks bucket names, not the mode.
  - The Playwright stack sets `TMS_STORAGE_MODE=s3` itself: `infra/ci/e2e-stack.sh:86`.
  - The deployment smoke test uploads no file: `infra/bin/smoke.sh`.
- **Business impact:** no delivery photos or signatures, so no proof for customers and no evidence behind statements. Because photos block later events ([AUD-03](#aud-03)), trip progress stops too.
- **Technical impact:** exported files live in the container's temporary directory and vanish at the next deployment.
- **Verify the fix:** in `prod`, startup fails when the mode is not `s3`; on staging, the smoke test completes a presigned upload and an export download.

### AUD-02
**Nothing deployed, restored or load-tested (P0)**

- **Evidence:** P03 is marked blocked in `docs/plan/README.md`. The drill table in `docs/runbooks/restore.md` is empty. `ops/perf/` contains scripts, but no results were found. Device trials are listed as open for P09, P11, P12, P14 and P20.
- **Business impact:** the stated targets (RPO 15 minutes, RTO 4 hours) are assumptions. A data loss in the first month could not be bounded.
- **Technical impact:** IAM policies, memory limits, WAL archiving, alarms and CORS have only been checked with mocks.
- **Verify the fix:** a staging deployment, a dated restore result and a load report exist in the repository.

### AUD-03
**Driver queue can jam permanently (P1)**

- **Evidence, server:** the loop has no per-event error handling, so one unexpected exception returns 500 for the whole batch: `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java:131-150`. Unknown or malformed fields return 400 for the whole batch: `backend/src/main/resources/application.yaml:35`.
- **Evidence, client:** any transport error keeps the same batch and only increments `retryCount`, which nothing reads: `frontend/apps/driver/src/sync/syncEngine.ts:232-241`. A photo that can never upload stays `PENDING` and holds every later event except SOS and location samples: `frontend/apps/driver/src/sync/syncEngine.ts:202-222` and `:337-350`.
- **Business impact:** the office stops seeing arrivals, deliveries and proof for that truck. The driver sees only an overdue warning.
- **Technical impact:** the queue retries every 20 seconds without backoff, and only a code change can clear it.
- **What already works:** events before the failing one are saved in their own transactions and are recognised as duplicates on the next attempt.
- **Fix:** isolate failures per event on the server, split a refused batch on the client, and move a permanently failing item aside where the office can see it.

### AUD-04
**Rejected events are a dead end; queue has no owner (P1)**

- **Evidence**
  - Rejected events stay in the local database and are only logged: `frontend/apps/driver/src/sync/syncEngine.ts:259-272`.
  - Logout is refused while any row remains, including rejected ones: `frontend/apps/driver/src/App.tsx:244`, `frontend/apps/driver/src/db/driverDb.ts:155-158`. No code removes or resends them.
  - Queue rows have no user field: `frontend/apps/driver/src/db/driverDb.ts:40-54`. When the session expires, trips are cleared but the queue is kept: `frontend/apps/driver/src/session/sessionCache.ts:28-33`. The server attributes events to whoever is logged in.
- **Business impact:** the driver must phone the office, and nobody has a button that resolves it. On a shared phone, events recorded by one driver can be sent as another. Trip events of a trip the second driver never had are refused, but a shift end or SOS carries no trip check.
- **Assumption:** each driver has their own phone, which makes the attribution case rare. The project documents do not confirm this.
- **Fix:** store the owner with each event, send only the current user's events, and provide a reviewed way to discard or re-enter a rejected event.

### AUD-05
**Period close ignores unfinished data (P1)**

- **Evidence**
  - Closing checks only the version and the state transition before freezing the lines: `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java:63-98`. It does not look at pending corrections, unfinished trips, unprocessed events or whether the period has ended.
  - Orders and trips are locked later, by event listeners: `backend/src/main/java/vn/anlogistics/tms/order/application/OrderPeriodLockListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchPeriodLockListener.java`.
  - An event for a closed period is skipped with a log line: `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java:76-83`.
- **Business impact:** a customer can receive a statement that omits an approved correction. Nobody is notified, and the difference surfaces only if the period is reopened.
- **Technical impact:** there is a short window after closing in which an edit is accepted by `dispatch` but never reaches the statement.
- **What already works:** versions are immutable and checksummed, closing is serialised per company, and reopening needs a second person.
- **Fix:** a readiness check with warnings that must be acknowledged, and a stored discrepancy with a notification instead of a log line.

### AUD-06
**Integrations can be off in production, silently (P1)**

- **Evidence:** defaults are `none` for tracking, geocoding, email and push: `backend/src/main/resources/application.yaml:65-79`. The guard blocks only fakes: `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java:11-15`. `NoPushSender` returns `FAILED`, which becomes a log warning: `backend/src/main/java/vn/anlogistics/tms/notification/infrastructure/NoPushSender.java`. Only a simulated GPS source exists: `backend/src/main/java/vn/anlogistics/tms/tracking/infrastructure/SimulatedPositionProvider.java`, and `infra/bin/render-env.sh` has no parameter for the tracking provider.
- **Business impact:** drivers are not alerted to new trips. The remaining safety net is the 15-minute "trip not seen" work item (BR-29). The map relies on phone samples from drivers who gave consent.
- **Fix:** log and expose the state of each integration at startup, require an explicit choice in production, and write the real GPS adapter once the provider supplies its API.

### AUD-07
**Forced password change not enforced (P1)**

- **Evidence:** the flag is written and returned, but no server filter acts on it: `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java:138`. Only the admin web redirects: `frontend/apps/admin/src/layout/AppLayout.tsx:228`. The driver app never calls `/me/password` and does not read the flag.
- **Business impact:** driver accounts keep the initial password, which an administrator knows. This weakens "who recorded this delivery" as evidence.
- **Fix:** refuse all but a few endpoints until the password is changed, and add the screen to the driver app **before** switching on the server rule, otherwise drivers are locked out.

### AUD-08
**Critical races are untested (P1)**

- **Evidence:** a search of `backend/src/test` found parallel calls in `CodeGeneratorIT`, and instance or lock tests for Casbin, ShedLock and SSE. None covers assignment, closing, corrections, cancellation or duplicate event batches in parallel.
- **Impact:** the protections in [05](05-database-and-data-integrity-audit.md) can regress unnoticed, and AUD-13 and AUD-14 remain unproven.
- **Fix:** a small deterministic concurrency suite on real PostgreSQL (IMP-017).

### AUD-09
**No pricing or invoicing (P1, business)**

- **Evidence:** a search of the backend code and migrations found no price, tariff, invoice or payment concept. The owner set pricing aside on 2026-12-14 (`docs/plan/README.md`), although the client's survey answers ask for it (`docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md`). The accounting export waits for a template (P25).
- **Business impact:** the accountant still prices every line by hand, so the system gives evidence but not the amount owed.
- **Fix:** a written decision from the client before go-live. Build pricing only if it is confirmed.

### AUD-10
**Legal rules and data location unconfirmed (P1)**

- **Evidence:** open items in `docs/plan/README.md`: licence classes against Law 36/2024/QH15, waybill fields against Decree 158/2024 and its amendment, and written consent to host in Singapore.
- **Business impact:** the system could allow a driver the law does not, or print an incomplete waybill.
- **Fix:** review by a qualified adviser, with the result recorded in the rules table and the specification.

### AUD-11
**Night SOS duty not assigned (P1)**

- **Evidence:** alerts go to everyone with the `workitem.handle` permission plus an on-call list: `backend/src/main/java/vn/anlogistics/tms/notification/application/TripNotificationListener.java:177-182`. That list is empty and the hotline is blank by default: `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java:66-68`. The project lists the on-duty person as missing. The smoke test only prints a warning about the hotline.
- **Business impact:** at night the alert may reach only people who are asleep, which is a safety matter.
- **Fix:** name the people, set both values, and rehearse one alert end to end.

### AUD-12
**Driver camera sometimes blank (P1, `NEEDS_VERIFICATION`)**

- **Evidence:** reported by the project and retried in end-to-end tests. The suspected cause is that the stream is attached in one animation frame, and silently skipped if the video element is not mounted yet: `frontend/apps/driver/src/media/PhotoField.tsx:71-75`.
- **Business impact:** the driver cannot take a required photo at the delivery point.
- **Fix:** attach the stream in an effect tied to the element, then confirm on the drivers' real phones.

### AUD-13
**Double booking can escape the overlap warning (P2)**

- **Evidence:** assignment locks only its own trip: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java:73`. The query for busy vehicles and drivers takes no lock: `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java:563`. Two simultaneous assignments can each miss the other. Dispatch re-runs the checks but ignores the warnings returned: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java:81`.
- **Why P2:** by rule BR-09 an overlap is a warning, not a block, and there is one dispatcher.
- **Fix:** a transaction-level advisory lock per vehicle, trailer and driver, taken in sorted order, and acknowledgement of new warnings at dispatch.

### AUD-14
**Cancelled order can remain on a new trip (P2, potential risk)**

- **Evidence:** planning reads whether an order can be assigned without locking it: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java:62-89`. Cancellation removes trip tasks through a later event: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/OrderCancelledListener.java:60`. If that listener runs before the planning transaction commits, it finds no task to cancel. Dispatch does not check the order again.
- **Business impact:** a truck is sent for goods that are no longer wanted.
- **Likelihood:** low; the window is the length of one planning transaction.
- **Fix:** take a shared lock on the orders during planning, through `OrderApi`.
- **Second pass:** reproduced at SQL level, see [16](16-concurrency-and-consistency-review.md#reproduction-results).

### AUD-15
**Cancelling a trip with goods on board opens no follow-up (P2)**

- **Evidence:** a running trip can be cancelled: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/Trip.java:34-40`. The use case cancels the remaining tasks without checking what is on the truck: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java:80-111`. The equivalent order cancellation does open a work item: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/OrderCancelledListener.java:80`.
- **Business impact:** goods may stay on a truck with no recorded owner or next step.
- **Open point:** BR-06 names order cancellation, failure and refusal, not trip cancellation. The owner must confirm the rule.

### AUD-16
**Repeated small corrections bypass approval (P2)**

- **Evidence:** the deviation is measured against the current value, not the original: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java:129-138`. The default threshold is 10%: `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java:37`. Several edits of 9% each are therefore applied without approval.
- **Business impact:** kilometres or times used for billing can drift far without a second person. Each step is audited, so it can be detected afterwards.
- **Fix:** compare with the first recorded value, or with the last approved one.

### AUD-17
**S3 calls run inside a database transaction (P2)**

- **Evidence:** each event is processed in a transaction: `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java:162`. Proof checks inside it call `headObject` and `getObject`: `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ProofObjectVerifier.java:40-51`. `StorageConfig.java` sets no timeouts, and the configuration sets no connection pool size. The database allows 50 connections: `infra/compose.yaml:81`.
- **Impact:** slow storage holds connections, which slows unrelated screens.
- **Likelihood at 7 trucks:** low. The effect is unmeasured (`NEEDS_VERIFICATION`, IMP-005).
- **Fix:** verify photos before opening the transaction, and set explicit timeouts.

### AUD-18
**No operator tool for exhausted events (P2)**

- **Evidence:** after ten retries an event stays `FAILED`: `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java:26-61`. The `tms.events.failed` alarm covers it (`infra/terraform/modules/tms-env/alarms.tf:42`), but no endpoint or runbook command was found to replay it.
- **Impact:** a person must edit the outbox table by hand, under pressure, after the cause is fixed.

### AUD-19
**Login allows account lock-out abuse and leaks timing (P2)**

- **Evidence:** five failures lock an account for 15 minutes: `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java:109-113`. Anyone who knows the phone number can repeat this. An unknown number returns before any hash is computed (lines 95–97), so response time reveals whether an account exists. The only other limit is 20 attempts per minute per IP.
- **Business impact:** with one dispatcher, locking one account stops dispatching.
- **Fix:** compute a dummy hash for unknown numbers, and limit by account and source together before locking the account itself.

### AUD-20
**App container holds the database owner password (P2)**

- **Evidence:** `infra/bin/render-env.sh:82`, `backend/src/main/resources/application-aws.yaml`. Flyway runs with it at startup.
- **Impact:** code execution inside the app would allow the append-only triggers to be dropped, which defeats the audit guarantees.
- **Fix:** run migrations in a separate one-shot container that alone receives the password.

### AUD-21
**One host; backups in the same account and region (P2)**

- **Evidence:** one instance and one subnet (`infra/terraform/modules/tms-env/compute.tf`, `infra/terraform/modules/tms-env/network.tf`). The instance role can delete current backup objects because pgBackRest needs to prune; old versions are kept for 30 days (`infra/terraform/modules/tms-env/iam.tf:54-58`, `infra/terraform/modules/tms-env/s3.tf`). Daily disk snapshots exist (`infra/terraform/modules/tms-env/dlm.tf`).
- **Observation:** one host is a reasonable, documented choice at this size. The gap is recovery from the loss or compromise of the whole AWS account.
- **Fix:** a copy of backups in a second account, or with object lock.

### AUD-22
**Trips without a planned start are missing from corrections (P2)**

Listed as a known issue in `docs/plan/README.md`. The accountant cannot correct those trips from the screen, which delays closing.

### AUD-23
**Idempotency key can stick; request body is unbounded (P3)**

- **Evidence:** the key is claimed before processing and released only on error: `backend/src/main/java/vn/anlogistics/tms/shared/web/IdempotencyFilter.java:82-125`. If the process dies in between, retries get a conflict until the record expires. The body is read fully into memory at line 80, and `infra/Caddyfile` sets no size limit.
- **Impact:** a rare, confusing "duplicate" error, and memory pressure from a logged-in user.

### AUD-24
**Branch scope is not applied (P3, deferred)**

`backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java:46` always uses company scope. The owner deferred this because the client has one yard (Đ-46). It must be done before a second branch opens.

### AUD-25
**Oversized classes and pages (P3)**

`TripStore.java` has 1,245 lines, `OrderStore.java` 837, `StatementStore.java` 627, `DriverStopActions.java` 611; `VehiclesPage.tsx` 777, `OrderFormPage.tsx` 713, `DriversPage.tsx` 704. Changes there are harder to review.

### AUD-26
**Documentation drift (P3)**

`CLAUDE.md` says the tracking page is not built, while `backend/src/main/java/vn/anlogistics/tms/notification/application/GetTrackingPageUseCase.java` exists. Automated agents rely on that file, so drift leads to wrong work.

### AUD-27
**No frontend coverage gate; very large PRs (P3)**

No coverage threshold was found in the frontend configuration. `docs/danh-gia/2026-12-13-danh-gia-tong-the.md` records PRs of about 7,000 to 11,000 added lines against a 400-line convention.

### AUD-28
**Session identifiers stored in clear text (P3)**

`backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java:123-131` stores the session's primary identifier in `identity.user_sessions`. Someone with read access to the database or a backup may be able to relate it to live sessions. Whether it is enough to hijack one is `NEEDS_VERIFICATION`.

## Security controls review

| Area | Assessment | Evidence |
| --- | --- | --- |
| Authentication | Good. Argon2id, one error message for every failure. Gaps: AUD-07, AUD-19 | `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java` |
| Authorization | Strong. Casbin by permission code; the build fails if a use case has no marker; permissions are tested per role | `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java` |
| Row visibility | Drivers see only their own trips (BR-19). Branch scope missing: AUD-24 | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java` |
| Tenant isolation | The queries reviewed filter by `company_id`; there is no database-level row security. Acceptable for one company; revisit before a second | `backend/src/main/resources/db/migration/` |
| SQL injection | No concatenation of user values was seen; queries use named parameters | `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java` |
| XSS | React escaping, a strict script policy and a project ban on raw HTML. `style-src` still allows inline styles for antd | `infra/Caddyfile:56` |
| CSRF | Token cookie and header, `SameSite=Lax` | `frontend/packages/api-client/src/client.ts` |
| Input validation | Bean validation and refusal of unknown fields | `backend/src/main/resources/application.yaml:35` |
| Rate limits | Login 20 per minute per IP; tracking page 30 per minute per IP and per code | `backend/src/main/java/vn/anlogistics/tms/notification/application/TrackingRateLimiter.java` |
| Brute force | Account lock after five failures; see AUD-19 for its cost | `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java` |
| Secrets | Kept in SSM and never in Terraform state; gitleaks in CI; `infra/.env` is not tracked by Git | `infra/terraform/modules/tms-env/config.tf` |
| Uploads | Key ownership, size, file signature and checksum are checked on the server | `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ProofObjectVerifier.java` |
| Transport headers | HSTS, no framing, forwarded headers cleaned | `infra/Caddyfile:50-65` |
| Location privacy | Samples kept only during a shift and with consent; retention jobs exist | `backend/src/main/java/vn/anlogistics/tms/execution/application/LocationSamplesEventHandler.java` |
| Public links | 22-character random codes, expiry, revocation, codes masked in logs | `backend/src/main/java/vn/anlogistics/tms/notification/domain/TrackingCode.java`, `infra/Caddyfile:11` |
| Audit log | Append-only trigger and revoked rights; AUD-20 weakens it | `backend/src/main/resources/db/migration/V202612011300__audit_create_audit_log.sql` |
| Payment security | Not applicable: no payment data is processed | – |

## Reliability review

| Failure mode | Protection today | Residual risk |
| --- | --- | --- |
| Duplicate order | Idempotency key with a request hash | AUD-23 |
| Same order point on two trips | Unique partial index `uq_stop_tasks_active` | None found |
| Same vehicle or driver on two trips | Warning only | AUD-13 |
| Duplicate driver event | `eventId` uniqueness | None found |
| Duplicate payment, refund or wallet entry | Not applicable: these do not exist | – |
| Lost state transition | Row lock, version check, state machine, outbox | AUD-14 |
| Concurrent edits | 409 `VERSION_CONFLICT` | None found |
| Network loss on the phone | Local queue, ordered replay | AUD-03, AUD-04 |
| Third party down | Push failures are logged and do not break the trip; Redis is optional | AUD-06, AUD-17 |
| Partial transaction | One transaction per action; events written with the change | None found |
| Notification failure | In-app record plus the "not seen" alert | AUD-06 |
| Event listener failure | Ten retries and an alarm | AUD-18 |
| Database loss | WAL archiving and full backups, designed | AUD-02, AUD-21 |
| Deployment failure | Previous release is kept; health check | Short downtime per deployment |
