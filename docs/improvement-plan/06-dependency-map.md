# 06 · Dependency Map

## 1. Critical path

The longest chain to the end of the pilot has 6 steps:

[ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) → [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) → [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) → [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) → [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) → [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process)

The chain is a count of steps, not of working days. ENG-515 may start before its settlement tasks are finished; they are needed for the first closing. In practice the outside contributions decide the date: the AWS account (DEC-01), the client's data (DEC-18), the legal answers (DEC-16) and the GPS provider (DEC-14). Ask for them now.

**Tasks that hold back the most others** (direct and indirect): [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) (18), [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) (13), [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) (12), [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) (12), [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) (11), [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) (11), [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) (10), [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) (10), [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) (9), [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) (8).

## 2. Tasks that can start now

40 tasks have no dependency and no open decision:

- **Platform and operations:** [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions), [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts), [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account), [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries), [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes), [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash), [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy), [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code), [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool)
- **Driver app and event intake:** [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off), [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops), [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed), [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server), [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app), [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview), [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code)
- **Dispatch and orders:** [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes), [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift), [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races), [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check), [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine), [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift), [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled), [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup), [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order), [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form), [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch), [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started), [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended), [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off), [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings), [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed)
- **Settlement:** [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty), [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed), [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value), [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page), [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders), [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period)

## 3. Outside dependencies

| Contribution | Needed for |
| --- | --- |
| DEC-01 · Owner: AWS account, domain, budget; permission to apply | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) |
| DEC-11 · Client: Who is on duty for SOS, who is the substitute, which hotline? | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) |
| DEC-12 · Client: Pricing inside or outside the first release | [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved), [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved), [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) |
| DEC-13 · Client: Free waiting time, late cancellation, vain journeys, km shared between orders | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) |
| DEC-14 · Client: GPS provider, its interface and credentials | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface), [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) |
| DEC-15 · Owner: Cost of a backup copy outside the account | [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) |
| DEC-16 · Adviser: Licence table, waybill fields, retention, hosting place | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) |
| DEC-17 · Client: Import template of Misa AMIS | [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) |
| DEC-18 · Client: Files with customers, locations, trucks, drivers and routes | [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations), [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) |
| DEC-20 · Client: Second branch, claims record, assignment suggestions: needed, and when? | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips), [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports), [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver), [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) |
| DEC-21 · Owner: Vietmap key and published map tiles | [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) |

## 4. Graphs

An arrow means "must be finished before". Tasks without an arrow in their line are not drawn.

### Platform and operations

```mermaid
flowchart LR
  ENG001["001 Use S3 in the AWS profile and refuse local …"]
  ENG002["002 CI test that starts the app from the …"]
  ENG003["003 Upload and export check after every …"]
  ENG005["005 First staging environment and deployment"]
  ENG006["006 Alarm delivery and rollback rehearsal"]
  ENG007["007 Restore drill on staging"]
  ENG010["010 Server: isolate failures per driver event"]
  ENG011["011 Return skipped stops to planning when a …"]
  ENG014["014 Driver app: SOS button always available, …"]
  ENG015["015 SOS duty list, enforced hotline and night …"]
  ENG111["111 Nightly consistency check"]
  ENG207["207 Trials on every phone model in use"]
  ENG211["211 Import of trucks, drivers and recurring …"]
  ENG405["405 Closing requires acknowledgement of the …"]
  ENG406["406 Closing dialog in the office"]
  ENG501["501 Enforce the password change on the server"]
  ENG504["504 Require an explicit state for every …"]
  ENG505["505 Show the state of integrations to …"]
  ENG507["507 Run migrations in a separate job"]
  ENG508["508 Backup copy outside the account"]
  ENG512["512 Legal review of licence rules, waybill, …"]
  ENG513["513 Office screen for the company's licence data"]
  ENG515["515 Pilot beside the present process"]
  ENG601["601 Load test and query plans with one year of …"]
  ENG001 --> ENG002
  ENG001 --> ENG003
  ENG001 --> ENG005
  ENG002 --> ENG005
  ENG005 --> ENG006
  ENG005 --> ENG007
  ENG005 --> ENG015
  ENG014 --> ENG015
  ENG001 --> ENG504
  ENG504 --> ENG505
  ENG006 --> ENG507
  ENG007 --> ENG508
  ENG512 --> ENG513
  ENG003 --> ENG515
  ENG006 --> ENG515
  ENG007 --> ENG515
  ENG010 --> ENG515
  ENG011 --> ENG515
  ENG014 --> ENG515
  ENG015 --> ENG515
  ENG111 --> ENG515
  ENG207 --> ENG515
  ENG211 --> ENG515
  ENG405 --> ENG515
  ENG406 --> ENG515
  ENG501 --> ENG515
  ENG504 --> ENG515
  ENG512 --> ENG515
  ENG601 --> ENG515
  ENG005 --> ENG601
```

### Driver app and event intake

