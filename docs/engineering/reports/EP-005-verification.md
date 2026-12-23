# EP-005 - Verification

## Round 1 · 2026-12-23 · NEEDS_REVISION · commit b43f1f3

Three CRITICAL findings, all corrected in the plan, and two answers of the project owner are missing (V05, V06). Java paths are below `backend/src/main/java/vn/anlogistics/tms/`.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK; questions V05, V06 | Same wording as ENG-011, 012, 202 to 205; compared with DR-01, DR-04 to DR-07, BR-04, 05, 06, 13, Đ-17, Đ-41, Đ-60 |
| 2 Existing implementation | OK, extended | Section 3 of the plan, all rows now VERIFIED |
| 3 Reuse | Corrected (V10, V12) | `cancelTask`, `ReturnCargo`, `CargoOnBoard` exist, but do less than the plan assumed |
| 4 Feasibility, architecture | Corrected (V02, V04, V07, V08) | Only allowed calls: `execution` → `dispatch` → `order`; no new event |
| 5 Database | OK | No schema change; `attempt_no` has no CHECK (`V202612061200__ordering_create_tables.sql:64,79`) |
| 6 API | Corrected (V12) | Additive; `api/openapi.yaml`, client types and tab 4 were missing |
| 7 Security, personal data | OK | Permissions unchanged; role test for cancel added (TC-202-I2). No personal data in new texts |
| 8 Transactions, failure | Corrected (V01, V02) | Order of steps in the completion; two trips locked in ID order |
| 9 Tests | Corrected | Ten tests added |
| 10 Criteria | T04-AC1 depends on V05; two criteria added to T01 | The source criteria are unchanged |
| 11 Tasks | Corrected (V13) | T03 and T04 after T01, T05 after T03 |

### Findings

**EP-005-V01 · CRITICAL · FIXED** – T01 says to cancel the tasks "inside `TripCompletion.complete`" without an order of steps. `loadedAtStart` and `visited` ignore cancelled tasks (`dispatch/application/TripCompletion.java:110`, `carriedTasks`, `preloaded` at `:253`). On a trip that only redelivers, or that took over goods from another truck, the skipped delivery is the only sign of the load: if it is cancelled first, loaded km are recorded as empty km and reach the statement. Copying `CancelTripUseCase` would also call `recomputeStops`, which turns a stop without live tasks into `CANCELLED` (`dispatch/domain/StopStatusCalculator.java:22`), so the skip and its waiting time disappear. Correction: build the event first, then cancel; the stop stays `SKIPPED`; TC-011-U2, T01-AC4.

**EP-005-V02 · CRITICAL · FIXED** – After a transfer the pickup stop belongs to the first trip. `attach` stores the done pickup of the return order at `cargo.stopId()`, but publishes `StopTaskChanged` and `StopTaskCompleted` with the running trip (`dispatch/application/ReturnCargo.java:195-245`). Row and events would name different trips, and the statement gets a stop that the trip does not have. Also, `openTripsOfOrder` returns a `TRANSFERRED` trip (`dispatch/infrastructure/TripStore.java:781-790`), so old and new trip could each open a work item. Correction: pickup and its events stay on the loading trip, only the delivery goes to the running one; one item per order; both trips locked in ID order; TC-205-U2, TC-205-I2.

**EP-005-V03 · CRITICAL · FIXED** – `StatementLineAssembler` takes the completion time of every pickup as "first pickup done", without looking at the result (`settlement/domain/StatementLineAssembler.java:264-268`). With T04 a failed pickup has such a time. A customer with the rule `FIRST_PICKUP_DONE` (`settlement/domain/PeriodAssigner.java:68`) would be billed in the period of the vain journey. Correction: skip `FAILED` pickups; TC-203-U3.

**EP-005-V04 · MAJOR · FIXED** – The main result was not reached. Skipped or cancelled delivery with a finished pickup: the order reads `IN_TRANSIT`, and the waiting list shows only `UNASSIGNED` and `RESCHEDULED` (`order/infrastructure/OrderStore.java:361`). TC-011-I1 ("the order is waiting again") would fail. DR-04 already asked for a wider query, but no task had it. Correction: the query is part of T01; TC-011-I3, T01-AC3.

**EP-005-V05 · MAJOR · OPEN** – After T04 the pickup is `FAILED` and the delivery `UNPLANNED`. `OrderStatusCalculator` treats `FAILED` as finished and gives `IN_TRANSIT` (`order/domain/OrderStatusCalculator.java:57-75`), against T04-AC1. The status table of tab 2 does not know this case. `FAILED` for the order is not suitable: it is a final status and creates a statement line. **Question:** which status does the order have until a new pickup is arranged? Recommended: `PICKING_UP`; the existing `STOP_ISSUE` item is the next step, and after the new appointment the order is `UNASSIGNED`.

