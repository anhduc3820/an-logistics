# EP-013 - Late changes after a closed period

## Metadata

- ID: EP-013
- Status: ACCEPTED
- Created: 2026-12-22
- Updated: 2026-12-25
- Source: import of docs/improvement-plan (ENG-107, ENG-110, ENG-401, ENG-402)
- Base commit: 2fae69a
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 8df014d539a8
- Implementation: DONE
- Review: APPROVED

## 1. Objective

A change that arrives after closing is recorded, shown to the accountant and resolved. Parallel recalculation gives one correct result.

Out of scope: the check before closing, and the supplementary line in the next period.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Concurrency tests for closing, correction and duplicate batches | [ENG-107](../../improvement-plan/03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches): IMP-017, AUD-08, T-07, T-08, TD-06, TD-11 |
| BRQ2 | One component for recalculating billable facts, under a lock | [ENG-110](../../improvement-plan/03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock): DR-09, DR-21 |
| BRQ3 | Record data that arrives after a period was closed | [ENG-401](../../improvement-plan/03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed): IMP-012, AUD-05, DR-03, GAP-08, TD-11 |
| BRQ4 | List, notify and resolve discrepancies | [ENG-402](../../improvement-plan/03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies): IMP-012, AUD-05, GAP-08 |

## 3. Existing Implementation

Checked in round 1 of the verification, commit 2fae69a.

| Fact | Evidence | Label |
| --- | --- | --- |
| `ClosePeriodUseCase` and all settlement listeners take one advisory lock per company; `driver_events.id` is the primary key against duplicates. | `ClosePeriodUseCase.java:66`, `StatementStore.java:95`, `DriverEventStore.java:129` | VERIFIED |
| A correction and the closing share no lock. The trip is locked later, by an event; until then a correction is accepted. | `ApproveCorrectionUseCase.java:68`, `DispatchPeriodLockListener.java` | VERIFIED |
| `TripDistanceListener` and `CorrectionAppliedListener` repeat the logic. They read the trip first, then take `max + 1` without a lock. `saveBillableFactsIfNewer` accepts only a higher revision. | `TripDistanceListener.java:61-92`, `CorrectionAppliedListener.java:64-107`, `StatementStore.java:463` | VERIFIED |
| These two listeners are the only writers of `billable_facts`. `TripEventHandler` handles seen, accepted, rejected and acknowledged; completion reaches `execution` as `TripDistanceMeasured` (corrected: EP-013-V03). | `TripEventHandler.java`, search for `BillableFactStore` | VERIFIED |
| `SettlementLineMaterializer` returns early when the period is not `OPEN`. Four listeners reach this place, also `PaperworkStatusListener`; so does the rebuild on reopening. | `SettlementLineMaterializer.java:71-83`, `PaperworkStatusListener.java:43`, `ApproveReopenUseCase.java:81` | VERIFIED |
| `VersionDiff` already compares two statement lines field by field, for closed versions. | `VersionDiff.java:95` | VERIFIED |
| No screen shows late changes. `SettlementNotificationListener` informs about reopening requests only. | `SettlementNotificationListener.java` | VERIFIED |
| The office web shows no notifications at all: no call of `/api/v1/notifications`, no push registration; the live stream has no message for settlement. | `frontend/apps/admin/src`, `liveStream.ts` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The protections for closing and for duplicate events were only read, not proven. |
| BRQ2 | Two listeners recalculate the facts of a trip in parallel, take the same revision number, and settlement ignores the second result. Reproduced in SQL. |
| BRQ3 | Changes for a closed period are dropped with one log line. A redelivery finished after closing is lost for billing in this way. |
| BRQ4 | The accountant must see late changes and decide about them. |

## 5. Proposed Solution

Prove the races around closing, bring the calculation of billable facts into one place under a lock, then store and show discrepancies instead of dropping them.

- **Needs these plans first:** EP-006 (EP-006-T01)
- **Why these tasks belong together:** Same listeners, same tables and the same tests around closing.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-013-T01 | ENG-401 | EP-013-T03 |
| EP-013-T01 | ENG-403 | EP-014-T01 |

## 6. Technical Design

### Architecture