```mermaid
flowchart LR
  ENG005["005 First staging environment and deployment"]
  ENG008["008 Driver app: classify sync errors and back …"]
  ENG009["009 Driver app: isolate a refused event"]
  ENG010["010 Server: isolate failures per driver event"]
  ENG013["013 Server: accept SOS outside an open shift"]
  ENG014["014 Driver app: SOS button always available, …"]
  ENG101["101 Local queue version 2 with an owner per …"]
  ENG102["102 Server intake for events that cannot be …"]
  ENG103["103 Driver app: hand over failed events and …"]
  ENG104["104 Office screen for undelivered driver events"]
  ENG105["105 Handle photos that can never be uploaded"]
  ENG201["201 Password screen in the driver app"]
  ENG206["206 Fix the blank camera preview"]
  ENG207["207 Trials on every phone model in use"]
  ENG501["501 Enforce the password change on the server"]
  ENG601["601 Load test and query plans with one year of …"]
  ENG602["602 Time limits for storage calls and an …"]
  ENG603["603 Verify photos before opening the transaction"]
  ENG008 --> ENG009
  ENG009 --> ENG010
  ENG013 --> ENG014
  ENG009 --> ENG101
  ENG101 --> ENG103
  ENG102 --> ENG103
  ENG102 --> ENG104
  ENG009 --> ENG105
  ENG005 --> ENG207
  ENG103 --> ENG207
  ENG105 --> ENG207
  ENG201 --> ENG207
  ENG206 --> ENG207
  ENG201 --> ENG501
  ENG010 --> ENG603
  ENG601 --> ENG603
  ENG602 --> ENG603
```

### Dispatch and orders

```mermaid
flowchart LR
  ENG005["005 First staging environment and deployment"]
  ENG013["013 Server: accept SOS outside an open shift"]
  ENG104["104 Office screen for undelivered driver events"]
  ENG106["106 Concurrency test helper; assignment and …"]
  ENG108["108 Lock truck, trailer and driver while …"]
  ENG109["109 Lock orders while planning and check them …"]
  ENG111["111 Nightly consistency check"]
  ENG112["112 Open a work item for each inconsistency"]
  ENG114["114 One work item for two simultaneous SOS …"]
  ENG204["204 Late cancellation of a partly delivered …"]
  ENG205["205 Late cancellation after a trip transfer"]
  ENG208["208 Extract the point editor of the order form"]
  ENG209["209 Map pin for one-off addresses"]
  ENG210["210 Import tool for customers, parties and …"]
  ENG211["211 Import of trucks, drivers and recurring …"]
  ENG302["302 Alert for trips that are not accepted or …"]
  ENG303["303 Alert for stops that will miss their time …"]
  ENG305["305 Resolve a sync conflict in favour of the …"]
  ENG306["306 Conflict dialog in the office"]
  ENG307["307 Choose the GPS provider interface"]
  ENG308["308 Adapter for the real GPS provider"]
  ENG309["309 Compare GPS distance with the odometer for …"]
  ENG504["504 Require an explicit state for every …"]
  ENG515["515 Pilot beside the present process"]
  ENG604["604 Split the largest backend classes"]
  ENG605["605 Split the largest admin pages"]
  ENG606["606 Coverage threshold for sync and form code"]
  ENG701["701 Branch scope for orders and trips"]
  ENG702["702 Branch scope for board, map, reports and …"]
  ENG703["703 Ranked suggestions for truck and driver"]
  ENG704["704 Record of damage claims"]
  ENG106 --> ENG108
  ENG106 --> ENG109
  ENG111 --> ENG112
  ENG013 --> ENG114
  ENG106 --> ENG114
  ENG204 --> ENG205
  ENG208 --> ENG209
  ENG210 --> ENG211
  ENG302 --> ENG303
  ENG104 --> ENG305
  ENG109 --> ENG305
  ENG305 --> ENG306
  ENG307 --> ENG308
  ENG504 --> ENG308
  ENG005 --> ENG309
  ENG308 --> ENG309
  ENG108 --> ENG604
  ENG109 --> ENG604
  ENG606 --> ENG605
  ENG701 --> ENG702
  ENG515 --> ENG703
  ENG515 --> ENG704
```

### Settlement

```mermaid
flowchart LR
  ENG106["106 Concurrency test helper; assignment and …"]
  ENG107["107 Concurrency tests for closing, correction …"]
  ENG110["110 One component for recalculating billable …"]
  ENG116["116 Keep a missing loading party empty"]
  ENG401["401 Record data that arrives after a period was …"]
  ENG402["402 List, notify and resolve discrepancies"]
  ENG403["403 Track pending corrections in settlement; …"]
  ENG404["404 Readiness report for a period"]
  ENG405["405 Closing requires acknowledgement of the …"]
  ENG406["406 Closing dialog in the office"]
  ENG407["407 Readiness: unfinished redeliveries and data …"]
  ENG408["408 Supplementary line for work finished after …"]
  ENG409["409 Measure corrections from the original value"]
  ENG410["410 Approval when a corrected time changes the …"]
  ENG414["414 Billable rules on the contract"]
  ENG415["415 Raw and billable quantities in the statement"]
  ENG416["416 Price lists with validity dates only if …"]
  ENG417["417 Calculate amounts when closing only if …"]
  ENG418["418 Manual price adjustments with approval …"]
  ENG419["419 Export for Misa AMIS"]
  ENG106 --> ENG107
  ENG106 --> ENG110
  ENG401 --> ENG402
  ENG402 --> ENG404
  ENG403 --> ENG404
  ENG404 --> ENG405
  ENG404 --> ENG406
  ENG404 --> ENG407
  ENG402 --> ENG408
  ENG407 --> ENG408
  ENG409 --> ENG410
  ENG116 --> ENG415
  ENG414 --> ENG415
  ENG414 --> ENG416
  ENG405 --> ENG417
  ENG415 --> ENG417
  ENG416 --> ENG417
  ENG417 --> ENG418
  ENG405 --> ENG419
```