**EP-005-V06 · MAJOR · OPEN** – An order can have several pickups (`order/domain/OrderValidator.java`). T04 releases "the later delivery tasks of that order". If the first pickup was loaded and only the second is not ready, the loaded goods would lose their delivery. **Question:** what happens to the deliveries then? Recommended: they stay on the trip when at least one pickup of the order succeeded; the failed pickup can be arranged again on its own. V05 and the planning guard then apply only when no pickup succeeded.

**EP-005-V07 · MAJOR · FIXED** – T04 missed parts that its text needs. (a) Tasks are released in `dispatch`, not in `execution`. (b) `TripPlanning.select` takes every `UNPLANNED` point (`dispatch/application/TripPlanning.java:75`), so the delivery could be planned without goods. (c) `order/application/OrderFacade.java:62` counts every second attempt as redelivery, against Đ-41 item 5. (d) `NOT_READY` would still ask for signature and document photo, against DR-05. (e) The phone keeps the delivery open while offline. (f) The admin dialog offers only deliveries. Correction: all added; TC-203-U4, TC-203-U5.

**EP-005-V08 · MAJOR · FIXED** – T01 and T03 create orders whose pickup is on a finished trip and whose delivery is on a new trip without `transferred_from_trip_id`. The search along the chain does not find these goods, and trips that are `COMPLETED` or `CANCELLED` are not searched at all. T05-AC1 ("always have a work item") would be false. Correction: search all tasks of the order (index `ix_stop_tasks_order` exists); TC-205-I3. The requirement BRQ6 is unchanged; only the chain with 10 steps is no longer needed.

**EP-005-V09 · MAJOR · FIXED** – With unknown quantities `attach` refuses (`dispatch/application/ReturnCargo.java:179`), as decided in Đ-41 items 13 and 16, and the API has no field for quantities. TC-204-I1 could not pass by attaching. Correction: `MANUAL`, then `POST /orders/{id}/return`, which accepts this case (`order/application/OrderReturnService.java:330-347`).

**EP-005-V10 · MAJOR · FIXED** – The work items of T01 and T03 belong to a trip that no longer runs. `ATTACH_TO_TRIP` needs a running trip and `REDELIVER` a delivery point (`dispatch/application/ResolveReturnUseCase.java:93`); a manual return is refused while the order is not cancelled. Correction: the item says what to do (new trip, or cancel the order first), and tab 4 keeps its errors.

**EP-005-V11 · MINOR · CLOSED** – `CompleteTripSheet` gets only the trip. `StopExecution.tsx` was missing in the file list; the test belongs to `StopExecution.test.tsx`.

**EP-005-V12 · MAJOR · FIXED** – `CargoOnBoard.after` returns "loaded" and a weight, not the orders. A draft created by a transfer has loaded orders too, and T03-AC1 covers it. Controller, `api/openapi.yaml`, client types, admin texts and tab 4 were not listed. Correction: all added; TC-202-U2, TC-202-I2.

**EP-005-V13 · MINOR · CLOSED** – T01 and T03 share `CancelTripUseCase` and `WorkItemStore`, T03 and T05 share `ReturnCargo`, and T03 and T04 need the result of T01. Dependencies added.

**EP-005-V14 · MINOR · OPEN** – DEC-07 waits for the dispatcher, DEC-08 for the client (Đ-60). Work may start. Condition: confirmation before T03 and T04 are accepted.

### Not checked

- NEEDS_VERIFICATION: effect of a return pickup that is added to a `COMPLETED` trip whose period is already closed (correction of V02). Round 2 must check `DispatchPeriodLockListener` and the statement.
- NEEDS_VERIFICATION: speed of the wider waiting query on real data; no database was used.
- No test was run; the round read code and documents only.

### Answers after the round

2026-12-23, project owner in the chat: both recommendations are accepted. V05: `PICKING_UP` until a new pickup is arranged. V06: the deliveries stay on the trip when another pickup succeeded, and only the failed pickup is arranged again.

## Round 2 · 2026-12-23 · APPROVED_WITH_CONDITIONS · commit b43f1f3

`HEAD` has not changed since round 1. Only the corrected parts and what round 1 left unchecked were read. V01 to V04, V07 to V10 and V12 are CLOSED. V05 and V06 were written into the plan in this round and stay FIXED. Two new MAJOR findings came from the answer to V06: V15 is corrected, V18 is open and blocks T04.