- **EP-013-T01:** tests only
- **EP-013-T02:** execution
- **EP-013-T03:** settlement. The comparison extends `VersionDiff`; no second one (corrected: EP-013-V06)
- **EP-013-T04:** settlement, notification, shared.events, admin

### Database changes

- **EP-013-T03:** New table `settlement.period_discrepancies` with an index on `(company_id, status, detected_at)`. Additive. New migration. At most one open row per order and period: unique index on `(period_id, order_id) where status = 'OPEN'` (corrected: EP-013-V02). Column `period_version`: the closed version that the row was compared with (corrected: EP-013-V15).

### API changes

- **EP-013-T04:** `GET /api/v1/settlement/discrepancies?status=&periodId=` (`statement.read`, paged like `/settlement/periods`) and `POST /api/v1/settlement/discrepancies/{id}/ignore` (`statement.manage`) with the body `{version, note}`. Answers: 404, 409 `VERSION_CONFLICT`, 409 `INVALID_STATE_TRANSITION` when the row is not open, 422 `REASON_REQUIRED` without a note (corrected: EP-013-V08).

### Compatibility

- **EP-013-T01:** Test code only.
- **EP-013-T02:** `BillableFactsRecorded` is unchanged.
- **EP-013-T03:** The previous version simply does not write the table.
- **EP-013-T04:** Additive.

### Transactions, concurrency and failure

- **EP-013-T01:** Listeners run after commit: wait for the outbox with the existing helper, not with a pause.
- **EP-013-T02:** Correction before the first distance; correction and distance together; two corrections together; event delivered twice. The lock must be taken before the trip is read from `dispatch`. The default isolation (read committed) then shows the last committed trip (corrected: EP-013-V01).
- **EP-013-T03:** Listeners must pass the source event; a duplicate event creates no second row; an event without a real difference creates none. One late change arrives as several events (a correction as `CorrectionApplied` and `BillableFactsRecorded`; a redelivery as `StopTaskCompleted`, `OrderCompleted`, `TripCompleted` and `BillableFactsRecorded`): they update the same open row (corrected: EP-013-V02). All writers already hold the company lock.
- **EP-013-T04:** Period reopened while a user ignores a row: 409. "Ignore" takes the company lock first, like closing and reopening. A row that changed after the user opened it gives 409 `VERSION_CONFLICT`, so nobody ignores a change that they have not seen (corrected: EP-013-V08).

### Security

- **EP-013-T03:** Changed fields contain no contact data. `StatementLineData.StopDetail` holds `recipientName`: store that it changed, never the old or new name (corrected: EP-013-V05).
- **EP-013-T04:** Company scope in SQL; audit entry for "ignore".

## 7. Implementation Tasks

### EP-013-T01 · Concurrency tests for closing, correction and duplicate batches

