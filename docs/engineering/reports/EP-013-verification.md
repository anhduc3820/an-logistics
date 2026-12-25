# EP-013 - Verification

## Round 1 · 2026-12-25 · NEEDS_REVISION · commit 2fae69a

The work is needed and fits the architecture. One finding is CRITICAL, so a second round must confirm the corrected design. The question for the project owner (V12) was answered on the same day.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-107, 110, 401 and 402. ENG-401 contradicts itself on the number of rows (V02). BR-24 and Đ-43 item 4 must change with T03 (V09) | `docs/improvement-plan/03-engineering-backlog.md`, `docs/02-nghiep-vu.md:172`, `docs/dinh-chinh-dac-ta.md:1864` |
| 2 Existing implementation | True, except the third writer of facts (V03) and the statement about personal data (V05). None of the classes named in the plan changed since b7704bb | Section 3 of the plan; `git diff --stat b7704bb HEAD` |
| 3 Reuse | `VersionDiff` was missed (V06). Lock pattern, `ProcessedEventRegistry` and `Notifier` are reused | `VersionDiff.java:95` |
| 4 Feasibility, architecture | OK after V01. No new module call: `execution` reads `dispatch`, `notification` reads `identity`, both as today. New event in `shared.events.settlement` | `settlement/package-info.java`, existing listeners |
| 5 Database | One additive table; unique key corrected (V02). The previous version ignores the table | `V202612111100__settlement_create_statement_tables.sql` |
| 6 API | Additive. Body, paging and errors added (V08); `api/openapi.yaml` added to the files (V09) | `SettlementController.java`, `ErrorCode.java:14-24` |
| 7 Security | Permissions exist: `statement.read` for four roles, `statement.manage` for the accountant only. Recipient name excluded (V05) | `docs/07-bao-mat.md:55-58` |
| 8 Transactions, concurrency | Corrected (V01, V02, V08). The new lock is taken by listeners that hold no trip or order lock, so the lock order is kept | `TripDistanceListener.java:58-92`, `CorrectionAppliedListener.java:61-107` |
| 9 Tests | Corrected (V04, V11) | Section 8 of the plan |
| 10 Criteria | Observable. T04-AC1 was not reachable by notification (V10) | `frontend/apps/admin/src/lib/liveStream.ts` |
| 11 Tasks | T03 now waits for T01, because both change `SettlementCloseReopenIT`. T01 and T02 share no file. EP-006-T01 is REVIEW_REQUIRED, which counts as done | Plan EP-006 |

### Findings

**EP-013-V01 · CRITICAL · FIXED** – T02 defined `record(companyId, tripId, sourceEventId, facts)`. The facts come from `DispatchApi.billableTrip`, which both listeners read at their start (`TripDistanceListener.java:61`, `CorrectionAppliedListener.java:64`). With facts as a parameter this read stays before the lock. Example: listener A reads 100 km and waits; listener B writes 108 km as revision 2; A then writes 100 km as revision 3, and settlement accepts it. Effect: wrong km on the statement, the defect that the task should remove. Correction: the recorder reads and calculates after the lock; `upsert` refuses an older revision. DR-09 asks for both.

**EP-013-V02 · MAJOR · FIXED** – Unique on `(period_id, order_id, source_event_id)` gives one row per event. A correction reaches settlement twice (`TripLineListener` for `CorrectionApplied`, `FactsListener` for `BillableFactsRecorded`), a redelivery at least four times. TC-401-I1 and TC-401-I2 ask for exactly one row. Correction: one open row per order and period, updated by later events; rules for "no difference left" and for the time after "ignore". EP-014-T02 (open discrepancies of a period) and EP-020-T01 (supplement from a discrepancy) still fit.

**EP-013-V03 · MINOR · FIXED** – The plan wanted to use the recorder "for completion" in `TripEventHandler`. That class handles only `TRIP_SEEN`, `TRIP_ACCEPTED`, `TRIP_REJECTED` and `CHANGE_ACKNOWLEDGED`. A search for `BillableFactStore` finds two writers.