Read again in the code for the closed findings: `TripCompletion`, `ReturnCargo`, `OrderCancelledListener`, `CancelTripUseCase`, `TransferTripUseCase`, `ResolveReturnUseCase`, `OrderStatusCalculator`, `RescheduleOrderUseCase`, and the relevant parts of `OrderStore`, `OrderReturnService`, `StatementLineAssembler` and `PeriodAssigner`. For the driver app, `DriverStopActions`, `TripPlanning` and `CargoOnBoard` the evidence of round 1 is used, on the same commit.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Open (V18) | V05 and V06 answered and written into T04; one case of V06 is not decided |
| 2 Existing implementation | OK | Same commit; section 3 stands |
| 4 Feasibility, architecture | OK | The rules of T04 stay inside `dispatch` and `order`; no new call |
| 5 Database | OK | `PICKING_UP` exists in the CHECK of `ordering.orders` (`V202612061200__ordering_create_tables.sql:31`) |
| 6 API | OK | No further change; the waiting list already returns the status of each order (`dispatch/application/DispatchBoardUseCase.java`) |
| 8 Transactions, failure | Corrected (V15) | See findings |
| 9 Tests | Corrected | TC-203-U6 added |
| 10 Criteria | Open (V18) | T04-AC1 can be met, but the objective of the plan is not met for the case of V18 |
| 11 Tasks | OK | T01 and T02 can start |

Return pickup on a finished trip (left open in round 1): the period lock of a trip only blocks edits and corrections by the office (`dispatch/application/TripSupport.java:21`, `CorrectionPolicy.java:65`). The pickup time is the time of attaching, and only the line of the new return order is calculated again; a line in a closed period is never changed (`settlement/application/SettlementLineMaterializer.java`). The km of both trips count for the return order, as they do today for every order that was transferred. The correction of V02 stands.

### Findings

**EP-005-V15 · MAJOR · FIXED** – The answer to V06 looks at pickups that succeeded. If the first of two pickups fails while the second is still open, none has succeeded yet: the deliveries would be released, and the goods of the second pickup would have no delivery on the trip. Correction: release only when no pickup succeeded and none is open; check again when the next pickup ends. Condition: TC-203-U6 passes in EP-005-T04.

**EP-005-V16 · MINOR · CLOSED** – `OrderLifecyclePolicy.canReschedule` allows orders with status `DONE_WITH_ISSUES`. A new pickup after the last delivery would load goods without a delivery point. Correction: refused; a new order is needed.

**EP-005-V17 · MINOR · CLOSED** – The filter for the admin dialog is in `frontend/apps/admin/src/features/orders/orderForm.ts:118`. Added to the files of T04.

**EP-005-V18 · MAJOR · OPEN** – Order with two pickups and one delivery: the first pickup succeeds, the second fails and gets a new appointment, then the delivery ends on the first trip. V16 does not catch this, because the delivery was still open when the appointment was made. The second pickup then loads goods for which the order has no unfinished delivery, and `OrderStatusCalculator.compute` gives `DONE` or `DONE_WITH_ISSUES` with goods on the truck. Recommendation: when the last delivery ends and a rearranged pickup has not started, cancel that pickup and open one work item, so that the office makes a new order for the rest. Condition: answer of the project owner before T04 starts; T04 is BLOCKED until then.

**EP-005-V14 · MINOR · OPEN** – Unchanged. Condition: DEC-07 is confirmed before T03 is accepted, DEC-08 before T04 is accepted.

### Not checked

- NEEDS_VERIFICATION: speed of the wider waiting query on real data; no database was used. To be looked at in EP-005-T01.
- No test was run; the round read code and documents only.

### Answer after the round

2026-12-23, project owner in the chat: the recommendation for V18 is accepted.

## Round 3 · 2026-12-23 · APPROVED_WITH_CONDITIONS · commit b43f1f3

Scope: the answer to V18, and the findings V05, V06 and V15 that round 2 had corrected. The design changed, so the plan was verified again and its hash was taken again.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | V18 answered; written as new task T07, because T04 is already size M |
| 3 Reuse | OK | `TripOrderChanges.apply`, `OrderStore.cancelPoint` and `STOP_ISSUE` items with an order exist |
| 4 Architecture | OK | `order` must not call `dispatch`; the decision travels as an event in `shared.events.order` (ADR-24) |
| 5 Database | OK | No unique index on work items blocks a second item for an order; no schema change |
| 8 Concurrency | OK | Each module locks only its own rows. `OrderStore.updatePointFromStopTask` ignores events for `CANCELLED` points |
| 9 Tests | OK | TC-203-U7, TC-203-U8, TC-203-I2 added |
| 11 Tasks | OK | T07 depends on T04; T04 is no longer blocked |

### Findings

**EP-005-V05, V06, V15 · MAJOR · CLOSED** – The rules in T04 agree with `OrderStatusCalculator` (new appointment gives `UNASSIGNED`) and with the single place where a pickup fails (`DriverStopActions.closeTaskWithResult`, under the trip lock). A second pickup that is skipped is released by T01 at the end of the trip.

**EP-005-V18 · MAJOR · FIXED** – Task T07. Added to the answer of the project owner: if the second truck is already on its way or loaded, the pickup is not cancelled, and only the work item is opened. Condition: TC-203-U7 and TC-203-I2 pass in T07.

