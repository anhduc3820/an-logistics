# EP-018 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

The alerts fit the existing list of work items. As written, T01 would have annoyed the dispatcher with items that come back every minute. T02 can be built now but accepted only after the pilot.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-112, 302, 303, 304. BR-08 and BR-29 carry the notes to update | `docs/02-nghiep-vu.md:156`, `:177` |
| 2 Existing implementation | True | Section 3 of the plan |
| 3 Reuse | `UnseenTripJob`, `closeBySourceRef` and `Notifier` patterns reused, with V01 and V02 | `WorkItemStore.java:148`, `:509` |
| 4 Feasibility, architecture | OK. `reporting` becomes a publisher, which ADR-24 allows; no cycle, because `dispatch` depends only on `shared.events` | `docs/01-kien-truc.md` |
| 5 Database | CHECK extended; no window column (V04) | `V202612081000` |
| 6 API | Type is a plain string in the contract, so new values break nothing | `api/openapi.yaml` |
| 7 Security | Events carry IDs only; sessions are still closed | `UpdateUserUseCase.java:153` |
| 8 Transactions, concurrency | Repeated opening and closing corrected (V01, V02) | `UnseenTripJob.java` |
| 9 Tests | Add to TC-302-I1: manual close does not reopen | Section 8 |
| 10 Criteria | T02-AC1 needs the pilot (V05) | Section 7 |
| 11 Tasks | T02 follows T01; T03 and T04 are independent, but all change the CHECK of the type, so not at the same time | Section 7 |

### Findings

**EP-018-V01 · MAJOR · FIXED** – `where status <> 'CLOSED'` allows a new row as soon as the dispatcher closes the item, and the job runs every minute. `UnseenTripJob` avoids this by looking for any item since `dispatched_at` (`WorkItemStore.java:148`). Correction: same condition; the index stays as protection against two runs.

**EP-018-V02 · MAJOR · FIXED** – `closeBySourceRef("Trip", tripId)` (`WorkItemStore.java:509`) has no type. `TRIP_UNSEEN` and stale-position items use the same reference. Correction: close by trip and type.

**EP-018-V03 · MAJOR · OPEN** – DEC-10 gives only the minutes. A trip dispatched 20 minutes before its start would raise an alert at once, and a trip that nobody opened would have two items. Default in the plan: count from the later of "60 minutes before the start" and "dispatch plus the unseen limit"; no `TRIP_NOT_ACCEPTED` while `TRIP_UNSEEN` is open. Condition for EP-018-T01: the dispatcher confirms this together with DEC-10; it is a query condition and easy to change.

**EP-018-V04 · MAJOR · FIXED** – ADR-22 asks for a copy only if the module may not call the owner. `dispatch` may call `order`, and `DriverTripAssembler` reads `windowTo` this way. A copy would keep the old window after the order changed. Correction: read through `OrderApi`; no column.

**EP-018-V05 · MAJOR · OPEN** – The criterion is judged on real data. The code can be written and tested before. Condition: the task stays REVIEW_REQUIRED until the pilot week is judged.

**EP-018-V06 · MAJOR · FIXED** – `ConsistencyQueries.find` returns `List<UUID>` (line 33) and `ConsistencyCheckJob` uses a read-only transaction (line 54). The event needs company, entity type, trip and order, and must be published in a writing transaction. `openDataAnomaly` accepts only the event of `execution`, so a new store method is needed. Files added.

**EP-018-V07 · MINOR · CLOSED** – `v_check_lost_orders` leaves out orders with an open work item. After T04 the metric falls to zero while the order is still lost. Correction: the runbook text and the item count together show the state; closing the item brings the violation back the next night.

**EP-018-V08 · MINOR · CLOSED** – Defined: open trip = not `COMPLETED`, not `CANCELLED`, with this driver; one item per trip, also if driver and account change together; reactivation does not close items; archived drivers count too. The form shows a fixed text, because `fleet` and `identity` may not ask `dispatch`. A dispatch at the same moment is covered by the eligibility check at dispatch.

**EP-018-V09 · MINOR · CLOSED** – Several tasks change an endpoint, a table or a rule, but their Files lists did not name the migration, `api/openapi.yaml`, the generated client or the tab. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- The dispatcher has not confirmed DEC-10.
