# EP-026 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

Six small changes can start. T03 as written would have passed its unit test and failed in the case it is meant for. The legal half of T06 is now an own, blocked task.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as the source; BR-27 carries the note to update | `docs/02-nghiep-vu.md:175` |
| 2 Existing implementation | True | Section 3 of the plan |
| 3 Reuse | `waybill-fields.json` with its backend test is the right model for T04 | `WaybillDocumentTest.java:31` |
| 4 Feasibility, architecture | OK, no new module call | `docs/01-kien-truc.md` |
| 5 Database | None, except the rules in T07 | - |
| 6 API | `waitingTotal` is additive | `DispatchBoardUseCase.java` |
| 7 Security | Not affected | - |
| 8 Transactions, concurrency | T02: `insertIfAbsent` returns before `afterEventPersisted` for a duplicate, so the move solves it | `DriverEventBatchEngine.java` |
| 9 Tests | TC-115-U1 extended (V02), TC-311 split | Section 8 |
| 10 Criteria | T01-AC1 needed more files (V01); T06-AC1 split (V04) | Section 7 |
| 11 Tasks | Independent of each other; T01 and T03 touch different handlers | Section 7 |

### Findings

**EP-026-V01 · MAJOR · FIXED** – `Trip.apply` is called by cancel, dispatch, recall and transfer only. `TripStore` writes the other states itself. The description speaks of the start alone, the criterion of every change. Correction: the four paths call `Trip.apply` before writing; outsourced start from `DRAFT` stays as it is.

**EP-026-V02 · MAJOR · FIXED** – `touchLastActivity` gets `serverTime` in all callers (`ProcessDriverEventsBatchUseCase.java:276`, `StopMilestoneEventHandler.java:122` and `:207`, `LocationSamplesEventHandler.java:83`). In an offline batch the events before the shift end set it to the time of the sync, and "not earlier than `last_activity_at`" then returns 23:00. The unit test TC-115-U1 would pass and the real case fail. The same makes the idle end wrong. Correction: record the device time, limited to the server time and not before the start of the shift; `greatest` stays. TC-115-U1 gets a batch with earlier events.

**EP-026-V03 · MAJOR · FIXED** – `ShiftStore.closeShift` (line 90) uses one parameter for `ended_at` and `updated_at`. Correction: two parameters, and an audit entry for the automatic end.

**EP-026-V04 · MAJOR · FIXED** – EP-010-T01 is BLOCKED by DEC-16. T06 could never be accepted. Correction: T06 keeps the four targets; new task EP-026-T07 for the weight limit. The source ENG-311 is covered by both.

**EP-026-V05 · MINOR · CLOSED** – `OrderStore.findWaiting` (line 376) combines several states and points; `OrdersPage` knows one status. Correction: text "200 of N", with a link to the list of `UNASSIGNED` orders, named as such. List and count use one condition.

**EP-026-V06 · MINOR · CLOSED** – Files needed by the tasks were not named. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- The race of T02 was not executed.