**EP-005-V14 · MINOR · OPEN** – Unchanged. DEC-08 also concerns T07.

### Not checked

- As in round 2. No test was run.

## Round 4 · 2026-12-23 · APPROVED_WITH_CONDITIONS · commit b43f1f3

Scope: the review findings EP-005-R01 to R04 and the parts of the plan that they touch. The tasks are implemented in the working tree, uncommitted, so existing behaviour was read there. This round ran in the session that wrote the code and the review.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Corrected (V19) | ENG-204 contradicts itself: failure scenario against AC-204-1. The project owner decided |
| 2 Existing implementation | OK | R01 to R03 confirmed in `StrandedOrders.onBoard`, `ReturnCargo.cargoOf`, `RearrangedPickupPolicy.afterDelivery` |
| 3 Reuse | OK | `TripStore.findOrderTasks` exists and is ordered by creation of the trip; `work_items.stop_task_id` links a return order to its delivery (`WorkItemStore.issueLinesOfOrder` uses the same join) |
| 4 Architecture | OK | Changes stay in `dispatch`; one more field in an event that is not released yet |
| 5 Database | OK | No migration. `source_ref_type` is text without CHECK (`V202612081000__dispatch_create_work_items.sql`); only `UndeliveredEvent` and `DriverEvent` are compared in code and admin |
| 6 API, 7 Security | OK | No change |
| 8 Concurrency | OK | Two ends of the same order are separated by a new trip, so looking for the item before opening it is enough. `processed_events` was rejected as the marker: it is cleaned after 30 days |
| 9 Tests | Corrected | TC-202-U3, TC-203-U9, TC-204-U2 are new; TC-204-U1 and TC-203-I2 are more precise. The probes of the review show that U3, U9 and U1 fail today |
| 10 Criteria | OK | EP-005-T03-AC1, T05-AC1 and T07-AC2 were right; the design did not meet them |
| 11 Tasks | OK | T03 before T05 because of the shared query; T05 is PENDING until then |

### Findings

**EP-005-V19 · MAJOR · FIXED** – Section 6 took over the sentence "Return order already exists: still nothing is offered" from ENG-204. With two deliveries it hides the goods of the second one (EP-005-R02). Correction: a return order covers only its own delivery, or the whole order if it comes from a late cancellation. Condition: TC-202-U3 in T03 and TC-204-U1 in T05 pass.

**EP-005-V20 · MAJOR · FIXED** – V12 asked for one rule for km and cargo. That rule (`TripCompletion.preloaded`) sees no goods from an earlier trip if the trip has a pickup of the same order (EP-005-R01). Correction: `onBoard` also looks at earlier trips; the km rule stays and is listed as a risk. Condition: TC-202-U3 in T03 passes.

**EP-005-V21 · MAJOR · FIXED** – T07 did not treat a failed last delivery separately (EP-005-R03). Correction: the pickup is still cancelled, as the project owner decided for V18, but the text is right and there is one work item per point. Condition: TC-203-U9 in T07 passes.

**EP-005-V22 · MINOR · FIXED** – New, older than this plan: `ResolveReturnUseCase.handle` calls `cargoOf` first. After an automatic attachment `hasReturnOrder` is true because of the item itself, so `cargoOf` is empty and every mode answers `INVALID_STATE_TRANSITION`. The dispatcher cannot confirm or change the return, against Đ-17. Found by reading. Condition: TC-204-U2 in T05 passes.

**EP-005-R04** – TC-203-I2 now says how to count `OrderCompleted`; other tests already read `shared.event_publication`.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V18 · MAJOR · FIXED** – Unchanged. V18 waits for TC-203-I2 in CI.

### Answers

2026-12-23, project owner in the chat: a return order is considered per delivery ("Xét từng điểm giao"), also for the warning when a trip is cancelled.

### Not checked

- No application test was run in this round. EP-005-V22 was not reproduced.
- The parts of the plan that the review did not question were not read again.

## Round 5 · 2026-12-23 · APPROVED_WITH_CONDITIONS · commit b43f1f3

Scope: the review findings EP-005-R07 to R09 and the parts of the plan that they touch. This round ran in the session that wrote the code, the review and the wrong rule of round 4.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | EP-005-T03-AC1 and T07-AC1 were right; the design did not meet them |
| 2 Existing implementation | OK | `UpdateTripUseCase` adds orders to drafts and to trips that are sent or running; cancelled tasks stay as rows |
| 3 Reuse | OK | `returnCoverage` and `findOrderTasks` (with the status of the trip) are enough; no new query |
| 5 Database | OK | No migration. `uq_stop_tasks_active` gives at most one active task per point |
| 6 API, 7 Security | OK | No change |
| 8 Concurrency | Open (V26) | See findings |
| 9 Tests | Corrected | TC-202-U3, TC-203-U7 and TC-204-U1 contain the cases of R07 to R09. The probes of the review show that they fail today |
| 11 Tasks | OK | T03, then T05 (`PENDING`); T07 is independent |