**EP-013-V04 · MAJOR · FIXED** – T01 named the races but not how to force them. Closing and approval share no lock, so nothing blocks between them; what blocks is the settlement listener. `ConcurrentTransactions` cannot hold a driver batch, because each event runs in `REQUIRES_NEW` (`ProcessDriverEventsBatchUseCase.java:89`). "Correction first" cannot pass before T03. Correction: a fixed order for each test, and T03 changes the assertion. For the duplicate, `existsById` runs before the handler and `insertIfAbsent` after it (`DriverEventBatchEngine.java:136-168`), so both requests must be blocked between the two.

**EP-013-V05 · MAJOR · FIXED** – The plan said that `StatementLineData` has no contact data. `StopDetail.recipientName` is there (`StatementLineData.java:86`), and tab 7 lists it as personal data. A copy in a new table would escape the rules for that data. Correction: only the fact that it changed is stored.

**EP-013-V06 · MAJOR · FIXED** – `VersionDiff.diffFields` compares the same type. It does not compare `completedAt`, `trips`, `cancelReasonCode`, `returnOrderIds` and `factFlags`, so with it alone an event could disappear without a row (T03-AC1). Correction: extend it and record unknown fields by name. Effect outside the plan: the comparison of closed versions shows the additional fields too.

**EP-013-V07 · MINOR · FIXED** – The materializer reads location and vehicle type names at rebuild time (`SettlementLineMaterializer.java:90-107`). After a rename, any later event would show a difference that did not happen.

**EP-013-V08 · MAJOR · FIXED** – "Ignore" had no `version`, although a later event can change the row while the user reads it. The company lock and the error codes were missing too.

**EP-013-V09 · MINOR · FIXED** – Added: migration, `api/openapi.yaml`, generated client, `PaperworkStatusListener`, labels, tab 7, errata log. "Đ-43g" does not exist; it is Đ-43 item 4.

**EP-013-V10 · MAJOR · FIXED** – The office web never calls `/api/v1/notifications` and registers no push; the live stream carries trips, work items and positions only. A notification alone reaches nobody. Correction: the count on the settlement page reloads every 30 seconds. Limit: the accountant must have that page open. The same gap exists today for `PERIOD_REOPEN_REQUESTED`.

**EP-013-V11 · MINOR · FIXED** – TC-402-E1 wanted to correct a trip after closing. The existing flow proves that this is refused (`frontend/e2e/settlement.spec.ts:152`). Correction: the route of DR-03, a redelivery arranged before closing.

**EP-013-V12 · MAJOR · FIXED** – `PaperworkStatusChanged` also reaches the place where late changes are dropped, and `documents` does not block receiving paperwork after closing. By the text of ENG-401 each such order gets a row. The paperwork status is not a column of the standard printed statement. Decision of the project owner, 2026-12-25: it does not count. The comparison ignores both paperwork fields; T03-AC1 and TC-401-U1 say so.

### Not checked

- No test was run and no race was executed; the statements about concurrency come from reading the code and from the SQL reproduction of DR-09 in the audit.
- TC-402-E1 was not tried: whether a redelivery can be planned and backfilled in the interface after closing is NEEDS_VERIFICATION. A search found no check of the period lock in the backfill or planning code.

## Round 2 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit 2fae69a