- Status: ACCEPTED
- Source: [ENG-107](../../improvement-plan/03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) · Settlement, execution · size M · gate G2
- Priority: P1
- Depends on: EP-006-T01
- Files: `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/CorrectionIT.java`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverEventsBatchIT.java`, `backend/src/test/java/vn/anlogistics/tms/ConcurrentTransactions.java`
- Description: The protections for closing and for duplicate events were only read, not proven.
- Implementation: Write `T-07` (approve a correction while the period closes, both orders) and `T-08` (the same batch twice in parallel). Correct behaviour that already exists becomes a permanent test; a defect becomes a note in the task that fixes it (ENG-401, ENG-403).
  - `T-07`, closing first: hold the closing transaction after its work, approve the correction, wait until the settlement listener is blocked by the held transaction, then commit. Version and working line stay equal. Without the company lock the line changes, and the test fails (corrected: EP-013-V04).
  - `T-07`, correction first: hold the approval, which has already read the trip as unlocked, close the period, then commit the approval. Today the change is only logged: the test records this, and EP-013-T03 changes the assertion to one open discrepancy (corrected: EP-013-V04).
  - AC1 is shown by "closing first" (company lock) and by `T-08` (primary key). "Correction first" has no lock to remove: it records the gap that EP-013-T03 closes (corrected: EP-013-V17).
  - `T-08`: each event runs in its own `REQUIRES_NEW` transaction, so `ConcurrentTransactions` cannot hold the batch. Hold the row lock of the trip instead, send the same `TASK_COMPLETED` batch twice, wait until both are blocked, then release. Expected: one `APPLIED`, one `DUPLICATE`, one stored event, one `StopTaskCompleted`, no `SyncConflictDetected` (corrected: EP-013-V04).
- Tests: TC-107-I1, TC-107-I2 (section 8)
- Acceptance criteria:
  - [x] EP-013-T01-AC1: Each test fails when the related lock or unique key is removed (shown once in the PR)

### EP-013-T02 · One component for recalculating billable facts, under a lock

- Status: ACCEPTED
- Source: [ENG-110](../../improvement-plan/03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) · Execution, settlement · size M · gate G2
- Priority: P2
- Depends on: EP-006-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/TripDistanceListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/BillableFactsRecorder.java` (new), `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/BillableFactStore.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListenerTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/BillableFactsRaceIT.java` (new)
- Description: Two listeners recalculate the facts of a trip in parallel, take the same revision number, and settlement ignores the second result. Reproduced in SQL.
- Implementation: Extract `BillableFactsRecorder`. It takes a transaction advisory lock for the trip first, then reads, calculates the revision, writes and publishes. Use it for distance and correction, the only two writers (corrected: EP-013-V03). Keep the revision check in settlement.
  - The recorder reads the trip (`DispatchApi.billableTrip`) and the stored facts itself, after the lock, and calculates the facts itself. Callers pass only the company, the trip, the source event, where the distance comes from (the event, or the stored facts) and whether to add the flag `edited`. They never pass finished facts: those would be calculated before the lock, and an old value could get the highest revision (corrected: EP-013-V01).
  - `upsert` refuses a stored revision that is higher (`where revision <= excluded.revision`) and fails when it wrote nothing, so that the outbox tries again (DR-09, mitigation 3) (corrected: EP-013-V01). An equal revision must be allowed: one calculation can hold the same key twice (two redelivered points of one order at one stop give two `REDELIVERY_COUNT` facts). With a strict `<` the second write fails on every retry, and the trip never gets facts. The lock, not this check, separates two calculations (corrected: EP-013-V13).
  - The recorder returns the facts; `TripDistanceListener` still publishes `DataAnomalyDetected`. Flags stay as today: only a correction adds `edited`; the line keeps its flag through `trip_snapshots.edited`.
- Tests: TC-110-U1, TC-110-I1 (section 8)
- Acceptance criteria:
  - [x] EP-013-T02-AC1: The logic for revision numbers exists in one class only
  - [x] EP-013-T02-AC2: Km in the open statement equals km in `execution` after every test

### EP-013-T03 · Record data that arrives after a period was closed

