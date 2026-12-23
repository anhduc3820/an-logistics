# 02 · Implementation Phases

## Why the order was adjusted

The requested phases 0 to 7 are kept, so that each subject stays in one place. Three things differ, because of this project's situation.

1. **Gates decide the order, not phase numbers.** Some settlement and security tasks must be finished before the first real closing or the first real trip. Doing the phases strictly one after another would delay the pilot by work that nobody needs yet.
2. **Phase 4 is about settlement.** The system has no payments. Pricing is listed, but stays outside the first release (DEC-12).
3. **Phase 0 contains the first staging environment and the most dangerous field defects.** Without staging, nothing about production is proven.

## Release gates

| Gate | Moment | Number of tasks | Tasks |
| --- | --- | --- | --- |
| **G0** | Before the first staging deployment | 2 | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) |
| **G1** | Before the first real trip (pilot start) | 38 | [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment), [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions), [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment), [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal), [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging), [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off), [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event), [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event), [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes), [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops), [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift), [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result), [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal), [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed), [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout), [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events), [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded), [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races), [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning), [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch), [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check), [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app), [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled), [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup), [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview), [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use), [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations), [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders), [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch), [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server), [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts), [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production), [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting), [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code), [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data), [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool), [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) |
| **G2** | Before the first real period is closed | 18 | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches), [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock), [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty), [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface), [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider), [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week), [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed), [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies), [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period), [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office), [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies), [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value), [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date), [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page), [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders), [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) |
| **G3** | Before the present process is stopped (go-live) | 18 | [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency), [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift), [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order), [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer), [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form), [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses), [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started), [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended), [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver), [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing), [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement), [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators), [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries), [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job), [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| **G4** | After go-live | 23 | [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine), [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies), [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server), [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window), [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off), [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings), [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period), [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved), [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved), [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved), [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis), [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account), [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes), [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash), [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy), [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction), [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes), [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages), [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed), [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips), [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports), [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver), [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) |

The conditions for passing each gate are in [05](05-acceptance-criteria.md#gate-criteria). `ENG-515` is the pilot itself: it starts after G1 and ends at G3.

```mermaid
flowchart LR
  G0[G0 First staging] --> G1[G1 Pilot starts]
  G1 --> G2[G2 First closing]
  G2 --> G3[G3 Go-live]
  G3 --> G4[G4 Extensions]
```

## Parallel work

Four lines of work touch mostly different files. One person takes them in this order inside each gate; more people can share them.

| Line | Tasks | Where it meets another line |
| --- | --- | --- |
| Platform and operations | 001–007, 015, 502–515, 601–602 | `application-aws.yaml`, `render-env.sh` |
| Driver app and event intake | 008–010, 012, 014, 101–105, 117, 201, 206–207, 501, 603, 606 | `syncEngine.ts`; the server part of 102 and 104 meets Dispatch |
| Dispatch and orders | 011, 013, 106, 108–109, 111–115, 202–205, 208–211, 301–311, 604–605, 607, 701–704 | `TripStore.java`, `WorkItemStore.java` |
| Settlement | 107, 110, 116, 401–419 | `CorrectionPolicy.java`, `StatementStore.java` |

Files that several tasks change are listed in [06](06-dependency-map.md#5-files-changed-by-several-tasks). Never work on two tasks for the same file at the same time.

## Release order that must be kept

| First | Then | Reason |
| --- | --- | --- |
| ENG-009 on all phones | ENG-010 on the server | Old apps jam on refused events and lose events with unknown results |
| ENG-102 on the server | ENG-103 on phones | The app needs the new endpoint |
| ENG-201 on all phones | ENG-501 on the server | Drivers with a temporary password would be locked out |
| ENG-405 and ENG-406 together | – | The old screen cannot confirm warnings |
| ENG-106 | ENG-108, ENG-109, ENG-110 | The race must be proven before the lock is added |
| New admin app, or both together | ENG-302 to ENG-304 | The screen must know the new work item types |

Before the pilot no real phone is in use, so the first and third pair may be released together. Afterwards raise `driver.min_app_version` between the two steps.

## Phases in detail

### Phase 0 · Critical defects and production blockers

**Goal:** Production can store proof, the platform has been shown to work, and field data, orders and SOS alerts are not lost.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | Use S3 in the AWS profile and refuse local storage in production | P0 | S | G0 | – | – |
| [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | CI test that starts the app from the generated server settings | P0 | M | G0 | 001 | – |
| [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) | Upload and export check after every deployment | P0 | S | G1 | 001 | – |
| [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) | Collect the written client and owner decisions | P1 | S | G1 | – | – |
| [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | First staging environment and deployment | P0 | L | G1 | 001, 002 | DEC-01 |
| [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) | Alarm delivery and rollback rehearsal | P0 | S | G1 | 005 | – |
| [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) | Restore drill on staging | P0 | M | G1 | 005 | – |
| [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) | Driver app: classify sync errors and back off | P1 | S | G1 | – | – |
| [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | Driver app: isolate a refused event | P1 | M | G1 | 008 | – |
| [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) | Server: isolate failures per driver event | P1 | M | G1 | 009 | – |
| [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) | Return skipped stops to planning when a trip completes | P1 | M | G1 | – | – |
| [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops) | Warn the driver before completing with skipped stops | P2 | S | G1 | – | – |
| [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) | Server: accept SOS outside an open shift | P1 | S | G1 | – | – |
| [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) | Driver app: SOS button always available, with an honest result | P1 | S | G1 | 013 | – |
| [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) | SOS duty list, enforced hotline and night rehearsal | P1 | S | G1 | 005, 014 | DEC-11 |

**Finished when:**

- ENG-001 to ENG-003, ENG-005 to ENG-007 are `DONE` with evidence
- One refused event no longer blocks a phone
- Skipped stops return to planning; an SOS is accepted at any time

### Phase 1 · Business correctness and data integrity

**Goal:** Every driver action reaches the office under the right name, and parallel work cannot damage the plan.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) | Local queue version 2 with an owner per event | P1 | M | G1 | 009 | – |
| [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | Server intake for events that cannot be processed | P1 | M | G1 | – | – |
| [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) | Driver app: hand over failed events and unblock logout | P1 | S | G1 | 101, 102 | – |
| [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) | Office screen for undelivered driver events | P1 | M | G1 | 102 | – |
| [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) | Handle photos that can never be uploaded | P1 | M | G1 | 009 | – |
| [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | Concurrency test helper; assignment and cancellation races | P1 | M | G1 | – | – |
| [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) | Concurrency tests for closing, correction and duplicate batches | P1 | M | G2 | 106 | – |
| [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) | Lock truck, trailer and driver while assigning | P2 | S | G1 | 106 | – |
| [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | Lock orders while planning and check them again at dispatch | P2 | M | G1 | 106 | – |
| [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) | One component for recalculating billable facts, under a lock | P2 | M | G2 | 106 | – |
| [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | Nightly consistency check | P1 | M | G1 | – | – |
| [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) | Open a work item for each inconsistency | P2 | S | G3 | 111 | – |
| [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) | Put "start without accepting" into the trip state machine | P3 | S | G4 | – | – |
| [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) | One work item for two simultaneous SOS copies | P3 | S | G4 | 013, 106 | – |
| [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) | Record the real end of a shift | P3 | S | G3 | – | – |
| [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) | Keep a missing loading party empty | P2 | S | G2 | – | – |
| [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) | One tested source for issue types on phone and server | P3 | S | G4 | – | – |

**Finished when:**

- No event is sent under another user, and none disappears without a record
- The race tests T-05 to T-08 pass 20 times in a row
- The five consistency checks report 0 on the data of the end-to-end suite

### Phase 2 · Core logistics workflows

**Goal:** Unusual but normal cases of daily work end in a clear state.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) | Password screen in the driver app | P1 | S | G1 | – | – |
| [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) | Follow-up when a trip with goods on board is cancelled | P2 | M | G1 | – | – |
| [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) | Goods not ready counts as a failed pickup | P2 | M | G1 | – | – |
| [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) | Late cancellation of a partly delivered order | P2 | S | G3 | – | – |
| [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) | Late cancellation after a trip transfer | P2 | S | G3 | 204 | – |
| [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) | Fix the blank camera preview | P1 | S | G1 | – | – |
| [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | Trials on every phone model in use | P1 | M | G1 | 005, 103, 105, 201, 206 | – |
| [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form) | Extract the point editor of the order form | P3 | S | G3 | – | – |
| [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) | Map pin for one-off addresses | P2 | M | G3 | 208 | DEC-21 |
| [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations) | Import tool for customers, parties and locations | P1 | M | G1 | – | DEC-18 |
| [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) | Import of trucks, drivers and recurring orders | P1 | M | G1 | 210 | DEC-18 |

**Finished when:**

- Every loaded order of a cancelled trip has a next step
- All phone models passed the trials
- The client approved the imported data

### Phase 3 · Dispatch and real-time

**Goal:** The dispatcher learns about problems early and can resolve them.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) | Ask for new warnings again at dispatch | P2 | S | G1 | – | – |
| [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started) | Alert for trips that are not accepted or not started | P2 | M | G3 | – | – |
| [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) | Alert for stops that will miss their time window | P3 | M | G4 | 302 | – |
| [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) | Tell the office when a driver with open trips is suspended | P2 | M | G3 | – | – |
| [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) | Resolve a sync conflict in favour of the driver | P2 | L | G3 | 104, 109 | – |
| [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) | Conflict dialog in the office | P2 | M | G3 | 305 | – |
| [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface) | Choose the GPS provider interface | P1 | S | G2 | – | DEC-14 |
| [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) | Adapter for the real GPS provider | P1 | M | G2 | 307, 504 | DEC-14 |
| [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) | Compare GPS distance with the odometer for a week | P1 | S | G2 | 005, 308 | – |
| [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off) | Show when the waiting list is cut off | P3 | S | G4 | – | – |
| [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) | Move fixed targets and the 750 kg limit to settings | P3 | S | G4 | – | – |

**Finished when:**

- A conflict can be resolved in both directions
- Positions of all trucks arrive for one working week

### Phase 4 · Settlement and financial consistency

**Goal:** A closed statement is complete, or its gaps are known and accepted.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | Record data that arrives after a period was closed | P1 | M | G2 | – | – |
| [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) | List, notify and resolve discrepancies | P1 | M | G2 | 401 | – |
| [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) | Track pending corrections in settlement; allow rejection after closing | P1 | M | G2 | – | – |
| [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | Readiness report for a period | P1 | M | G2 | 402, 403 | – |
| [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) | Closing requires acknowledgement of the findings | P1 | S | G2 | 404 | – |
| [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office) | Closing dialog in the office | P1 | S | G2 | 404 | – |
| [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) | Readiness: unfinished redeliveries and data anomalies | P2 | M | G2 | 404 | – |
| [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) | Supplementary line for work finished after closing | P2 | L | G3 | 402, 407 | – |
| [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) | Measure corrections from the original value | P2 | S | G2 | – | – |
| [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) | Approval when a corrected time changes the business date | P2 | S | G2 | 409 | – |
| [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) | Find every completed trip on the correction page | P2 | S | G2 | – | – |
| [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) | Say that trip km is shared between orders | P3 | S | G2 | – | – |
| [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) | Warn when a billing setting changes in an open period | P3 | S | G4 | – | – |
| [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | Billable rules on the contract | P2 | M | G3 | – | DEC-13 |
| [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) | Raw and billable quantities in the statement | P2 | M | G3 | 116, 414 | DEC-13 |
| [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) | Price lists with validity dates (only if approved) | P2 | L | G4 | 414 | DEC-12 |
| [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) | Calculate amounts when closing (only if approved) | P2 | L | G4 | 405, 415, 416 | DEC-12 |
| [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) | Manual price adjustments with approval (only if approved) | P2 | M | G4 | 417 | DEC-12 |
| [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) | Export for Misa AMIS | P2 | M | G4 | 405 | DEC-17 |

**Finished when:**

- No period with findings closes without a recorded acknowledgement
- Every late change is visible within one minute
- One real period agrees with the manual statement

### Phase 5 · Security and operational reliability

**Goal:** Access, secrets, recovery and legal questions are ready for real use.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) | Enforce the password change on the server | P1 | S | G1 | 201 | – |
| [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts) | Same login answer time for unknown and known accounts | P2 | S | G1 | – | – |
| [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) | Count failed logins per source before locking the account | P2 | M | G4 | – | – |
| [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | Require an explicit state for every integration in production | P1 | S | G1 | 001 | – |
| [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) | Show the state of integrations to administrators | P2 | S | G3 | 504 | – |
| [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) | Replay events that used up their retries | P2 | M | G3 | – | – |
| [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) | Run migrations in a separate job | P2 | M | G3 | 006 | – |
| [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) | Backup copy outside the account | P2 | M | G3 | 007 | DEC-15 |
| [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) | Store session identifiers as hashes | P3 | M | G4 | – | – |
| [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) | Release idempotency keys after a crash | P3 | S | G4 | – | – |
| [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) | Limit the request size at the proxy | P3 | S | G4 | – | – |
| [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) | Legal review of licence rules, waybill, retention and hosting | P1 | M | G1 | – | DEC-16 |
| [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) | Office screen for the company's licence data | P3 | S | G2 | 512 | – |
| [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) | Bring the guidance in line with the code | P3 | S | G1 | – | – |
| [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | Pilot beside the present process | P1 | L | G3 | 003, 006, 007, 010, 011, 014, 015, 111, 207, 211, 405, 406, 501, 504, 512, 601 | – |

**Finished when:**

- No P0 or P1 task of this phase is open
- The pilot is accepted in writing

### Phase 6 · Performance and scalability

**Goal:** Capacity is measured, and slow parts cannot stop the rest.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) | Load test and query plans with one year of data | P1 | M | G1 | 005 | – |
| [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) | Time limits for storage calls and an explicit connection pool | P2 | S | G1 | – | – |
| [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) | Verify photos before opening the transaction | P2 | M | G4 | 010, 601, 602 | – |
| [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) | Split the largest backend classes | P3 | M | G4 | 108, 109 | – |
| [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) | Split the largest admin pages | P3 | M | G4 | 606 | – |
| [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) | Coverage threshold for sync and form code | P3 | S | G1 | – | – |
| [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) | Measure the first load and split routes if needed | P3 | S | G4 | – | – |

**Finished when:**

- A dated load report exists, and each missed target has a task

### Phase 7 · Advanced logistics capabilities

**Goal:** Functions for a larger company. All wait for a real need.

| Task | Title | Priority | Size | Gate | After | Decision |
| --- | --- | --- | --- | --- | --- | --- |
| [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) | Branch scope for orders and trips | P3 | M | G4 | – | DEC-20 |
| [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) | Branch scope for board, map, reports and exports | P3 | M | G4 | 701 | DEC-20 |
| [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver) | Ranked suggestions for truck and driver | P3 | M | G4 | 515 | DEC-20 |
| [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) | Record of damage claims | P3 | M | G4 | 515 | DEC-20 |

**Finished when:**

- No fixed goal. Start a task only after its decision

## Rules for changes to the database

- One migration per PR, additive first. Name: `V{yyyyMMddHHmm}__{schema}_{description}.sql`.
- Extending a CHECK: drop and add in one migration, only on small tables such as `dispatch.work_items`.
- New columns are nullable or have a constant default. No large UPDATE inside a migration.
- Removal happens one release later, when no running version uses the object.
- New unique indexes: first count existing violations with a query, and put the result into the PR.
- Views are replaced as a whole in a new migration.
- Way back: the previous app version on the new schema (rehearsed in ENG-006). There are no "down" migrations.
