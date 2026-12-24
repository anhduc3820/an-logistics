# EP-006 - Verification

## Round 1 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 66db694

No BLOCKER or CRITICAL finding. Eleven MAJOR findings are corrected in the plan and stay FIXED until a second run or the review confirms them; one MAJOR finding (V14) is open. One question went to the project owner and was answered in the chat (V06). Java paths are below `backend/src/main/java/vn/anlogistics/tms/`.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK; one rule changed by the owner (V06) | Same wording as ENG-106, 108, 109, 301, 111; compared with AUD-13, AUD-14, DR-01, DR-04, DR-09, BR-04, BR-09, Đ-27, Đ-38 |
| 2 Existing implementation | OK, two facts corrected (V13, V18) | Section 3 of the plan, all rows now VERIFIED |
| 3 Reuse | Corrected (V07) | `UpdateTripUseCase.recheck`, `StatementStore.lockCompany`, gauges of `EventRepublisher`, alarm `cleanup_stale` |
| 4 Feasibility, architecture | OK | `dispatch` → `order` is an allowed call; `lockForPlanning` runs with `MANDATORY` like the other operations of `OrderFacade`; cross-schema reads only in `reporting` views; the job is `@SystemOnly` |
| 5 Database | OK | New views only; no merged migration is edited; the previous version ignores them |
| 6 API | Corrected (V04, V15) | One optional request field; existing error codes; `api/openapi.yaml`, client types and tab 4 added to the files |
| 7 Security, personal data | OK | `trip.dispatch` unchanged and no new endpoint; views and log contain IDs only |
| 8 Transactions, failure | Corrected (V03, V04, V05) | Lock order trip, orders, resources fits `OrderCancelledListener` and `ReturnCargo` |
| 9 Tests | Corrected (V01, V02, V11) | Seven tests or CI checks added |
| 10 Criteria | Corrected (V11), open (V14) | Source criteria unchanged; three criteria added |
| 11 Tasks | Corrected (V15) | T03 after T02, T04 after T03; T01 and T05 have no shared files |

### Findings

**EP-006-V01 · MAJOR · FIXED** – T01 asks for "latches for a fixed order". Before T02 and T03 the second transaction finishes while the first is still open; afterwards it waits for the lock of the first. A latch "second one finished" then never opens, and the test ends in its time limit. Correction: the helper waits until the second session has finished or waits for a lock (`pg_stat_activity`, `pg_blocking_pids`). The threads also need an actor, because the use cases read it from the security context. Condition: the same tests run in T01 and after T02 and T03.

**EP-006-V02 · MAJOR · FIXED** – TC-106-I2 expects the violation "in both orders of events". Only a cancellation between `select` and the commit of the planning shows it. When the planning commits first, `OrderCancelledListener` finds the trip and cancels the task (`dispatch/application/TripOrderChanges.java`, `apply`). Correction: order (b) is a permanent test of correct behaviour.

**EP-006-V03 · MAJOR · FIXED** – With `for share` two dispatchers can plan the same orders at the same time. Both then insert tasks, possibly in a different point order, and can wait for each other in `uq_stop_tasks_active` (`dispatch/application/TripPlanning.java:182-188`): a deadlock, answered with 500. The source names this scenario but has no test. Correction: `for update` in ID order; the second one waits and gets the existing `ORDER_NOT_ASSIGNABLE`. Cancel, split and reschedule already use `for update` on the order, so they are covered too. TC-109-I3, T03-AC2.

**EP-006-V04 · MAJOR · FIXED** – "Lock timeout must give a retryable error", but no lock timeout is set anywhere, and `GlobalExceptionHandler` turns a failed lock into 500. Correction: 5 s for the planning transactions, 503 with `Retry-After` for SQLState `55P03` and `40P01`. TC-108-I3, T02-AC2.

**EP-006-V05 · MINOR · CLOSED** – `TransferTripUseCase.java:109-127` creates the new trip without truck, trailer and driver, and does not call `AssignmentCheck`. A lock there protects nothing. Removed from T02.

**EP-006-V06 · MAJOR · FIXED** – Ignoring BR-09 at dispatch is not only a defect: Đ-38 item 4 and tab 4 (`docs/04-api-su-kien.md:118`) say that dispatch checks BR-07 and BR-08 again, and `docs/project-audit/16-concurrency-and-consistency-review.md:30` calls the choice a business decision. It is not in the DEC list. **Question:** should dispatch ask for new BR-09 warnings? **Answer, project owner, 2026-12-24 in the chat:** yes, ask for acknowledgement; do not block. Condition: tabs 2 and 4 and a new Đ-xx in the same PR as T04.