- Status: ACCEPTED
- Source: [ENG-401](../../improvement-plan/03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) · Settlement · size M · gate G2
- Priority: P1
- Depends on: EP-013-T01
- Files: `backend/src/main/resources/db/migration` (new migration), `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/OrderLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/TripLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/FactsListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/PaperworkStatusListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/VersionDiff.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/StatementLineIT.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`, `docs/03-co-so-du-lieu.md`, `docs/02-nghiep-vu.md`, `docs/dinh-chinh-dac-ta.md`
- Description: Changes for a closed period are dropped with one log line. A redelivery finished after closing is lost for billing in this way.
- Implementation: At that place, build the new line in memory, compare it with the stored one, and if it differs insert one row into `settlement.period_discrepancies`: period, order, source event ID and type, changed fields (old, new), `detected_at`, `status` (`OPEN`, `RESOLVED`, `IGNORED`), `resolved_by`, `resolved_at`, `note`, `version`. The line itself stays unchanged (Đ-43 item 4).
  - **One open row per order and period**, not one per event: the sources ask for exactly one row (TC-401-I1, TC-401-I2), but one change arrives as several events. A later event replaces the changed fields and the source event of the open row and raises `version`; `detected_at` stays. When no difference is left, the row becomes `RESOLVED`. After `IGNORED`, a new row is opened only if the changed fields differ from the ignored ones (corrected: EP-013-V02). Only an ignored row with the same `period_version` counts: after reopening and closing again, the same change is a new one (corrected: EP-013-V15).
  - **Comparison:** make the field comparison of `VersionDiff` usable for one pair of lines, and add what it does not compare today: `completedAt`, `trips`, `cancelReasonCode`, `returnOrderIds`, `factFlags`. If the lines still differ in a field without a rule, record the field name, so that nothing passes unseen (corrected: EP-013-V06).
  - **Paperwork is not a difference:** ignore `paperworkStatus` and `paperworkReceivedAt`, whatever event caused the comparison. An event that changes nothing else leaves no row. The snapshot still keeps the new status, and reopening brings it into the line. `VersionDiff` keeps showing both fields for closed versions. Write this decision into the new Đ entry (project owner, 2026-12-25; corrected: EP-013-V12).
  - **Names are not a difference:** place and vehicle type names are read from `masterdata` at rebuild time. A renamed place must not give a row for a closed period (corrected: EP-013-V07). The stored line holds no location ID, so match by what it holds: ignore `placeName` for a stop with the same `orderPointId`, and `vehicleTypeName` for the same `tripId`; do not compare `pickupPlaces` and `deliveryPlaces`, which follow from the stops. Nothing is missed: points of an order that was in a trip or was rescheduled cannot change (`UpdateOrderUseCase.java`, Đ-35), and a new attempt is a new point (corrected: EP-013-V14).
  - Keep `late_entry` of the stored line when building the new one, otherwise the flag alone gives a difference.
  - Documents: BR-24 in tab 2, the table in tab 3, and a new Đ entry, because Đ-43 item 4 says "only a warning in the log" (corrected: EP-013-V09).
- Tests: TC-401-U1, TC-401-I1, TC-401-I2 (section 8)
- Acceptance criteria:
  - [x] EP-013-T03-AC1: No event for a closed period disappears without a row or a proof that nothing changed; a change of the paperwork status alone is exempt (EP-013-V12)
  - [x] EP-013-T03-AC2: Closed versions keep their checksum in all tests

### EP-013-T04 · List, notify and resolve discrepancies

- Status: ACCEPTED
- Source: [ENG-402](../../improvement-plan/03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) · Settlement · size M · gate G2
- Priority: P1
- Depends on: EP-013-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `backend/src/main/java/vn/anlogistics/tms/shared/events/settlement`, `backend/src/main/java/vn/anlogistics/tms/notification/application/SettlementNotificationListener.java`, `frontend/apps/admin/src/features/settlement/SettlementPage.tsx`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `frontend/apps/admin/src/features/settlement/vi.ts`, `frontend/apps/admin/src/features/settlement/settlement.test.tsx`, `frontend/apps/admin/src/features/settlement/VersionsPanel.tsx`, `frontend/apps/admin/src/features/platform/vi.ts`, `frontend/packages/domain`, `frontend/e2e/settlement.spec.ts`, `backend/src/test/java/vn/anlogistics/tms/settlement/PeriodDiscrepancyIT.java` (new), `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`, `docs/07-bao-mat.md`
- Description: The accountant must see late changes and decide about them.
- Implementation: List and resolve operations. Publish `PeriodDiscrepancyDetected`; notify users with `period.close` once per period and day. Reopening a period sets its open rows to `RESOLVED` when the line is rebuilt. "Ignore" needs a note. Show a count on the settlement page.
  - The office web has no screen for notifications, so the count is what the accountant sees. Its query reloads every 30 seconds while the settlement page is open. The notification is stored as well, as for reopening requests (corrected: EP-013-V10).
  - Once per period and day: `ProcessedEventRegistry.firstTime` with an ID derived from period and business day. Publish the event for a new row and for changed fields. The title carries the period only, no customer data.
  - `ApproveReopenUseCase` sets the open rows of the period to `RESOLVED` after its rebuild, in the same transaction.
  - Audit entry `PERIOD_DISCREPANCY_IGNORED` with its label in `platform/vi.ts`; status labels in `packages/domain`; meaning of `statement.manage` extended in tab 7 (corrected: EP-013-V09).
  - Show changed fields with Vietnamese labels from `settlement/vi.ts`. The comparison of versions prints the raw field name today (`VersionsPanel.tsx:124`): use the same labels there (corrected: EP-013-V16).