## 5. Files changed by several tasks

These tasks are independent in content, but conflict in Git. Do them one after another, in the order shown.

| File | Tasks |
| --- | --- |
| `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java` | [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch), [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning), [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page), [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer), [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window), [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) |
| `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java` | [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes), [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled), [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started), [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended), [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) |
| `frontend/apps/driver/src/sync/syncEngine.ts` | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off), [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event), [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded), [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) |
| `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java` | [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started), [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings), [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period), [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) |
| `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java` | [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty), [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java` | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed), [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java` | [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed), [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies), [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators), [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) |
| `frontend/apps/driver/src/App.tsx` | [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app), [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result), [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) |
| `.github/workflows/pr.yml` | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings), [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code), [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) |
| `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java` | [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch), [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning), [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) |
| `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java` | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled), [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order), [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) |
| `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java` | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value), [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) |
| `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java` | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period), [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) |
| `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java` | [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders), [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved), [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) |
| `backend/src/main/resources/application-aws.yaml` | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production), [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) |
| `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java` | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value), [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) |
| `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java` | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches), [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) |
| `frontend/apps/admin/src/features/platform/SettingsPage.tsx` | [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data), [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators), [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) |
| `frontend/apps/admin/src/features/settlement/LinesTable.tsx` | [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty), [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) |
| `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx` | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing), [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) |
| `frontend/apps/driver/src/db/driverDb.ts` | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event), [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) |
| `frontend/apps/driver/src/screens/SyncStatusBar.tsx` | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event), [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) |
| `infra/bin/render-env.sh` | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production), [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider), [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) |
| `infra/bin/smoke.sh` | [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment), [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal), [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) |
| `infra/tests/app-smoke.test.sh` | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings), [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment), [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) |

## 6. All dependencies

