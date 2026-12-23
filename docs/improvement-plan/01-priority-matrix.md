# 01 · Priority Matrix

## 1. Method

**Priority** follows the harm to the business. Technical risk does not lower a priority; it decides how much proof a task needs.

| Priority | Rule |
| --- | --- |
| P0 | Production cannot work, or proof of delivery is lost |
| P1 | Field data, safety or statements can be wrong or lost in normal use, or the pilot cannot start |
| P2 | Wrong result in a less common case, or work that must be done by hand |
| P3 | Comfort, maintenance, or no need today |

**Business impact** is the harm if the task is not done. **Technical risk** is the danger of the change itself: `High` means that data, locks or logins of all users are touched. A high-risk task needs a second reviewer, a rehearsal on staging, and a described way back.

Impact and risk are judgements from the audit evidence, not measurements.

## 2. Is every improvement a real problem?

Every proposal was checked before it became a task.

- **Code re-read:** the relevant code was read again for this plan at `b7704bb`.
- **Audit evidence:** taken from the audit, not read again line by line.
- **Project status:** shown by the project's own status board (for example "nothing applied on AWS").

"Waits" means that the problem is real, but the solution needs an answer.

| Proposal | Checked by | Verdict | Note, change against the audit | Tasks |
| --- | --- | --- | --- | --- |
| [IMP-001](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) |
| [IMP-002](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed | Split into CI and after deployment | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings), [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) |
| [IMP-003](../project-audit/13-implementation-backlog.md) | Project status | Confirmed | Alarm and rollback rehearsal separated | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment), [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) |
| [IMP-004](../project-audit/13-implementation-backlog.md) | Project status | Confirmed | – | [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) |
| [IMP-005](../project-audit/13-implementation-backlog.md) | Project status | Confirmed | – | [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) |
| [IMP-006](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Camera fix does not wait for staging | [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview), [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) |
| [IMP-007](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) |
| [IMP-008](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Split into back-off and isolation | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off), [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) |
| [IMP-009](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) |
| [IMP-010](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Four tasks. The client log only writes to the server log, so a real intake is needed | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event), [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed), [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout), [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) |
| [IMP-011](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Five tasks | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period), [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office), [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) |
| [IMP-012](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Storage, screen and supplementary line separated | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed), [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| [IMP-013](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Two tasks | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production), [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) |
| [IMP-014](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed, waits | Provider unknown: choose, build, compare | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface), [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider), [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) |
| [IMP-015](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed | – | [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) |
| [IMP-016](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | The driver app never reads `mustChangePassword` | [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) |
| [IMP-017](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed | Two tasks | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races), [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) |
| [IMP-018](../project-audit/13-implementation-backlog.md) | Project status | Confirmed | – | [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) |
| [IMP-019](../project-audit/13-implementation-backlog.md) | Project status | Conditional | Outside the first release (DEC-12), so lowered to P2 | [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved), [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved), [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) |
| [IMP-020](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed, waits | Missing screen for the licence number added | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting), [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) |
| [IMP-021](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed, waits | – | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) |
| [IMP-022](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Reproduced in SQL. Before the pilot | [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) |
| [IMP-023](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) |
| [IMP-024](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Reproduced in SQL | [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) |
| [IMP-025](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Together with DR-04 | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) |
| [IMP-026](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) |
| [IMP-027](../project-audit/13-implementation-backlog.md) | Code re-read | Partly | Time limits now; moving the calls only if the load test shows a need | [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool), [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) |
| [IMP-028](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) |
| [IMP-029](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Two tasks | [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts), [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) |
| [IMP-030](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) |
| [IMP-031](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed, waits | – | [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) |
| [IMP-032](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | The filter is in `TripStore`; the audit had left the place open | [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) |
| [IMP-033](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Two tasks | [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash), [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) |
| [IMP-034](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed, low | Only together with other changes | [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes), [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) |
| [IMP-035](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | – | [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) |
| [IMP-036](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Two tasks | [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code), [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) |
| [IMP-037](../project-audit/13-implementation-backlog.md) | Code re-read | Conditional | Only one branch today | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips), [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) |
| [IMP-038](../project-audit/13-implementation-backlog.md) | Audit evidence | Unproven | First check whether the stored value can be misused | [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) |
| [IMP-039](../project-audit/13-implementation-backlog.md) | Project status | Conditional | Template missing | [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) |
| [IMP-040](../project-audit/13-implementation-backlog.md) | Audit evidence | Confirmed, waits | – | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) |
| [IMP-041](../project-audit/13-implementation-backlog.md) | Code re-read | Confirmed | Form and table already hold coordinates | [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form), [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) |
| [IMP-042](../project-audit/13-implementation-backlog.md) | Audit evidence | Deferred | No need with 7 trucks | [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver) |
| [IMP-043](../project-audit/13-implementation-backlog.md) | Audit evidence | Deferred | The client has not asked for it | [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) |
| [IMP-044](../project-audit/13-implementation-backlog.md) | Project status | Confirmed, waits | Raised to P1: the pilot cannot start without data | [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations), [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) |
| [IMP-045](../project-audit/13-implementation-backlog.md) | Project status | Confirmed | – | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| [DR-01](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | Reproduced in SQL | [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes), [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops), [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check), [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) |
| [DR-02](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift), [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) |
| [DR-03](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | Recorded first, supplementary line later | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed), [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| [DR-04](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check), [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency), [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) |
| [DR-05](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) |
| [DR-06](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) |
| [DR-07](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) |
| [DR-08](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) |
| [DR-09](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | Reproduced in SQL | [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock), [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) |
| [DR-10](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) |
| [DR-11](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) |
| [DR-12](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started), [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) |
| [DR-13](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver), [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) |
| [DR-14](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) |
| [DR-15](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) |
| [DR-16](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | Raised to P2, because it feeds the statement | [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) |
| [DR-17](../project-audit/14-business-scenario-validation.md) | Audit evidence | Confirmed | – | [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) |
| [DR-18](../project-audit/14-business-scenario-validation.md) | Audit evidence | Confirmed | – | [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) |
| [DR-19](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) |
| [DR-20](../project-audit/14-business-scenario-validation.md) | Code re-read | Confirmed | – | [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off), [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) |
| [DR-21](../project-audit/14-business-scenario-validation.md) | Audit evidence | Partly | Only the issue types and the fact calculation; the rest shows no harm | [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock), [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) |
| [DR-22](../project-audit/14-business-scenario-validation.md) | Audit evidence | Confirmed | Warning only; no start dates | [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) |

## 3. Quick wins

Small tasks without dependency or open decision, and with real effect: [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production), [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions), [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off), [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops), [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift), [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty), [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app), [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order), [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview), [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch), [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value), [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page), [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts), [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool).

## 4. Order of all tasks

Sorted by gate, then priority, then dependencies. Within a gate, a task may start as soon as its dependencies are done.

| # | Task | Title | Priority | Impact | Risk | Size | Gate | Status |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) | Use S3 in the AWS profile and refuse local storage in production | P0 | High | Low | S | G0 | TODO |
| 2 | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | CI test that starts the app from the generated server settings | P0 | High | Low | M | G0 | TODO |
| 3 | [ENG-003](03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) | Upload and export check after every deployment | P0 | Medium | Low | S | G1 | TODO |
| 4 | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) | First staging environment and deployment | P0 | High | Medium | L | G1 | BLOCKED (DEC-01) |
| 5 | [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) | Alarm delivery and rollback rehearsal | P0 | High | Low | S | G1 | TODO |
| 6 | [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) | Restore drill on staging | P0 | High | Medium | M | G1 | TODO |
| 7 | [ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) | Collect the written client and owner decisions | P1 | High | Low | S | G1 | TODO |
| 8 | [ENG-008](03-engineering-backlog.md#eng-008--driver-app-classify-sync-errors-and-back-off) | Driver app: classify sync errors and back off | P1 | High | Low | S | G1 | TODO |
| 9 | [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) | Return skipped stops to planning when a trip completes | P1 | High | Medium | M | G1 | TODO |
| 10 | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) | Server: accept SOS outside an open shift | P1 | High | Low | S | G1 | TODO |
| 11 | [ENG-102](03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) | Server intake for events that cannot be processed | P1 | Medium | Medium | M | G1 | TODO |
| 12 | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) | Concurrency test helper; assignment and cancellation races | P1 | Medium | Low | M | G1 | TODO |
| 13 | [ENG-111](03-engineering-backlog.md#eng-111--nightly-consistency-check) | Nightly consistency check | P1 | Medium | Low | M | G1 | TODO |
| 14 | [ENG-201](03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) | Password screen in the driver app | P1 | High | Low | S | G1 | TODO |
| 15 | [ENG-206](03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) | Fix the blank camera preview | P1 | High | Low | S | G1 | TODO |
| 16 | [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations) | Import tool for customers, parties and locations | P1 | High | Low | M | G1 | BLOCKED (DEC-18) |
| 17 | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) | Legal review of licence rules, waybill, retention and hosting | P1 | High | Medium | M | G1 | BLOCKED (DEC-16) |
| 18 | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | Driver app: isolate a refused event | P1 | High | Medium | M | G1 | TODO |
| 19 | [ENG-014](03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) | Driver app: SOS button always available, with an honest result | P1 | High | Low | S | G1 | TODO |
| 20 | [ENG-104](03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) | Office screen for undelivered driver events | P1 | Medium | Medium | M | G1 | TODO |
| 21 | [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) | Import of trucks, drivers and recurring orders | P1 | High | Low | M | G1 | BLOCKED (DEC-18) |
| 22 | [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) | Enforce the password change on the server | P1 | High | Medium | S | G1 | TODO |
| 23 | [ENG-504](03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) | Require an explicit state for every integration in production | P1 | High | Low | S | G1 | TODO |
| 24 | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) | Server: isolate failures per driver event | P1 | High | Medium | M | G1 | TODO |
| 25 | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) | Local queue version 2 with an owner per event | P1 | High | High | M | G1 | TODO |
| 26 | [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) | Handle photos that can never be uploaded | P1 | High | Medium | M | G1 | TODO |
| 27 | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) | SOS duty list, enforced hotline and night rehearsal | P1 | High | Low | S | G1 | BLOCKED (DEC-11) |
| 28 | [ENG-103](03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) | Driver app: hand over failed events and unblock logout | P1 | High | Medium | S | G1 | TODO |
| 29 | [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) | Load test and query plans with one year of data | P1 | High | Low | M | G1 | TODO |
| 30 | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | Trials on every phone model in use | P1 | High | Low | M | G1 | TODO |
| 31 | [ENG-012](03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops) | Warn the driver before completing with skipped stops | P2 | Medium | Low | S | G1 | TODO |
| 32 | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) | Follow-up when a trip with goods on board is cancelled | P2 | High | Medium | M | G1 | TODO |
| 33 | [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) | Goods not ready counts as a failed pickup | P2 | Medium | High | M | G1 | TODO |
| 34 | [ENG-301](03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) | Ask for new warnings again at dispatch | P2 | Medium | Low | S | G1 | TODO |
| 35 | [ENG-502](03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts) | Same login answer time for unknown and known accounts | P2 | Medium | Low | S | G1 | TODO |
| 36 | [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) | Time limits for storage calls and an explicit connection pool | P2 | Medium | Medium | S | G1 | TODO |
| 37 | [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) | Lock truck, trailer and driver while assigning | P2 | Medium | Medium | S | G1 | TODO |
| 38 | [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | Lock orders while planning and check them again at dispatch | P2 | High | Medium | M | G1 | TODO |
| 39 | [ENG-514](03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) | Bring the guidance in line with the code | P3 | Low | Low | S | G1 | TODO |
| 40 | [ENG-606](03-engineering-backlog.md#eng-606--coverage-threshold-for-sync-and-form-code) | Coverage threshold for sync and form code | P3 | Low | Low | S | G1 | TODO |
| 41 | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface) | Choose the GPS provider interface | P1 | High | Low | S | G2 | BLOCKED (DEC-14) |
| 42 | [ENG-401](03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) | Record data that arrives after a period was closed | P1 | High | Medium | M | G2 | TODO |
| 43 | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) | Track pending corrections in settlement; allow rejection after closing | P1 | High | Medium | M | G2 | TODO |
| 44 | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) | Concurrency tests for closing, correction and duplicate batches | P1 | Medium | Low | M | G2 | TODO |
| 45 | [ENG-402](03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) | List, notify and resolve discrepancies | P1 | High | Low | M | G2 | TODO |
| 46 | [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) | Adapter for the real GPS provider | P1 | High | Medium | M | G2 | BLOCKED (DEC-14) |
| 47 | [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period) | Readiness report for a period | P1 | High | Medium | M | G2 | TODO |
| 48 | [ENG-309](03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) | Compare GPS distance with the odometer for a week | P1 | High | Low | S | G2 | TODO |
| 49 | [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) | Closing requires acknowledgement of the findings | P1 | High | Medium | S | G2 | TODO |
| 50 | [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office) | Closing dialog in the office | P1 | High | Low | S | G2 | TODO |
| 51 | [ENG-116](03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) | Keep a missing loading party empty | P2 | Medium | Low | S | G2 | TODO |
| 52 | [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) | Measure corrections from the original value | P2 | High | Low | S | G2 | TODO |
| 53 | [ENG-411](03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) | Find every completed trip on the correction page | P2 | Medium | Low | S | G2 | TODO |
| 54 | [ENG-110](03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) | One component for recalculating billable facts, under a lock | P2 | High | Medium | M | G2 | TODO |
| 55 | [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) | Approval when a corrected time changes the business date | P2 | High | Low | S | G2 | TODO |
| 56 | [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) | Readiness: unfinished redeliveries and data anomalies | P2 | Medium | Medium | M | G2 | TODO |
| 57 | [ENG-412](03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) | Say that trip km is shared between orders | P3 | Medium | Low | S | G2 | TODO |
| 58 | [ENG-513](03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) | Office screen for the company's licence data | P3 | Low | Low | S | G2 | TODO |
| 59 | [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) | Pilot beside the present process | P1 | High | Medium | L | G3 | TODO |
| 60 | [ENG-204](03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) | Late cancellation of a partly delivered order | P2 | Medium | Low | S | G3 | TODO |
| 61 | [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started) | Alert for trips that are not accepted or not started | P2 | Medium | Medium | M | G3 | TODO |
| 62 | [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) | Tell the office when a driver with open trips is suspended | P2 | Medium | Medium | M | G3 | TODO |
| 63 | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) | Billable rules on the contract | P2 | Medium | Medium | M | G3 | BLOCKED (DEC-13) |
| 64 | [ENG-506](03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) | Replay events that used up their retries | P2 | Medium | Low | M | G3 | TODO |
| 65 | [ENG-112](03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) | Open a work item for each inconsistency | P2 | Medium | Low | S | G3 | TODO |
| 66 | [ENG-205](03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) | Late cancellation after a trip transfer | P2 | Medium | Low | S | G3 | TODO |
| 67 | [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) | Map pin for one-off addresses | P2 | Medium | Medium | M | G3 | BLOCKED (DEC-21) |
| 68 | [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) | Raw and billable quantities in the statement | P2 | Medium | High | M | G3 | BLOCKED (DEC-13) |
| 69 | [ENG-305](03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) | Resolve a sync conflict in favour of the driver | P2 | Medium | High | L | G3 | TODO |
| 70 | [ENG-505](03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) | Show the state of integrations to administrators | P2 | Medium | Low | S | G3 | TODO |
| 71 | [ENG-306](03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) | Conflict dialog in the office | P2 | Medium | Low | M | G3 | TODO |
| 72 | [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) | Supplementary line for work finished after closing | P2 | Medium | High | L | G3 | TODO |
| 73 | [ENG-507](03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) | Run migrations in a separate job | P2 | Medium | High | M | G3 | TODO |
| 74 | [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) | Backup copy outside the account | P2 | High | Medium | M | G3 | BLOCKED (DEC-15) |
| 75 | [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) | Record the real end of a shift | P3 | Medium | Medium | S | G3 | TODO |
| 76 | [ENG-208](03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form) | Extract the point editor of the order form | P3 | Low | Medium | S | G3 | TODO |
| 77 | [ENG-503](03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) | Count failed logins per source before locking the account | P2 | Medium | Medium | M | G4 | TODO |
| 78 | [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) | Price lists with validity dates (only if approved) | P2 | Medium | High | L | G4 | BLOCKED (DEC-12) |
| 79 | [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) | Calculate amounts when closing (only if approved) | P2 | High | High | L | G4 | BLOCKED (DEC-12) |
| 80 | [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) | Export for Misa AMIS | P2 | Medium | Medium | M | G4 | BLOCKED (DEC-17) |
| 81 | [ENG-603](03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) | Verify photos before opening the transaction | P2 | Medium | Medium | M | G4 | TODO |
| 82 | [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) | Manual price adjustments with approval (only if approved) | P2 | Medium | Medium | M | G4 | BLOCKED (DEC-12) |
| 83 | [ENG-113](03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) | Put "start without accepting" into the trip state machine | P3 | Low | Low | S | G4 | TODO |
| 84 | [ENG-117](03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) | One tested source for issue types on phone and server | P3 | Low | Low | S | G4 | TODO |
| 85 | [ENG-310](03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off) | Show when the waiting list is cut off | P3 | Low | Low | S | G4 | TODO |
| 86 | [ENG-311](03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) | Move fixed targets and the 750 kg limit to settings | P3 | Low | Low | S | G4 | TODO |
| 87 | [ENG-413](03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) | Warn when a billing setting changes in an open period | P3 | Low | Low | S | G4 | TODO |
| 88 | [ENG-509](03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) | Store session identifiers as hashes | P3 | Low | Medium | M | G4 | TODO |
| 89 | [ENG-510](03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) | Release idempotency keys after a crash | P3 | Low | Medium | S | G4 | TODO |
| 90 | [ENG-511](03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) | Limit the request size at the proxy | P3 | Low | Low | S | G4 | TODO |
| 91 | [ENG-607](03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) | Measure the first load and split routes if needed | P3 | Low | Medium | S | G4 | TODO |
| 92 | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) | Branch scope for orders and trips | P3 | Low | High | M | G4 | BLOCKED (DEC-20) |
| 93 | [ENG-114](03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) | One work item for two simultaneous SOS copies | P3 | Low | Low | S | G4 | TODO |
| 94 | [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) | Alert for stops that will miss their time window | P3 | Low | Medium | M | G4 | TODO |
| 95 | [ENG-605](03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) | Split the largest admin pages | P3 | Low | Medium | M | G4 | TODO |
| 96 | [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) | Branch scope for board, map, reports and exports | P3 | Low | High | M | G4 | BLOCKED (DEC-20) |
| 97 | [ENG-604](03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) | Split the largest backend classes | P3 | Low | Medium | M | G4 | TODO |
| 98 | [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver) | Ranked suggestions for truck and driver | P3 | Low | Medium | M | G4 | BLOCKED (DEC-20) |
| 99 | [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) | Record of damage claims | P3 | Low | Medium | M | G4 | BLOCKED (DEC-20) |