**EP-006-V07 · MAJOR · FIXED** – The plan stores the acknowledgement with the `DISPATCHED` entry, but `TripStore.acknowledgedWarnings` reads only `ASSIGNED` rows (`dispatch/infrastructure/TripStore.java:547-557`). After a recall or an edit the dispatcher would be asked again. The comparison already exists in `UpdateTripUseCase.java:222-234`. Correction: one shared comparison, union of the last `ASSIGNED` row and later `DISPATCHED` rows. TC-301-I2, T04-AC2.

**EP-006-V08 · MAJOR · FIXED** – The warning panel of the trip drawer takes the error of save or dispatch, but its button always calls `save.mutate` (`frontend/apps/admin/src/features/dispatch/TripDrawer.tsx:151,202`). After a refused dispatch the button would save the trip and not send it. Dispatch and recall share one call, and the server refuses unknown fields. TC-301-U2.

**EP-006-V09 · MAJOR · FIXED** – Two checks would report correct data every night. (a) A late cancellation keeps the finished pickup (BR-04), which is "active" for `uq_stop_tasks_active`. (b) BR-09 allows an overlap that the dispatcher acknowledged; `docs/improvement-plan/04-testing-strategy.md:72` says "without acknowledgement", the task did not. Correction: `PENDING` only; pairs without any acknowledgement only. TC-111-I3.

**EP-006-V10 · MAJOR · FIXED** – "Limit to the last 60 days" would hide exactly the orders that were lost longest. "Not waiting" had no definition; the real one is the condition of `OrderStore.findWaiting` (`order/infrastructure/OrderStore.java:375-389`), which also excludes split parents. TC-111-I3.

**EP-006-V11 · MAJOR · FIXED** – The check ignores rows younger than 15 minutes. Data that the end-to-end flows have just written is hidden by this rule, so T05-AC1 could pass with violations. No CI step reads the counts either. Correction: age filter in the job, not in the views; CI step after Playwright. TC-111-C1.

**EP-006-V12 · MAJOR · FIXED** – A statement line belongs to an order and adds up the km of all its trips (`settlement/domain/StatementLineAssembler.java:164`). A comparison per trip would report orders with two trips. DR-09 loses the update in `settlement.trip_snapshots`, which holds the facts per trip (`settlement/infrastructure/StatementStore.java:462-480`). Correction: compare that table. The fix of DR-09 is ENG-110 (EP-013), so real hits are possible until then.

**EP-006-V13 · MINOR · CLOSED** – `V202612121000__reporting_create_views.sql` contains no grant. The default privileges in `V202612010900__shared_create_schemas.sql:40-41` cover new views.

**EP-006-V14 · MAJOR · OPEN** – T05-AC2 wants visible metrics and an alarm. Nothing is applied on AWS (P03), and the Terraform file was not in the task. A job that fails would also leave the last count standing. Correction: alarm per check, counter of runs with an alarm for missing runs, both tested with `terraform-check.sh` in CI (TC-111-C2). Condition: proof on staging (EP-009) before EP-006-T05 is accepted. The gauge is registered at start, so it is visible even though staging is switched off at night.

**EP-006-V15 · MINOR · CLOSED** – T02, T03 and T04 all change `DispatchTripUseCase`; T04 was marked as independent. Dependencies added, and files that the text needs (controller, handler, `OrderStore`, contract, client types, tabs, CI).

**EP-006-V16 · INFO · OPEN** – Acknowledgement works per code (Đ-27). A trip with an acknowledged `SCHEDULE_OVERLAP` for its truck is not asked again when its driver gets an overlap later. After T02 the dispatcher of the other trip is asked, so somebody knows.

**EP-006-V17 · MINOR · OPEN** – This branch is 16 commits ahead of `master` with the work of EP-005, which this plan builds on (`ReturnCargo`, `OrderCancelledListener`, `findWaiting`). Condition: EP-005 is merged before EP-006-T01 starts, or the new branch starts from it.

**EP-006-V18 · MINOR · CLOSED** – "No test uses two parallel transactions" is not true: `CodeGeneratorIT` does. It does not control the order, so the helper is still needed.

### Not checked

- NEEDS_VERIFICATION: which Spring exception PostgreSQL error `55P03` becomes. The plan therefore reads the SQLState; TC-108-I3 proves it.
- NEEDS_VERIFICATION: whether the data of the end-to-end flows is free of violations today. A hit in TC-111-C1 may be a real defect and must not be filtered away.
- NEEDS_VERIFICATION: run time of the views on real data; no database was used.
- No test was run; this round read code and documents only.

### After the round

2026-12-24: V17 is CLOSED. EP-005 was merged with PR 116 (`1ba5812`); `git diff 66db694 1ba5812` is empty, so the evidence of this round holds on `master`.