| Task | Title | Depends on | Decision | Needed by |
| --- | --- | --- | --- | --- |
| [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | Use S3 in the AWS profile and refuse local storage in production | – | – | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings), [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment), [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment), [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) |
| [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | CI test that starts the app from the generated server settings | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | – | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) |
| [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) | Upload and export check after every deployment | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) | Collect the written client and owner decisions | – | – | – |
| [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | First staging environment and deployment | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | DEC-01 | [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal), [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging), [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal), [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use), [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week), [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) |
| [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) | Alarm delivery and rollback rehearsal | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | – | [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) | Restore drill on staging | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | – | [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) | Driver app: classify sync errors and back off | – | – | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) |
| [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | Driver app: isolate a refused event | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) | – | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event), [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) |
| [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) | Server: isolate failures per driver event | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process), [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) |
| [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) | Return skipped stops to planning when a trip completes | – | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops) | Warn the driver before completing with skipped stops | – | – | – |
| [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) | Server: accept SOS outside an open shift | – | – | [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result), [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) |
| [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) | Driver app: SOS button always available, with an honest result | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) | – | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) | SOS duty list, enforced hotline and night rehearsal | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment), [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) | DEC-11 | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) | Local queue version 2 with an owner per event | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | – | [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) |
| [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | Server intake for events that cannot be processed | – | – | [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout), [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) |
| [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) | Driver app: hand over failed events and unblock logout | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | – | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) |
| [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) | Office screen for undelivered driver events | [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | – | [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) |
| [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) | Handle photos that can never be uploaded | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | – | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) |
| [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | Concurrency test helper; assignment and cancellation races | – | – | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches), [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning), [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch), [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock), [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) |
| [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) | Concurrency tests for closing, correction and duplicate batches | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | – | – |
| [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) | Lock truck, trailer and driver while assigning | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | – | [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) |
| [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | Lock orders while planning and check them again at dispatch | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | – | [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver), [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) |
| [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) | One component for recalculating billable facts, under a lock | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | – | – |
| [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | Nightly consistency check | – | – | [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) | Open a work item for each inconsistency | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | – | – |
| [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) | Put "start without accepting" into the trip state machine | – | – | – |
| [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) | One work item for two simultaneous SOS copies | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift), [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | – | – |
| [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) | Record the real end of a shift | – | – | – |
| [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) | Keep a missing loading party empty | – | – | [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) |
| [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) | One tested source for issue types on phone and server | – | – | – |
| [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) | Password screen in the driver app | – | – | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use), [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) |
| [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) | Follow-up when a trip with goods on board is cancelled | – | – | – |
| [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) | Goods not ready counts as a failed pickup | – | – | – |
| [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) | Late cancellation of a partly delivered order | – | – | [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) |
| [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) | Late cancellation after a trip transfer | [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) | – | – |
| [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) | Fix the blank camera preview | – | – | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) |
| [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | Trials on every phone model in use | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment), [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout), [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded), [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app), [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form) | Extract the point editor of the order form | – | – | [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) |
| [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) | Map pin for one-off addresses | [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form) | DEC-21 | – |
| [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations) | Import tool for customers, parties and locations | – | DEC-18 | [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) |
| [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) | Import of trucks, drivers and recurring orders | [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations) | DEC-18 | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) | Ask for new warnings again at dispatch | – | – | – |
| [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started) | Alert for trips that are not accepted or not started | – | – | [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) |
| [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) | Alert for stops that will miss their time window | [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started) | – | – |
| [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) | Tell the office when a driver with open trips is suspended | – | – | – |
| [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) | Resolve a sync conflict in favour of the driver | [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events), [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | – | [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) |
| [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) | Conflict dialog in the office | [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) | – | – |
| [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface) | Choose the GPS provider interface | – | DEC-14 | [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) |
| [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) | Adapter for the real GPS provider | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface), [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | DEC-14 | [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) |
| [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) | Compare GPS distance with the odometer for a week | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment), [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) | – | – |
| [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off) | Show when the waiting list is cut off | – | – | – |
| [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) | Move fixed targets and the 750 kg limit to settings | – | – | – |
| [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | Record data that arrives after a period was closed | – | – | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) |
| [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) | List, notify and resolve discrepancies | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | – | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) | Track pending corrections in settlement; allow rejection after closing | – | – | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) |
| [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | Readiness report for a period | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies), [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) | – | [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office), [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) |
| [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) | Closing requires acknowledgement of the findings | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | – | [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved), [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office) | Closing dialog in the office | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) | Readiness: unfinished redeliveries and data anomalies | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | – | [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) | Supplementary line for work finished after closing | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies), [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) | – | – |
| [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) | Measure corrections from the original value | – | – | [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) |
| [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) | Approval when a corrected time changes the business date | [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) | – | – |
| [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) | Find every completed trip on the correction page | – | – | – |
| [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) | Say that trip km is shared between orders | – | – | – |
| [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) | Warn when a billing setting changes in an open period | – | – | – |
| [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | Billable rules on the contract | – | DEC-13 | [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement), [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) |
| [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) | Raw and billable quantities in the statement | [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty), [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | DEC-13 | [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) |
| [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) | Price lists with validity dates (only if approved) | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | DEC-12 | [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) |
| [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) | Calculate amounts when closing (only if approved) | [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement), [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) | DEC-12 | [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) |
| [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) | Manual price adjustments with approval (only if approved) | [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) | DEC-12 | – |
| [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) | Export for Misa AMIS | [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) | DEC-17 | – |
| [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) | Enforce the password change on the server | [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts) | Same login answer time for unknown and known accounts | – | – | – |
| [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) | Count failed logins per source before locking the account | – | – | – |
| [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | Require an explicit state for every integration in production | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | – | [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider), [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) | Show the state of integrations to administrators | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | – | – |
| [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) | Replay events that used up their retries | – | – | – |
| [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) | Run migrations in a separate job | [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) | – | – |
| [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) | Backup copy outside the account | [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) | DEC-15 | – |
| [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) | Store session identifiers as hashes | – | – | – |
| [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) | Release idempotency keys after a crash | – | – | – |
| [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) | Limit the request size at the proxy | – | – | – |
| [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) | Legal review of licence rules, waybill, retention and hosting | – | DEC-16 | [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) | Office screen for the company's licence data | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) | – | – |
| [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) | Bring the guidance in line with the code | – | – | – |
| [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | Pilot beside the present process | [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment), [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal), [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging), [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event), [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes), [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result), [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal), [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check), [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use), [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders), [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office), [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server), [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production), [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting), [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) | – | [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver), [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) |
| [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) | Load test and query plans with one year of data | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process), [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) |
| [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) | Time limits for storage calls and an explicit connection pool | – | – | [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) |
| [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) | Verify photos before opening the transaction | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event), [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data), [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) | – | – |
| [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) | Split the largest backend classes | [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning), [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | – | – |
| [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) | Split the largest admin pages | [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) | – | – |
| [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) | Coverage threshold for sync and form code | – | – | [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) |
| [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) | Measure the first load and split routes if needed | – | – | – |
| [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) | Branch scope for orders and trips | – | DEC-20 | [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) |
| [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) | Branch scope for board, map, reports and exports | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) | DEC-20 | – |
| [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver) | Ranked suggestions for truck and driver | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | DEC-20 | – |
| [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) | Record of damage claims | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | DEC-20 | – |

## 7. Traceability

Each row connects a finding with its improvement, task, tests and acceptance criteria. The same finding can lead to several tasks. IDs of tests and criteria are explained in [03](03-engineering-backlog.md); short forms such as `TC-010-I1…I2` mean a range.

### Audit findings

| Finding | Improvement | Engineering task | Test cases | Acceptance criteria |
| --- | --- | --- | --- | --- |
| [AUD-01](../project-audit/07-security-and-reliability-audit.md#aud-01) | IMP-001 | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | TC-001-U1…U3 | AC-001-1…2 |
|  | IMP-002 | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | TC-002-I1…I2 | AC-002-1…2 |
|  | IMP-002 | [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) | TC-003-I1 | AC-003-1…2 |
| [AUD-02](../project-audit/07-security-and-reliability-audit.md#aud-02) | IMP-003 | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | TC-005-I1, TC-005-E1 | AC-005-1…2 |
|  | IMP-003 | [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) | TC-006-I1 | AC-006-1…2 |
|  | IMP-004 | [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) | TC-007-I1 | AC-007-1…2 |
|  | IMP-006 | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | TC-207-E1 | AC-207-1…2 |
|  | IMP-045 | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | TC-515-E1 | AC-515-1…2 |
|  | IMP-005 | [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) | TC-601-I1 | AC-601-1…2 |
| [AUD-03](../project-audit/07-security-and-reliability-audit.md#aud-03) | IMP-008 | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) | TC-008-U1…U2 | AC-008-1…2 |
|  | IMP-008 | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | TC-009-U1…U3, TC-009-E1 | AC-009-1…2 |
|  | IMP-007 | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) | TC-010-U1, TC-010-I1…I2 | AC-010-1…2 |
|  | IMP-009 | [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) | TC-105-U1…U3, TC-105-E1 | AC-105-1…2 |
| [AUD-04](../project-audit/07-security-and-reliability-audit.md#aud-04) | IMP-010 | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) | TC-101-U1…U3, TC-101-E1 | AC-101-1…2 |
|  | IMP-010 | [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | TC-102-U1, TC-102-I1…I3 | AC-102-1…2 |
|  | IMP-010 | [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) | TC-103-U1…U2, TC-103-E1 | AC-103-1 |
|  | IMP-010 | [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) | TC-104-U1, TC-104-I1, TC-104-E1 | AC-104-1 |
| [AUD-05](../project-audit/07-security-and-reliability-audit.md#aud-05) | IMP-012 | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | TC-401-U1, TC-401-I1…I2 | AC-401-1…2 |
|  | IMP-012 | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) | TC-402-U1, TC-402-I1, TC-402-E1 | AC-402-1 |
|  | IMP-011 | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) | TC-403-U1, TC-403-I1…I2 | AC-403-1 |
|  | IMP-011 | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | TC-404-U1, TC-404-I1 | AC-404-1…2 |
|  | IMP-011 | [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) | TC-405-U1, TC-405-I1 | AC-405-1 |
| [AUD-06](../project-audit/07-security-and-reliability-audit.md#aud-06) | IMP-014 | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface) | Review of the document | AC-307-1 |
|  | IMP-014 | [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) | TC-308-U1, TC-308-I1 | AC-308-1 |
|  | IMP-013 | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | TC-504-U1, TC-504-I1 | AC-504-1 |
|  | IMP-013 | [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) | TC-505-U1, TC-505-I1 | AC-505-1 |
| [AUD-07](../project-audit/07-security-and-reliability-audit.md#aud-07) | IMP-016 | [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) | TC-201-U1, TC-201-E1 | AC-201-1 |
|  | IMP-015 | [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) | TC-501-U1, TC-501-I1, TC-501-E1 | AC-501-1 |
| [AUD-08](../project-audit/07-security-and-reliability-audit.md#aud-08) | IMP-017 | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | TC-106-I1…I2 | AC-106-1…2 |
|  | IMP-017 | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) | TC-107-I1…I2 | AC-107-1 |
| [AUD-09](../project-audit/07-security-and-reliability-audit.md#aud-09) | IMP-018 | [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) | Review of the document | AC-004-1…2 |
|  | IMP-040 | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | TC-414-U1, TC-414-I1 | AC-414-1 |
|  | IMP-019 | [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) | TC-416-U1, TC-416-I1 | AC-416-1 |
|  | IMP-045 | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | TC-515-E1 | AC-515-1…2 |
| [AUD-10](../project-audit/07-security-and-reliability-audit.md#aud-10) | IMP-020 | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) | TC-512-U1 | AC-512-1 |
| [AUD-11](../project-audit/07-security-and-reliability-audit.md#aud-11) | IMP-021 | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) | TC-015-I1, TC-015-E1 | AC-015-1 |
| [AUD-12](../project-audit/07-security-and-reliability-audit.md#aud-12) | IMP-006 | [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) | TC-206-U1, TC-206-E1 | AC-206-1 |
| [AUD-13](../project-audit/07-security-and-reliability-audit.md#aud-13) | IMP-017 | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | TC-106-I1…I2 | AC-106-1…2 |
|  | IMP-022 | [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) | TC-108-I1…I2 | AC-108-1 |
|  | Remedy in DR-01, DR-04, DR-09 | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | TC-111-I1…I2 | AC-111-1…2 |
| [AUD-14](../project-audit/07-security-and-reliability-audit.md#aud-14) | IMP-017 | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | TC-106-I1…I2 | AC-106-1…2 |
|  | IMP-024 | [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | TC-109-I1…I2 | AC-109-1 |
|  | Remedy in DR-01, DR-04, DR-09 | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | TC-111-I1…I2 | AC-111-1…2 |
| [AUD-15](../project-audit/07-security-and-reliability-audit.md#aud-15) | IMP-025 | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) | TC-202-U1, TC-202-I1, TC-202-E1 | AC-202-1 |
| [AUD-16](../project-audit/07-security-and-reliability-audit.md#aud-16) | IMP-026 | [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) | TC-409-U1, TC-409-I1 | AC-409-1 |
| [AUD-17](../project-audit/07-security-and-reliability-audit.md#aud-17) | IMP-027 | [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) | TC-602-U1, TC-602-I1 | AC-602-1 |
|  | IMP-027 | [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) | TC-603-U1, TC-603-I1 | AC-603-1 |
| [AUD-18](../project-audit/07-security-and-reliability-audit.md#aud-18) | IMP-028 | [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) | TC-506-U1, TC-506-I1 | AC-506-1 |
| [AUD-19](../project-audit/07-security-and-reliability-audit.md#aud-19) | IMP-029 | [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts) | TC-502-U1 | AC-502-1 |
|  | IMP-029 | [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) | TC-503-U1, TC-503-I1 | AC-503-1 |
| [AUD-20](../project-audit/07-security-and-reliability-audit.md#aud-20) | IMP-030 | [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) | TC-507-I1 | AC-507-1 |
| [AUD-21](../project-audit/07-security-and-reliability-audit.md#aud-21) | IMP-031 | [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) | TC-508-I1 | AC-508-1 |
| [AUD-22](../project-audit/07-security-and-reliability-audit.md#aud-22) | IMP-032 | [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) | TC-411-U1, TC-411-I1 | AC-411-1 |
| [AUD-23](../project-audit/07-security-and-reliability-audit.md#aud-23) | IMP-033 | [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) | TC-510-I1 | AC-510-1 |
|  | IMP-033 | [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) | TC-511-I1 | AC-511-1 |
| [AUD-24](../project-audit/07-security-and-reliability-audit.md#aud-24) | IMP-037 | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) | TC-701-U1, TC-701-I1 | AC-701-1 |
|  | IMP-037 | [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) | TC-702-I1 | AC-702-1 |
| [AUD-25](../project-audit/07-security-and-reliability-audit.md#aud-25) | IMP-034 | [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) | TC-604-I1 | AC-604-1…2 |
|  | IMP-034 | [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) | TC-605-U1 | AC-605-1 |
| [AUD-26](../project-audit/07-security-and-reliability-audit.md#aud-26) | IMP-035 | [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) | Review of the document | AC-514-1 |
| [AUD-27](../project-audit/07-security-and-reliability-audit.md#aud-27) | IMP-036 | [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) | TC-606-I1 | AC-606-1 |
|  | IMP-036 | [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) | TC-607-U1, TC-607-E1 | AC-607-1 |
| [AUD-28](../project-audit/07-security-and-reliability-audit.md#aud-28) | IMP-038 | [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) | TC-509-U1, TC-509-I1 | AC-509-1 |

### Findings of the deep domain review

| Finding | Improvement | Engineering task | Test cases | Acceptance criteria |
| --- | --- | --- | --- | --- |
| [DR-01](../project-audit/14-business-scenario-validation.md#dr-01) | Remedy in DR-01 | [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) | TC-011-U1, TC-011-I1…I2, TC-011-E1 | AC-011-1…2 |
|  | Remedy in DR-01 | [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops) | TC-012-U1…U2 | AC-012-1 |
|  | Remedy in DR-01, DR-04, DR-09 | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | TC-111-I1…I2 | AC-111-1…2 |
|  | Remedy in DR-01, DR-04 | [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) | TC-112-I1 | AC-112-1 |
| [DR-02](../project-audit/14-business-scenario-validation.md#dr-02) | Remedy in DR-02 | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) | TC-013-U1…U2, TC-013-I1 | AC-013-1 |
|  | Remedy in DR-02 | [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) | TC-014-U1…U2, TC-014-E1 | AC-014-1…2 |
| [DR-03](../project-audit/14-business-scenario-validation.md#dr-03) | IMP-012 | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | TC-401-U1, TC-401-I1…I2 | AC-401-1…2 |
|  | IMP-011 | [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) | TC-407-U1, TC-407-I1 | AC-407-1 |
|  | IMP-012 | [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) | TC-408-U1, TC-408-I1, TC-408-E1 | AC-408-1 |
| [DR-04](../project-audit/14-business-scenario-validation.md#dr-04) | Remedy in DR-01, DR-04, DR-09 | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | TC-111-I1…I2 | AC-111-1…2 |
|  | Remedy in DR-01, DR-04 | [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) | TC-112-I1 | AC-112-1 |
|  | IMP-025 | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) | TC-202-U1, TC-202-I1, TC-202-E1 | AC-202-1 |
| [DR-05](../project-audit/14-business-scenario-validation.md#dr-05) | Remedy in DR-05 | [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) | TC-203-U1…U2, TC-203-I1, TC-203-E1 | AC-203-1 |
| [DR-06](../project-audit/14-business-scenario-validation.md#dr-06) | Remedy in DR-06 | [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) | TC-204-U1, TC-204-I1 | AC-204-1 |
| [DR-07](../project-audit/14-business-scenario-validation.md#dr-07) | Remedy in DR-07 | [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) | TC-205-U1, TC-205-I1 | AC-205-1 |
| [DR-08](../project-audit/15-state-machine-review.md#dr-08) | IMP-011 | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) | TC-403-U1, TC-403-I1…I2 | AC-403-1 |
| [DR-09](../project-audit/16-concurrency-and-consistency-review.md#dr-09) | Remedy in DR-09, DR-21 | [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) | TC-110-U1, TC-110-I1 | AC-110-1…2 |
|  | Remedy in DR-01, DR-04, DR-09 | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | TC-111-I1…I2 | AC-111-1…2 |
| [DR-10](../project-audit/17-business-rules-review.md#dr-10) | Remedy in DR-10 | [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) | TC-410-U1 | AC-410-1 |
| [DR-11](../project-audit/14-business-scenario-validation.md#dr-11) | Remedy in DR-11 | [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) | TC-304-U1, TC-304-I1 | AC-304-1 |
| [DR-12](../project-audit/14-business-scenario-validation.md#dr-12) | Remedy in DR-12 | [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started) | TC-302-U1, TC-302-I1 | AC-302-1 |
|  | Remedy in DR-12 | [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) | TC-303-U1, TC-303-I1 | AC-303-1 |
| [DR-13](../project-audit/15-state-machine-review.md#dr-13) | Remedy in DR-13 | [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) | TC-305-U1, TC-305-I1…I2, TC-305-E1 | AC-305-1…2 |
|  | Remedy in DR-13 | [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) | TC-306-U1, TC-306-E1 | AC-306-1 |
| [DR-14](../project-audit/16-concurrency-and-consistency-review.md#dr-14) | Remedy in DR-14 | [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) | TC-114-I1 | AC-114-1 |
| [DR-15](../project-audit/17-business-rules-review.md#dr-15) | Remedy in DR-15 | [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) | TC-115-U1…U2 | AC-115-1 |
| [DR-16](../project-audit/17-business-rules-review.md#dr-16) | Remedy in DR-16 | [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) | TC-116-U1…U2 | AC-116-1 |
| [DR-17](../project-audit/17-business-rules-review.md#dr-17) | Remedy in DR-17 | [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) | TC-412-U1 | AC-412-1 |
| [DR-18](../project-audit/17-business-rules-review.md#dr-18) | IMP-011 | [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) | TC-407-U1, TC-407-I1 | AC-407-1 |
| [DR-19](../project-audit/15-state-machine-review.md#dr-19) | Remedy in DR-19 | [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) | TC-113-U1 | AC-113-1 |
| [DR-20](../project-audit/17-business-rules-review.md#dr-20) | Remedy in DR-20 | [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off) | TC-310-I1 | AC-310-1 |
|  | Remedy in DR-20 | [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) | TC-311-U1 | AC-311-1 |
| [DR-21](../project-audit/17-business-rules-review.md#dr-21) | Remedy in DR-09, DR-21 | [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) | TC-110-U1, TC-110-I1 | AC-110-1…2 |
|  | Remedy in DR-21 | [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) | TC-117-U1…U2 | AC-117-1 |
| [DR-22](../project-audit/17-business-rules-review.md#dr-22) | Remedy in DR-22 | [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) | TC-413-U1 | AC-413-1 |

### Business gaps

GAP-17, GAP-23 and GAP-24 have no task on purpose; see [00](00-overview.md#boundaries).

| Finding | Improvement | Engineering task | Test cases | Acceptance criteria |
| --- | --- | --- | --- | --- |
| [GAP-01](../project-audit/03-feature-gap-analysis.md#gap-01--proof-of-delivery-in-production) | IMP-001 | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | TC-001-U1…U3 | AC-001-1…2 |
|  | IMP-002 | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | TC-002-I1…I2 | AC-002-1…2 |
|  | IMP-002 | [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) | TC-003-I1 | AC-003-1…2 |
|  | IMP-006 | [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) | TC-206-U1, TC-206-E1 | AC-206-1 |
| [GAP-02](../project-audit/03-feature-gap-analysis.md#gap-02--offline-sync-that-cannot-jam) | IMP-008 | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) | TC-008-U1…U2 | AC-008-1…2 |
|  | IMP-008 | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | TC-009-U1…U3, TC-009-E1 | AC-009-1…2 |
|  | IMP-007 | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) | TC-010-U1, TC-010-I1…I2 | AC-010-1…2 |
|  | IMP-010 | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) | TC-101-U1…U3, TC-101-E1 | AC-101-1…2 |
|  | IMP-010 | [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | TC-102-U1, TC-102-I1…I3 | AC-102-1…2 |
|  | IMP-010 | [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) | TC-103-U1…U2, TC-103-E1 | AC-103-1 |
|  | IMP-010 | [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) | TC-104-U1, TC-104-I1, TC-104-E1 | AC-104-1 |
|  | IMP-009 | [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) | TC-105-U1…U3, TC-105-E1 | AC-105-1…2 |
| [GAP-03](../project-audit/03-feature-gap-analysis.md#gap-03--pricing) | IMP-019 | [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) | TC-416-U1, TC-416-I1 | AC-416-1 |
|  | IMP-019 | [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) | TC-417-U1, TC-417-I1 | AC-417-1 |
|  | IMP-019 | [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) | TC-418-U1, TC-418-I1 | AC-418-1 |
| [GAP-04](../project-audit/03-feature-gap-analysis.md#gap-04--invoicing-and-accounting-export) | IMP-039 | [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) | TC-419-U1, TC-419-E1 | AC-419-1 |
| [GAP-05](../project-audit/03-feature-gap-analysis.md#gap-05--gps-device-feed) | IMP-014 | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface) | Review of the document | AC-307-1 |
|  | IMP-014 | [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) | TC-308-U1, TC-308-I1 | AC-308-1 |
|  | IMP-014 | [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) | Review of the document | AC-309-1 |
| [GAP-06](../project-audit/03-feature-gap-analysis.md#gap-06--push-delivery) | IMP-006 | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | TC-207-E1 | AC-207-1…2 |
|  | IMP-013 | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | TC-504-U1, TC-504-I1 | AC-504-1 |
| [GAP-07](../project-audit/03-feature-gap-analysis.md#gap-07--address-search-and-map-pin) | IMP-041 | [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) | TC-209-U1, TC-209-E1 | AC-209-1 |
| [GAP-08](../project-audit/03-feature-gap-analysis.md#gap-08--safe-period-closing) | IMP-012 | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | TC-401-U1, TC-401-I1…I2 | AC-401-1…2 |
|  | IMP-012 | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) | TC-402-U1, TC-402-I1, TC-402-E1 | AC-402-1 |
|  | IMP-011 | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | TC-404-U1, TC-404-I1 | AC-404-1…2 |
|  | IMP-011 | [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) | TC-405-U1, TC-405-I1 | AC-405-1 |
|  | IMP-011 | [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office) | TC-406-U1, TC-406-E1 | AC-406-1 |
| [GAP-09](../project-audit/03-feature-gap-analysis.md#gap-09--password-lifecycle) | IMP-016 | [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) | TC-201-U1, TC-201-E1 | AC-201-1 |
|  | IMP-015 | [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) | TC-501-U1, TC-501-I1, TC-501-E1 | AC-501-1 |
| [GAP-10](../project-audit/03-feature-gap-analysis.md#gap-10--double-booking-of-vehicles-and-drivers) | IMP-022 | [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) | TC-108-I1…I2 | AC-108-1 |
|  | IMP-023 | [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) | TC-301-U1, TC-301-I1 | AC-301-1 |
| [GAP-11](../project-audit/03-feature-gap-analysis.md#gap-11--trip-cancellation-with-goods-on-board) | IMP-025 | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) | TC-202-U1, TC-202-I1, TC-202-E1 | AC-202-1 |
| [GAP-12](../project-audit/03-feature-gap-analysis.md#gap-12--billable-rules) | IMP-040 | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | TC-414-U1, TC-414-I1 | AC-414-1 |
|  | IMP-040 | [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) | TC-415-U1, TC-415-I1 | AC-415-1 |
| [GAP-13](../project-audit/03-feature-gap-analysis.md#gap-13--customer-notifications) | IMP-003 | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | TC-005-I1, TC-005-E1 | AC-005-1…2 |
|  | IMP-013 | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | TC-504-U1, TC-504-I1 | AC-504-1 |
| [GAP-14](../project-audit/03-feature-gap-analysis.md#gap-14--assignment-suggestions-and-route-optimisation) | IMP-042 | [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver) | TC-703-U1 | AC-703-1 |
| [GAP-15](../project-audit/03-feature-gap-analysis.md#gap-15--claims-and-complaints) | IMP-043 | [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) | TC-704-U1, TC-704-I1 | AC-704-1 |
| [GAP-16](../project-audit/03-feature-gap-analysis.md#gap-16--branch-and-customer-scope) | IMP-037 | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) | TC-701-U1, TC-701-I1 | AC-701-1 |
|  | IMP-037 | [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) | TC-702-I1 | AC-702-1 |
| [GAP-18](../project-audit/03-feature-gap-analysis.md#gap-18--store-apps) | IMP-006 | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | TC-207-E1 | AC-207-1…2 |
| [GAP-19](../project-audit/03-feature-gap-analysis.md#gap-19--legal-rules-and-documents) | IMP-020 | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) | TC-512-U1 | AC-512-1 |
|  | IMP-020 | [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) | TC-513-U1, TC-513-I1 | AC-513-1 |
| [GAP-20](../project-audit/03-feature-gap-analysis.md#gap-20--sos-that-reaches-someone) | Remedy in DR-02 | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) | TC-013-U1…U2, TC-013-I1 | AC-013-1 |
|  | Remedy in DR-02 | [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) | TC-014-U1…U2, TC-014-E1 | AC-014-1…2 |
|  | IMP-021 | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) | TC-015-I1, TC-015-E1 | AC-015-1 |
| [GAP-21](../project-audit/03-feature-gap-analysis.md#gap-21--replaying-failed-events) | IMP-028 | [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) | TC-506-U1, TC-506-I1 | AC-506-1 |
| [GAP-22](../project-audit/03-feature-gap-analysis.md#gap-22--corrections) | IMP-026 | [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) | TC-409-U1, TC-409-I1 | AC-409-1 |
|  | IMP-032 | [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) | TC-411-U1, TC-411-I1 | AC-411-1 |
| [GAP-25](../project-audit/03-feature-gap-analysis.md#gap-25--importing-orders-and-master-data) | IMP-044 | [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations) | TC-210-U1, TC-210-I1 | AC-210-1…2 |
|  | IMP-044 | [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) | TC-211-U1, TC-211-I1, TC-211-E1 | AC-211-1 |

### Technical debt

| Debt | Tasks |
| --- | --- |
| TD-01 | [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) |
| TD-02 | [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form), [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) |
| TD-03 | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) |
| TD-04 | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) |
| TD-05 | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) |
| TD-06 | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races), [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) |
| TD-07 | [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) |
| TD-08 | [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) |
| TD-09 | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) |
| TD-10 | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) |
| TD-11 | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches), [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) |
| TD-12 | [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) |
| TD-13 | [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) |
| TD-14 | [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) |
| TD-15 | [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) |
| TD-16 | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) |
| TD-17 | [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) |
| TD-18 | [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) |
| TD-19 | [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) |