- Tests: TC-402-U1, TC-402-I1, TC-402-E1 (section 8)
- Acceptance criteria:
  - [x] EP-013-T04-AC1: The accountant sees a late change at the latest one minute after it happened

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-107-I1` `T-07` in both orders: statement version and trip data agree, or a discrepancy exists once ENG-401 is merged (asserted in EP-013-T03) | integration | EP-013-T01 | CI |
| `TC-107-I2` `T-08`: every event has one row and one effect | integration | EP-013-T01 | CI |
| `TC-110-U1` The recorder produces increasing revisions and the same facts as before for the existing examples; the lock is taken before the trip is read | unit | EP-013-T02 | here |
| `TC-110-I1` `DR09`: distance and correction in parallel, and two corrections in parallel; settlement holds both changes. Two redelivered points of one order at one stop: the facts are stored and published (EP-013-V13). The test holds the lock of the trip until both listeners wait for it | integration | EP-013-T02 | CI |
| `TC-401-U1` Difference calculation: km, times, quantity, new trip; no difference for a changed paperwork status, a renamed place or `100` against `100.0`; recipient name never in the result | unit | EP-013-T03 | here |
| `TC-401-I1` Correction applied right after closing gives exactly one open row, also when delivered twice and after `BillableFactsRecorded`; the same change after "ignore" opens no new row, but does after reopening and closing again | integration | EP-013-T03 | CI |
| `TC-401-I2` `DR03`: failed delivery, closing, redelivery done: one row that names the new trip | integration | EP-013-T03 | CI |
| `TC-402-U1` Component test for list, empty list and ignore | unit | EP-013-T04 | here |
| `TC-402-I1` Notification once per day; reopening resolves; ignore without a note, with an old version and after reopening; permission matrix | integration | EP-013-T04 | CI |
| `TC-402-E1` Extend `frontend/e2e/settlement.spec.ts`: failed delivery and new attempt arranged, close, attempt entered by backfill, see the discrepancy, reopen. The failed delivery is sent through the API, as in `shortfall-failed-reschedule.spec.ts`. A correction after closing is refused with `PERIOD_CLOSED` (line 152), so it cannot be the example (corrected: EP-013-V11) | e2e or manual | EP-013-T04 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| A change of the paperwork status after closing is not a discrepancy | Decided by the project owner, 2026-12-25 (EP-013-V12) | - | - |
| "Ignore" does not remove the change: reopening rebuilds every line of the period with all data, also the ignored | VERIFIED (`ApproveReopenUseCase.java:81`) | The ignored change is in the next version; the comparison of versions shows it | - |
| ENG-107 may find defects that belong to ENG-401 or ENG-403 | ASSUMED | Note them in the plan that holds the task; ENG-403 is in another plan | Test result |

## 10. Implementation Progress

- Branch: feat/ENG-107-late-changes-after-closing
- Changed files: see [EP-013-implementation.md](../reports/EP-013-implementation.md)
- Blockers: -
- Next action: none in this plan. Merge https://github.com/anhduc3820/an-logistics/pull/120

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-25 | EP-013-T02 | `./mvnw -o test -Dtest='BillableFactsRecorderTest,CorrectionAppliedListenerTest,ArchitectureRulesTest,ModularityTests,UseCaseRulesTest'` | PASS | Tests run: 50, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T02 | `-Dit.test=BillableFactsRaceIT,CorrectionIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 5, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T01 | `-Dit.test=SettlementCloseReopenIT,DuplicateBatchRaceIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T01, EP-013-T02 | `-Dit.test=SettlementCloseReopenIT,DuplicateBatchRaceIT,BillableFactsRaceIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL), on a copy without the trip lock, the company lock in two listeners, the primary key of `driver_events`, and with a strict revision check | PASS | Failed as intended: Tests run: 7, Failures: 1, Errors: 4 (closing first, `T-08`, all three `BillableFactsRaceIT`); the two others passed |
| 2026-12-25 | EP-013-T03 | `./mvnw -o -q test -Dtest=LateChangesTest` | FAIL | Tests run: 12, Failures: 8 (expected: test written first, before the comparison existed) |
| 2026-12-25 | EP-013-T03 | `-Dit.test=SettlementCloseReopenIT,StatementLineIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T03 | `-Dit.test=RedeliveryAfterClosingIT,GoodsNotReadyIT,BillableFactsRaceIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T03, EP-013-T04 | `./mvnw -o test -Dtest='LateChangesTest,StatementListenersTest,SettlementPeriodDomainTest,StatementLineAssemblerTest,SettlementNotificationListenerTest,ArchitectureRulesTest,ModularityTests,UseCaseRulesTest'` | PASS | Tests run: 69, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T04 | `-Dit.test=PeriodDiscrepancyIT,SettlementCloseReopenIT,OpenApiExportIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 7, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T04 | `-Dit.test=EndpointPermissionIT,RedeliveryAfterClosingIT failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 949, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T04 | `npx vitest run src/features/settlement` (apps/admin) | PASS | Tests 8 passed (8) |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1165, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `pnpm verify` | PASS | exit 0; admin 129, driver 293, domain 9, ui 5, api-client 3 passed |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `-Dit.test='settlement, notification, reporting (all *IT), CorrectionIT' failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 55, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `-Dit.test='execution (all *IT)' failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 69, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T04 | Playwright `e2e/settlement.spec.ts` (TC-402-E1) | CI_PENDING | Type-checked only; needs the stack of the CI job `e2e` |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -B verify` with all `*IT` | CI_PENDING | Only the related `*IT` ran here |
| 2026-12-25 | EP-013-T03 | `./mvnw -o -q test -Dtest=LateChangesTest` | PASS | exit 0; Surefire report: tests 12, failures 0, errors 0, skipped 0 |
| 2026-12-25 | EP-013-T03 | `./mvnw -o test -Dtest='LateChangesTest,PeriodDiscrepancyRecorderTest,StatementListenersTest,SettlementPeriodDomainTest,StatementLineAssemblerTest,ArchitectureRulesTest,ModularityTests,UseCaseRulesTest'` | PASS | Tests run: 73, Failures: 0, Errors: 0, Skipped: 0 (after R01) |
| 2026-12-25 | EP-013-T04 | `npx vitest run src/features/settlement` (apps/admin) | PASS | Tests 9 passed (9) (after R02, R03) |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1170, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `pnpm verify` | PASS | exit 0; admin 130, driver 293, domain 9, ui 5, api-client 3 passed |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `-Dit.test='settlement, reporting (all *IT), CorrectionIT, OpenApiExportIT' failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 51, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `-Dit.test='RedeliveryAfterClosingIT,BillableFactsRaceIT,EndpointPermissionIT' failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 952, Failures: 0, Errors: 0, Skipped: 0 |
| 2026-12-25 | EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -o test -Dtest='LateChangesTest,PeriodDiscrepancyRecorderTest,BillableFactsRecorderTest,SettlementNotificationListenerTest'` | PASS | Tests run: 24, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS (review round 2) |
| 2026-12-25 | EP-013-T04 | `npx vitest run src/features/settlement` (apps/admin) | PASS | Tests 9 passed (9) (review round 2) |
| 2026-12-25 | EP-013-T03 | `./mvnw -o test -Dtest=LateChangesTest` | FAIL | Tests run: 16, Failures: 1 (expected: test for R06 written first) |
| 2026-12-25 | EP-013-T03 | `./mvnw -o test -Dtest='LateChangesTest,PeriodDiscrepancyRecorderTest,StatementListenersTest,SettlementPeriodDomainTest'` | PASS | Tests run: 25, Failures: 0, Errors: 0, Skipped: 0 (after R06; `LateChangesTest` 16 run) |
| 2026-12-25 | EP-013-T03 | `./mvnw -o test -Dtest=LateChangesTest` | PASS | Tests run: 16, Failures: 0, Errors: 0, Skipped: 0 (after R06, as part of the run above) |
| 2026-12-25 | EP-013-T01, EP-013-T03, EP-013-T04 | `-Dit.test='PeriodDiscrepancyIT,SettlementCloseReopenIT' failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 (after R06) |
| 2026-12-25 | EP-013-T03 | `-Dit.test='RedeliveryAfterClosingIT,StatementLineIT' failsafe:integration-test failsafe:verify` (JDK 25 container in WSL) | PASS | Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 (after R06) |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -o verify -DskipITs` | FAIL | Tests run: 1171, Failures: 1: `VietmapGeocodingProviderTest`, outside this plan, 500 ms timeout while two integration runs loaded the machine |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1171, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS (run alone, after R06) |
| 2026-12-25 | EP-013-T04 | Playwright `e2e/settlement.spec.ts` (TC-402-E1) | PASS | 23 passed, no retry: https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326047 (78fd665) |
| 2026-12-25 | EP-013-T01, EP-013-T02, EP-013-T03, EP-013-T04 | `./mvnw -B verify` with all `*IT` | PASS | Unit 1171, integration 168 (a) and 1127 (b), 0 failures: https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326037, https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019 (78fd665) |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-013-V01 | CRITICAL | CLOSED | T02 passed finished facts into the recorder: calculated before the lock, old km could win |
| EP-013-V02 | MAJOR | CLOSED | Unique key per source event gives several rows for one late change; the tests ask for one |
| EP-013-V03 | MINOR | CLOSED | `TripEventHandler` writes no billable facts; there are two writers, not three |
| EP-013-V04 | MAJOR | CLOSED | T01 gave no way to force the order of events; the helper cannot hold a driver batch |
| EP-013-V05 | MAJOR | CLOSED | `StatementLineData` does hold personal data: `recipientName` |
| EP-013-V06 | MAJOR | CLOSED | `VersionDiff` exists and was not reused; it also misses fields that T03-AC1 needs |
| EP-013-V07 | MINOR | CLOSED | Renamed places and vehicle types would give false discrepancies |
| EP-013-V08 | MAJOR | CLOSED | "Ignore" had no version, no lock and no error codes |
| EP-013-V09 | MINOR | CLOSED | Missing files: migration, OpenAPI, generated client, labels, tab 7, errata |
| EP-013-V10 | MAJOR | CLOSED | The office web shows no notifications, so T04-AC1 could not be met |
| EP-013-V11 | MINOR | CLOSED | The end-to-end example is refused by the server |
| EP-013-V12 | MAJOR | CLOSED | Paperwork that arrives after closing does not count as a discrepancy (project owner, 2026-12-25) |
| EP-013-V13 | MAJOR | CLOSED | The strict revision check of round 1 fails for ever when one calculation holds the same key twice. Condition: TC-110-I1 covers it in T02 |
| EP-013-V14 | MAJOR | CLOSED | The rule for renamed places needs a location ID that the stored line does not hold. Condition: TC-401-U1 covers it in T03 |
| EP-013-V15 | MINOR | CLOSED | An ignored change could hide the same change in a later version of the period |
| EP-013-V16 | MINOR | CLOSED | Files for tests and labels were missing; raw field names on the screen |
| EP-013-V17 | MINOR | CLOSED | T01-AC1 cannot be shown for "correction first", which has no lock |
| EP-013-R01 | MINOR | CLOSED | Two different late changes of the same stop (pallets, proofs, recipient) look equal; after "ignore" the second is not shown. No present flow reaches it |
| EP-013-R02 | MINOR | CLOSED | Volume is rounded to two decimals, so a change can look like none |
| EP-013-R03 | MINOR | CLOSED | Raw codes for handler, fact flags and cancel reason on the screen |
| EP-013-R04 | MINOR | CLOSED | The guide for the accountant does not describe discrepancies |
| EP-013-R05 | INFO | OPEN | One lookup of the customer name per row |
| EP-013-R06 | MINOR | CLOSED | An ignored redelivery comes back when its place or vehicle type is renamed, against Đ-68 point 3 |

## 13. Final Acceptance

- [x] All tasks are ACCEPTED or dropped with agreement
- [x] Every acceptance criterion is VERIFIED
- [x] CI is green: https://github.com/anhduc3820/an-logistics/actions/runs/51805822654 (78fd665)
- [x] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: project owner, 2026-12-25