Checked: the corrections V01 to V12 against the code, and the changed parts of the plan. HEAD is the same commit as in round 1. Two corrections of round 1 were themselves wrong in a detail (V13, V14); both are corrected and carry a condition.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK. Differences from the source are marked and explained (V01, V02, V11, V12) | ENG-107, 110, 401, 402 in the backlog |
| 2 Existing implementation | Facts about recalculation, closing, reopening and the comparison confirmed again | `TripDistanceListener.java`, `CorrectionAppliedListener.java`, `SettlementLineMaterializer.java`, `ApproveReopenUseCase.java` |
| 3 Reuse | OK. No second comparison, no second lock pattern | `VersionDiff.java`, `StatementStore.lockCompany` |
| 4 Feasibility, architecture | OK after V13 and V14 | Below |
| 5 Database | Additive. `period_version` added (V15) | Section 6 of the plan |
| 6 API | OK. The error codes exist | `ErrorCode.java:14-24` |
| 7 Security | OK. `statement.manage` belongs to the accountant only | `docs/07-bao-mat.md` |
| 8 Transactions, concurrency | OK. `T-08` gives `DUPLICATE` as planned: the second request finds the task closed, the handler says conflict, then the insert finds the key; the conflict event is published only for a final result `CONFLICT` | `DriverStopActions.java` (`completeTask`), `DriverEventBatchEngine.java` (`processSingle`), `ProcessDriverEventsBatchUseCase.java:322` |
| 9 Tests | OK after V13 and V15 to V17 | Section 8 of the plan |
| 10 Criteria | Observable | Section 7 of the plan |
| 11 Tasks | T01 and T02 share no file and have no open dependency. EP-006-T01 is REVIEW_REQUIRED | Plan EP-006 |

### Findings

V01 to V12: CLOSED. The corrections are in the plan and agree with the code, except for the details that V13 (from V01), V14 (from V07) and V15 (from V02) now correct.

**EP-013-V13 · MAJOR · FIXED** – Round 1 asked `upsert` to write only over a lower revision and to fail otherwise. One calculation can hold the same key twice: `orderFacts` adds one `REDELIVERY_COUNT` per redelivered point with the key (order, stop, type) (`BillableFactsCalculator.java:170`), `StopPlanner` puts delivery points with the same catalogue location into one stop, `OrderFacade.billingView` returns every new attempt, and `OrderValidator` has no rule against two points at one location. The second write would then fail on every retry. After ten retries the trip has no facts and the statement no km; only the gauge `tms.events.exhausted` shows it. Correction: allow an equal revision; the lock separates two calculations. Condition: T02 tests this case.

**EP-013-V14 · MAJOR · FIXED** – Round 1 said to compare names only when the location behind them changed. `StatementLineData.StopDetail` holds `orderPointId` and `placeName`, but no location ID, and `saveOrderCompleted` overwrites the old snapshot before the comparison, so the rule could not be built. Correction: match by `orderPointId` and `tripId`. Points of an order that is not `UNASSIGNED` cannot change (`UpdateOrderUseCase.java`), and rescheduling creates a new point (`RescheduleOrderUseCase.java`). Condition: T03 tests a renamed place.

**EP-013-V15 · MINOR · CLOSED** – A change ignored for version 1 would also hide the same change after the period was reopened, corrected back and closed as version 2. Correction: column `period_version`; only rows of the same version are compared.

**EP-013-V16 · MINOR · CLOSED** – TC-110-I1, TC-402-I1 and TC-402-U1 had no file in their tasks. The settlement screen prints raw field names (`VersionsPanel.tsx:124`), and T03 adds more of them. Correction: files and labels added to T02 and T04.

**EP-013-V17 · MINOR · CLOSED** – T01-AC1 asks that each test fails without its lock or key. "Correction first" has none. The criterion is unchanged; the task says which tests show it.

**INFO** – The table `billable_facts` keeps only one of two `REDELIVERY_COUNT` facts with the same key. This exists today and has no effect on the statement, which counts attempts from the points of the order (`StatementLineAssembler.java`). A search found no reader of this fact type.

### Not checked

- No test was run and no race was executed; the tests of T01 and T02 will do this in CI.
- TC-402-E1 was not executed. By reading, the route is open: the failed delivery and the new appointment already run in `shortfall-failed-reschedule.spec.ts`, and `BackfillEventsUseCase` has no check of the period lock.