Attempts to break the rule "done on another trip that is not running":

| Case | Result |
| --- | --- |
| Loaded trip still running | The pickup is done there, so the order cannot be removed from it (`UpdateTripUseCase.removeOrders`). The goods are on that truck: no warning here is right |
| Transfer | The old trip is `TRANSFERRED`: loaded, right |
| Delivery removed from the running successor of a transfer and planned here | Loaded, although the goods are on the successor: one warning too many, accepted |
| Rearranged pickup done on a trip that is completed, delivery still here | Same: one warning too many, accepted |

### Findings

**EP-005-V23 · MAJOR · FIXED** – Replaces the rule of V20 (EP-005-R07). `StrandedOrders.java:96` reads only trips that were created earlier. Correction: state of the other trip. The present unit test for a "later trip" uses a trip that is `TRANSFERRED`; it must use a running one. That follows the changed rule and is no weakening. Condition: TC-202-U3 in T03 passes.

**EP-005-V24 · MAJOR · FIXED** – The plan did not say which task of a point counts, and `RearrangedPickupListener.java:107` takes the last created trip (EP-005-R08). Correction: the active task, found before the cancellation and read again by its ID. Taking "the last one" as a fallback, as the review proposed, would put the item on the wrong trip after the cancellation. Condition: TC-203-U7 in T07 passes.

**EP-005-V25 · MINOR · FIXED** – EP-005-R09. The item of a delivery is refused after a return order for the whole order. It can still be closed with a note. If the office later cancels that return order by hand, it creates the next one by hand too. Condition: TC-204-U1 in T05 passes.

**EP-005-V26 · INFO · OPEN** – NEEDS_VERIFICATION. If a trip is transferred between the first reading of the task and the lock, the waiting pickup stays on the new trip. The work item is opened all the same, so the office is told. Found by reading, not reproduced.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V18 · MAJOR · FIXED** – Unchanged. V18 waits for TC-203-I2 in CI.

### Not checked

- No application test was run in this round.
- `ReturnCargo.cargoOf` takes the first finished pickup when goods were loaded on two trips, so the return pickup may name only one of them. Known limit, not changed.

## Round 6 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit e352b01

Checked: the open findings EP-005-R10 to R12 with the decision of the project owner of 2026-12-24, and the parts of the plan that change with it. The rest was not checked again; no application code changed since e352b01. The verification ran in the session that wrote plan and code, so it is not independent.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Corrected (V27, V29) | Decision "one work item per truck, return order by hand"; Đ-41 items 6 and 13 already forbid guessed quantities. Đ-63 item 7 and BR-06 say "exactly one item" and change in EP-005-T05 |
| 2 Existing implementation | Corrected (V28) | `RearrangedPickupListener.travelledWithDelivery`; `UpdateTripUseCase.removeOrders` leaves the task as `CANCELLED` without `completed_at` |
| 3 Reuse | Corrected (V28) | One helper replaces `travelledWithDelivery` and the `findFirst` in `ReturnCargo` |
| 4 Architecture | OK | All inside `dispatch`; no new event, call or permission |
| 5 Database | OK | No migration. `updated_at` of the task exists and `cancelTask` sets it |
| 6 API | OK | No new field. `ATTACH_TO_TRIP` with unknown quantities already answers 409 `INVALID_STATE_TRANSITION` |
| 7 Security | OK | Unchanged; a trip code is no personal data |
| 8 Transactions | OK | The listener locks the trips of all items in ID order, as before for two trips. A repeated event is filtered by `ProcessedEventRegistry` |
| 9, 10 Tests, criteria | Corrected | TC-204-U3, U4, I2 and TC-203-U10, U11 are new; T05-AC2 and AC3 are new; T07-AC2 is open again |
| 11 Tasks | Corrected | T07 depends on T05, because both change `ReturnCargo` |

### Findings

**EP-005-V27 · MAJOR · FIXED** – EP-005-R10 and R11: `ReturnCargo.cargoOf` takes the first finished pickup and offers the whole order there. Correction: the rule "goods on several trucks" in section 6, used in T05 and T07. A trip counts by the delivery task it had, not by its state or creation. A trip without a delivery of the order exists only if the delivery was on another trip (`TripPlanning.select` takes all open points), so orders with one loading trip behave as before. Condition: TC-204-U3 and TC-204-I2 in T05, TC-203-U11 in T07.

**EP-005-V28 · MAJOR · FIXED** – New, reproduced with a temporary test. Order on draft B; it is taken off (the tasks stay `CANCELLED`) and put on A; the second pickup is not ready, is arranged again, added to B and loaded there; the last delivery ends on A. The old delivery task on B has no `completed_at`, so `travelledWithDelivery` is true and no work item opens. EP-005-T07-AC2 is not met. Without the correction the new rule of V27 would inherit the fault. Condition: TC-203-U10 in T07.

**EP-005-V29 · MAJOR · FIXED** – New, reproduced with a temporary test. Order with two pickups: the first is done, the second `FAILED`. After a late cancellation `quantities` is `null`, that is, the whole order, although part of it was never loaded. The same holds for a failed delivery. The wrong quantity goes into the return order and its statement line. Correction: quantities are known only if every pickup is done in one place. The way for such orders is then `MANUAL`. This goes one step beyond the decision of the project owner, but follows Đ-41 items 6 and 13. Condition: TC-204-U4 in T05.

**EP-005-V30 · MINOR · FIXED** – EP-005-R12. Condition: TC-205-I2 in T06 checks `loadedAtStart`.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V26 · INFO · OPEN** – Unchanged.

### Not checked

- If goods were moved between trucks by hand, for example for a redelivery on a third trip, the item for the first truck may be one too many. Accepted in section 6.
- If a work item of a rearranged pickup is still open when the order is cancelled late, that truck has two open items; the older one has old advice. The same kind of case as EP-005-R05.
- `POST /orders/{id}/return` does not stop a second return order by hand for the same order. This is older than the plan.
- The two temporary tests were removed. No other test was run in this round.

## Round 7 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 66db30d

Checked: EP-005-V31 with the decision of the project owner of 2026-12-24, section 6 and T05, and the conditions of V27 to V30. The rest was not checked again. The verification ran in the session that wrote plan and code, so it is not independent.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | Decision: an order with a single pickup keeps the old behaviour. Đ-63 item 8, BR-06 and tab 4 do not say so yet; their correction is part of T05 |
| 2 Existing implementation | OK | `ReturnCargo.cargoOf`, `partOfTheGoods`: the third condition has no limit on the number of pickups. In the failing flow no pickup is done, so there is no place, and only this condition makes the quantities unknown. The other conditions of the branch give the same result as before batch 6 |
| 3 to 5 Reuse, architecture, database | OK | One condition changes; no new query, call or migration |
| 6 API | OK | The answer 200 of an existing flow comes back; no contract change |
| 7, 8 Security, transactions | OK | Unchanged |
| 9, 10 Tests, criteria | Corrected (V31) | TC-204-U4 fails with the present code, TC-204-I3 fails in CI of 66db30d. AC3 contradicted the decision; T05 did not name TC-204-I3 |
| 11 Tasks | OK | Only T05 is open. T06 and T07 do not change |

### Findings

**EP-005-V31 · MAJOR · FIXED** – The rule of V29 also covered orders with a single pickup. Without a recorded pickup the failed delivery offers nothing, and `ATTACH_TO_TRIP` answers 409 (`StopIssuesIT.java:499`). Round 6 missed this flow. Corrected in section 6, T05 (AC3, tests) and section 8. A late cancellation is not affected: without a finished pickup it opens no item. Condition: TC-204-U4 and TC-204-I3 in EP-005-T05.

**EP-005-V32 · MINOR · CLOSED** – Section 6 compared the time of the cancellation (server) with the end of the pickup (phone). The implementation of batch 6 also compares two server times (`GoodsPlaces.wentWithDelivery`) and has a test for a fast phone clock. The design now describes this rule.

**EP-005-V33 · INFO · OPEN** – Single pickup: the delivery fails first, and only then the driver reports that the goods were not ready. The item of the delivery still offers the whole order, although nothing was loaded. This is the behaviour from before the plan, and the decision keeps it. Seen by reading the code, not tested.

**EP-005-V27, V28, V29, V30 · CLOSED** – Conditions met: TC-204-U3, U4 and TC-203-U10, U11 pass here (107 run, 0 failures, batch 6); TC-204-I2, TC-205-I2 and TC-203-I2 pass in CI of 66db30d (https://github.com/anhduc3820/an-logistics/actions/runs/51397949957/job/158809561259). V29 goes on in the narrower form of V31.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V26 · INFO · OPEN** – Unchanged.

### Not checked

- No test was run in this round; the results are those of batch 6 and of CI.

## Round 8 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 29d595e

Checked: the design behind EP-005-R13, section 6 and T05, and the condition of V31. No application code changed since the reviewed commit; the rest was not checked again. The verification ran in the session that reviewed the code and proposed the rule, so it is not independent.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Corrected (V34) | Đ-63 item 8: unknown quantities mean a manual return order; ENG-204: "so the dispatcher enters them; do not guess". Đ-17 way 3 fills the form from the original order; Đ-63 is newer and limits that to known quantities |
| 2 Existing implementation | OK | `OrderReturnService.java:92` looks only at deliveries. `order_points.trip_id` is set with the result of a task (`OrderStore.updatePointFromStopTask`) and stays on a finished point |
| 3 Reuse | OK | `GoodsPlaces` belongs to `dispatch`; `order` may not call it. The rule needs only the points that `create` already reads |
| 4 Architecture | OK | No new module call, event or use case |
| 5 Database | OK | No change; the four totals are nullable and already empty for partial returns |
| 6 API | OK | Same request and status; the totals in the answer were always optional. No change of `api/openapi.yaml` expected |
| 7 Security | OK | Permission `order.write` unchanged |
| 8 Transactions | OK | If the result of a pickup has not reached `order` yet, the rule says "unknown", which is safe |
| 9, 10 Tests, criteria | Corrected (V34) | No test checked the totals. TC-204-U5 and the longer TC-204-I2 fail with the present code; AC4 is new |
| 11 Tasks | OK | Only T05 is open; its files are not used by another open task |

### Findings

**EP-005-V34 · MAJOR · FIXED** – Section 6 makes the manual return order the only way for unknown quantities, but did not say which totals it gets. Corrected in section 6, T05 (files, AC4, tests) and section 8.
- The rule proposed in review round 4 (single pickup, or all pickups done on the same trip) was not enough. Counterexample: both pickups are done on trip A, the second one after the delivery had failed there, and the redelivery is planned on trip C. `GoodsPlaces.of` names C and A, so the quantities are unknown, but the proposed rule would copy the totals. Therefore the deliveries must also be first attempts.
- With several pickups on one trip and only first attempts, a second place would need a delivery that left the trip before the loading while the order stayed on it. `UpdateTripUseCase` removes only whole orders with pending tasks, and a skipped delivery is released only when the trip ends, so no such case was found.
- Condition: TC-204-U5 and TC-204-I2 in EP-005-T05.

**EP-005-V31 · CLOSED** – Confirmed by TC-204-U4 and TC-204-I3 (review round 4, CI of 29d595e).

**EP-005-V35 · INFO · OPEN** – `TripLoad.orZero` counts empty totals as 0, so BR-07 cannot protect a trip with such a return order until somebody enters the weight. The order can be edited while it is `UNASSIGNED`. Already so for partial returns.

**EP-005-V36 · INFO · OPEN** – Single pickup recorded with a shortfall (`DONE_WITH_ISSUES`): the manual return order copies the whole totals, while attaching to the trip uses the loaded quantities. Older than the plan and not part of EP-005-R13.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V26, V33 · INFO · OPEN** – Unchanged.

### Not checked

- No test was run in this round.
- That the project owner agrees with empty totals was not said in words; the rule follows from Đ-63 item 8.

## Round 9 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 83ddd52

Checked: the design behind EP-005-R15, section 6, T05 and section 8. No application code changed since the reviewed commit; the rest was not checked again. The verification ran in the session that wrote review round 5 and proposed the rule, so it is not independent.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Corrected (V37, V38) | Đ-63 item 8: unknown "khi đã giao một phần", for late cancellation and failed delivery; ENG-204: "do not guess" |
| 2 Existing implementation | OK | `OrderStore.hasReturnOrder` exists and ignores cancelled return orders; `return_of_order_id` is set by `create` and by `createOnBoard` (`returnRow`) |
| 3 Reuse | OK | Existing query and existing locked read; nothing new |
| 4 Architecture | OK | `order` decides alone; no new module call, event or use case |
| 5 Database | OK | No change; index `ix_orders_return_of` fits the query |
| 6 API | OK | Same request and status; the totals were always optional. No change of `api/openapi.yaml` |
| 7 Security | OK | Permission `order.write` and company filter unchanged |
| 8 Transactions | Corrected (V39) | `create` reads the original with `findById`. Its only caller, `CreateReturnOrderUseCase`, takes no other lock before it, so the lock order is kept |
| 9, 10 Tests, criteria | Corrected (V37, V38) | TC-204-U5 longer, TC-204-U6 new; both fail with the present code. AC4 changed, AC3 unticked |
| 11 Tasks | OK | Only T05 is open |

### Findings

**EP-005-V37 · MAJOR · FIXED** – Section 6 allowed the totals whenever all latest deliveries are returned, also if one of them already has a return order (EP-005-R15). Corrected in section 6, T05 and section 8.
- The sentence "It never says known when `dispatch` does not" was wrong for several deliveries of which none is done or returned. The totals are right there, because one manual return order covers all of them. The sentence now says so.
- Condition: TC-204-U5 in EP-005-T05.

**EP-005-V38 · MAJOR · FIXED** – A partial delivery is forgotten after a redelivery.
- Counterexample: order of 10000 kg with one delivery. The customer rejects a part (`DONE_WITH_ISSUES`), the dispatcher chooses `REDELIVER` (allowed by `OrderReturnService.redeliver`), and the second attempt fails.
- `OrderReturnService.create` looks only at the latest attempt and copies 10000 kg; reproduced with the real service and mocked stores outside the repository. `ReturnCargo.java:180-183` asks for finished deliveries and return orders only if the order was cancelled late, so `ATTACH_TO_TRIP` offers the whole order too (read in the code).
- Effect: the return order holds goods that the customer has kept. Older than the plan, but against Đ-63 item 8 and EP-005-T05-AC3.
- Correction: every attempt counts, and the conditions apply to a failed delivery too. The own point does not count as returned, so the existing test `BR06_failedDeliveryOffersNothingAfterTheWholeOrderWasReturned` stays valid.
- Condition: TC-204-U5 and TC-204-U6 in EP-005-T05.

**EP-005-V39 · MINOR · FIXED** – The new question "is there another return order" is a check before a write. Without a lock two dispatchers can both get "no". Corrected: `findByIdForUpdate`, as in `createOnBoard`. Condition: EP-005-T05 uses the locked read.

**EP-005-V34 · CLOSED** – In review round 5.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V26, V33, V35, V36 · INFO · OPEN** – Unchanged. V35 weighs a little more now, because more return orders start without totals.

### Not checked

- No Maven test was run in this round.
- A real race of two requests is not tested; the lock is checked by reading.

## Round 10 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit bacc96c

Checked: the design for EP-005-R17 (return orders made by hand) in section 6, T05 and section 8. No application code changed since bacc96c; the rest was not checked again. The verification ran in the session that wrote review round 6 and this design, so it is not independent.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK, wording corrected (V41) | Đ-63 item 7: with a return order for the whole order, the item of a delivery creates no further one. Item 8 says that a recorded shortfall stays known; T05 changes that sentence for this case |
| 2 Existing implementation | OK | `return_of_order_id` is set only by `returnRow` (`create`, `createOnBoard`) and kept by `UpdateOrderUseCase:138`. `SplitOrderUseCase` leaves it empty in the children, so splitting a return order does not make a false "by hand" |
| 3 Reuse | OK | `findReturnOrderIds` also gives cancelled ones and `BillingView.hasReturnOrder` only yes or no; neither can tell the two kinds apart. A new read is needed |
| 4 Architecture | OK | `dispatch` may call `OrderApi`; the work item query stays in the schema `dispatch` |
| 5 Database | OK | No migration. `ix_orders_return_of` and `ix_work_items_order` fit the queries |
| 6 API | OK | Same requests and the same error code; no change of `api/openapi.yaml` |
| 7 Security | OK | Permissions unchanged; both queries filter by company |
| 8 Transactions | Corrected (V40) | `create` and `createOnBoard` both lock the original order, so the second check in `attach` sees every return order made before. Lock order stays trips, then order. The attachment and `return_order_id` commit together. `EventRepublisher` repeats a failed listener up to 10 times |
| 9, 10 Tests, criteria | OK | TC-204-U7 and TC-204-I4 fail with the present code: it offers the whole order. The two existing tests that attach (`StopIssuesIT`, `shortfall-failed-reschedule.spec.ts`) make no return order by hand before |
| 11 Tasks | OK | Only T05 is open |

### Counterexamples tried

- Two trucks, return order by hand for the first: the item of the second must still close with `MANUAL`. Holds, because the answer is "unknown" and not "nothing left" (TC-204-I2).
- Two attachments for two issues of one delivery at the same moment: the second waits for the order, then sees the first return order together with its work item. No false refusal.
- The return order by hand is cancelled: it no longer counts, and attaching works again.
- The return order by hand is made after an automatic attachment: confirming the item does not call `attach` and still works; the return order by hand has no totals (EP-005-V37).

### Findings

**EP-005-V40 · MINOR · FIXED** – `cargoOf` reads the return orders and the work items without a lock. If it reads the work items first and an attachment commits in between, that return order looks as if it was made by hand, and the dispatcher gets a wrong 409. Corrected: return orders first. Condition: EP-005-T05 reads in this order.

**EP-005-V41 · MINOR · FIXED** – Section 6 kept the sentence that a recorded shortfall stays known, next to the new rule that it does not after a return order by hand. Corrected in section 6 and T05. Condition: TC-204-U7 covers it, and Đ-63 item 8 says it.

**EP-005-R17 · MINOR · OPEN** – Corrected in the design; condition: TC-204-U7 and TC-204-I4 in EP-005-T05.

**EP-005-V14 · MINOR · OPEN**, **EP-005-V26, V33, V35, V36 · INFO · OPEN** – Unchanged.

### Not checked

- No test was run in this round.
- The project owner was told that a later shortfall of the same order must then be returned by hand, and did not object; there is no answer in words.
- `REDELIVER` after a return order by hand stays possible, as before this plan.
