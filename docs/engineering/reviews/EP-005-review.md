# EP-005 - Review

## Round 1 · 2026-12-23 · CHANGES_REQUIRED · uncommitted changes on b43f1f3

Reviewed: the working tree of `feat/ENG-011-orders-next-step` against b43f1f3, with the new files that the implementation report names. The review ran in the session that wrote the code, so it is not independent. EP-005-R01, R02 and R03 were reproduced with one temporary JUnit test (real `StrandedOrders`, `ReturnCargo`, `RearrangedPickupPolicy` and `RearrangedPickupListener`; mocked stores), which was removed afterwards.

Not part of the review, changes of others: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

The plan goes to NEEDS_REVISION and not to IN_PROGRESS, because the cause of EP-005-R02 is a sentence of section 6.

### Findings

**EP-005-R01 · MAJOR · OPEN** – Goods from an earlier trip are not seen when the new trip also has a pickup of the same order (T03).
- Place: `dispatch/application/StrandedOrders.java`, `onBoard`; the cause is `TripCompletion.preloaded`, which counts an order as loaded from the start only if the trip has no pickup of it.
- Reproduce: order with two pickups and one delivery. Pickup 1 is done on trip A, then A is transferred. Trip B has pickup 2 and the delivery, both `PENDING`. `onBoard(B)` returns 0 orders, expected 1.
- Business impact: the dispatcher cancels trip B without the warning `CARGO_ON_BOARD` and gets no work item, although goods lie on a truck. The order itself is on the waiting list again. EP-005-T03-AC1 is not met. The work item for a skipped stop (T01) also says nothing about goods on board in this case.
- Technical impact: the same rule sets `loadedAtStart`, so the km of such a trip count as empty until pickup 2. That part is older than this plan.
- Correction: in `onBoard`, treat an order as loaded from the start if one of its pickups is done on another trip (`TripStore.findOrderTasks`) and a delivery is still open. Decide separately whether the km rule follows; it changes billing facts. Tests: the scenario above for a cancelled running trip and for a cancelled transfer draft.

**EP-005-R02 · MAJOR · OPEN** – A return order for one delivery hides the goods of the other deliveries (T05, T03).
- Place: `dispatch/application/ReturnCargo.java`, `cargoOf` (`hasReturnOrder`), and `StrandedOrders.loadedOrders`. `WorkItemStore.hasReturnOrder` asks only whether any work item of the order has a return order.
- Reproduce: order with two deliveries. The first is partly rejected and its rest is attached as a return order. The customer then cancels while the second delivery is `PENDING`. `lateCancel` is empty, expected a work item. Cancelling the trip instead gives no warning for this order.
- Business impact: the goods of the second delivery stay on the truck and nobody is told. EP-005-T05-AC1 ("always") is not met, and Đ-63 item 7 promises the opposite.
- Technical impact: the code follows section 6 ("Return order already exists: still nothing is offered"). The sentence is right only for a return order of the whole order.
- Correction: revise section 6 and TC-204-U1. Nothing is offered only if the return order covers the whole order, that is, if it came from an earlier late cancellation. If it belongs to the issue of one delivery, the other unfinished deliveries still give an item, with unknown quantities (`MANUAL`). Use the same rule in `loadedOrders`.

**EP-005-R03 · MAJOR · OPEN** – A failed last delivery counts as "delivered", and a redelivery opens a second work item (T07).
- Place: `order/domain/RearrangedPickupPolicy.java`, `afterDelivery`; `dispatch/application/RearrangedPickupListener.java`, texts and `on`.
- Reproduce, two items: the second attempt of pickup 2 is done on trip B; the delivery fails on trip A, is arranged again and succeeds on trip C. The event is published twice with different IDs, and two items open.
- Reproduce, wrong text: the only delivery fails while the second attempt of pickup 2 is unplanned. The pickup is cancelled, and the item says "Đơn đã giao xong".
- Business impact: the dispatcher reads that the order is delivered although it failed and usually gets a redelivery. EP-005-T07-AC2 ("exactly one open work item") is not met. All unit tests of the policy use a delivery that is `DONE`.
- Correction: keep the cancellation, so that a failed order still ends, but use a text that fits a failed delivery, and open no second item while one for the same point is open. Tests: last delivery `FAILED`, with an unplanned retry and with one done on another trip; then a redelivery.

**EP-005-R04 · MINOR · OPEN** – TC-203-I2 does not check that `OrderCompleted` is sent once.
- Place: `backend/src/test/java/vn/anlogistics/tms/execution/GoodsNotReadyIT.java`. It counts statement lines, and there is one line per order however often the event arrives.
- Impact: a second `OrderCompleted` would not be noticed. Section 8 asks for this check.
- Correction: count the changes to a final status, or the events, for this order.

**EP-005-R05 · INFO · OPEN** – After a skipped stop and a later cancellation of the order, two work items are open: the old one still advises to plan the order again. Đ-63 item 7 speaks only of the cancellation. Closing the old item together with the order would help the dispatcher.

**EP-005-R06 · INFO · OPEN** – The change is far above 400 changed lines. Seven tasks in one pull request are hard to review; one pull request per batch is possible only with care, because T04 to T07 touch the same files.

### Checked without a finding

- States and next step: `OrderStatusCalculator` and `findWaiting` agree on orders without goods (`PICKING_UP`, not listed) and loaded orders (listed). A cancelled point counts as finished, also in the admin dialog.
- Module boundaries: `order` calls nothing in `dispatch`; the event is in `shared.events.order`; new listeners carry `@SystemOnly`.
- Concurrency: the listener for cancelled orders locks all trips of the order in ID order before it cancels tasks; `attach` does the same for its two trips. Repeated events are filtered. A pickup that is finished while `order` cancels the point stays `DONE`.
- Statement: a failed pickup sets no first pickup time and is no redelivery. Closed versions are not touched.
- Customers: a failed pickup sends neither "picked up" nor "delivery failed". The report "first attempt success" looks only at deliveries.
- API: one optional request field, contract and client types changed together. Permission unchanged. No personal data in new log lines or audit records.
- Database: no migration; the new subqueries use `ix_order_points_order` and `ix_order_points_previous`.
- Driver app: the rule for hiding deliveries equals the server rule within one trip. T02 was checked in code and test: names, way back, exactly one event.

### Not reviewed or not proven

- No CI run exists: nothing is committed and there is no pull request. All `CI_PENDING` rows stay open. `GoodsNotReadyIT`, `LateCancelIT` and the new cases in `StopIssuesIT`, `DispatchBoardIT` and `TripEditingIT` have never run.
- TC-202-E1 and TC-203-E1 (staging) are open.
- EP-005-V14 (DEC-07, DEC-08) is open. EP-005-V18 stays FIXED until TC-203-I2 has run and EP-005-R03 is corrected.
- The unit suites were not run again; the evidence is from today and no code changed since.

## Round 2 · 2026-12-23 · CHANGES_REQUIRED · uncommitted changes on b43f1f3

Reviewed: EP-005-R01 to R04, EP-005-V18 to V22 and the changes of batch 4. The rest was not read again. The review ran in the session that wrote the code, so it is not independent. The new findings were reproduced with cases in temporary copies of `StrandedOrdersTest`, `RearrangedPickupListenerTest` and `ReturnCargoTest` (real classes, mocked stores), which were removed afterwards.

The plan goes to NEEDS_REVISION, because EP-005-T03 prescribes the rule that causes EP-005-R07.

### Findings of round 1

| ID | State | Evidence |
| --- | --- | --- |
| EP-005-R01 | CLOSED | The reported case is covered by TC-202-U3. A second way to the same result is EP-005-R07 |
| EP-005-R02 | CLOSED | `returnCoverage` is used by `ReturnCargo.cargoOf` and `StrandedOrders.allReturned`; TC-204-U1, TC-202-U3 |
| EP-005-R03 | CLOSED | Text and single item per point: TC-203-U9 |
| EP-005-R04 | FIXED | The check is in `GoodsNotReadyIT`, but it has never run |
| EP-005-R05, R06 | OPEN | Unchanged, INFO |

### New findings

**EP-005-R07 · MAJOR · OPEN** – Goods from another trip are missed when the present trip was created first (T03).
- Place: `dispatch/application/StrandedOrders.java:96`, `loadedEarlier`: `takeWhile` reads only trips created before this one. Orders can be added to an existing trip (`UpdateTripUseCase.addOrders`), so creation order is not loading order.
- Reproduce: draft trip B exists. Trip A is created later, loads pickup 1 and is cancelled. The dispatcher adds the order to B, with pickup 2 and the delivery. B starts and is cancelled before pickup 2. `loadedOrders(B)` is empty, expected one order.
- Business impact: the same as EP-005-R01: no warning `CARGO_ON_BOARD` and no work item for goods on a truck. EP-005-T03-AC1 is not met.
- Technical impact: the rule comes from the correction EP-005-V20 in the plan, so the plan has to change.
- Correction: decide by state, not by creation. A pickup done on another trip counts, unless that trip is still `IN_PROGRESS`, because then the goods are on that truck. In doubt this gives a warning too many, not one too few. Tests: the case above; pickup done on another running trip.

**EP-005-R08 · MAJOR · OPEN** – A waiting pickup is not cancelled, or loaded goods are called "not picked up", when a trip that was created later has an old task of the same point (T07).
- Place: `dispatch/application/RearrangedPickupListener.java:107`, `active`: it takes the task of the trip created last, also if that task is `CANCELLED`.
- Reproduce: the second attempt of pickup 2 was planned on trip C and removed again (the task stays as `CANCELLED`). It is then added to draft B, which is older than C. The last delivery ends on trip A.
  - Task on B `PENDING`: `applyToTrip` is not called. The point is `CANCELLED` in `order`, but the pickup stays on trip B.
  - Task on B `DONE`: the work item says that the goods are not on the truck.
- Business impact: a driver goes to a warehouse for goods that have no delivery any more, or the office looks for goods in the wrong place. EP-005-T07-AC1 is not met.
- Technical impact: present since batch 2; round 1 missed it.
- Correction: take the one task that is neither `CANCELLED` nor `TRANSFERRED`; `uq_stop_tasks_active` guarantees that there is at most one. Fall back to the last one. Tests: both cases above.

**EP-005-R09 · MINOR · OPEN** – Goods of one order can get two return orders (T05, T07).
- Place: `dispatch/application/ReturnCargo.java:147`: `returnCoverage` is asked only for items without a stop task. `OrderReturnService.createOnBoard` has no check either.
- Reproduce: a delivery fails (item 1). The order is then cancelled late, or a rearranged pickup is loaded on another running trip (item 2). The dispatcher attaches a return order for item 2, then for item 1. `cargoOf` still returns the whole cargo for item 1.
- Business impact: two return orders and two statement lines for the same goods. It needs two decisions by the dispatcher.
- Technical impact: older than this plan for late cancellation; EP-005-T07 adds a second way.
- Correction: refuse an item of a delivery if another item has a return order for the whole order. Do not use the coverage of the same delivery: one task may have several issues with one return order each (Đ-41).

### Checked without a finding

- `returnCoverage` and `existsForPoint` read only the schema `dispatch` and filter by company. Their conditions were tried on PostgreSQL 18.
- The order of the texts and the advice match BR-05 and Đ-63. `deliveryFailed` is read after the point was updated.
- `hasReturnOrder` has no caller left in `dispatch`; the method of the same name in `order` is another one.
- No test was removed. The assertion for `CargoOnBoard.remaining` became stricter.
- The new event field is no compatibility problem: the event was never released.

### Not reviewed or not proven

- No pull request and no CI run exist for the branch (`gh pr list` is empty). All `CI_PENDING` rows stay. The integration tests of this plan have never run.
- TC-202-E1 and TC-203-E1 (staging) and EP-005-V14 (DEC-07, DEC-08) are open.
- The full suite was not run again; its result is from today, and no code changed since.

## Round 3 · 2026-12-24 · CHANGES_REQUIRED · commit e352b01

Reviewed: EP-005-R04, R07 to R09, V18, V23 to V25, the changes of batch 5, the two test commits after it (5797648, e352b01) and the CI results of the pull request https://github.com/anhduc3820/an-logistics/pull/116. The rest was not read again. The review ran in the session that wrote the code, so it is not independent. EP-005-R10 and R11 were reproduced with two cases in a temporary copy of `ReturnCargoTest` (real `ReturnCargo`, mocked stores), which was removed afterwards.

Not part of the review, changes of others: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

The plan goes to NEEDS_REVISION, because the cause is the design: "One work item per cancelled order" in EP-005-T06 (V02) and Đ-63 item 7.

### Findings of earlier rounds

| ID | State | Evidence |
| --- | --- | --- |
| EP-005-R04 | CLOSED | `GoodsNotReadyIT` counts distinct `OrderCompleted` event IDs; the query ran in CI |
| EP-005-R07, V23 | CLOSED | `StrandedOrders.loadedElsewhere` decides by trip state; TC-202-U3 has the trip that was created first and the running trip |
| EP-005-R08, V24 | CLOSED | `RearrangedPickupListener.activeTask`, read again by task ID after the lock; TC-203-U7 |
| EP-005-R09, V25 | CLOSED | `ReturnCargo.cargoOf` asks `returnCoverage` without the own item; TC-204-U1 |
| EP-005-V18 | CLOSED | TC-203-U7 and TC-203-I2 pass |
| EP-005-R05, R06, V26 | OPEN | Unchanged, INFO |
| EP-005-V14 | OPEN | DEC-07 and DEC-08 are not confirmed; blocks acceptance of T03 and T04 |

### New findings

**EP-005-R10 · MAJOR · OPEN** – A late cancellation sees only one truck when the goods of the order are on two (T05, T06).
- Place: `dispatch/application/ReturnCargo.java`, `cargoOf` (`findFirst` on the finished pickups) and `lateCancel`; `OrderCancelledListener.on` opens one item.
- Reproduce: order with two pickups and one delivery. Trip A loads pickup 1, pickup 2 is not ready and is arranged again. Trip B loads the second attempt of pickup 2. The customer cancels while the delivery on A is `PENDING`. Result: one item, on trip A, with `quantities = null`, which means the whole order. Expected: the goods on B are named too, and no known quantity is offered.
- Business impact: nobody is told about the goods on truck B. If the dispatcher chooses "Trả hàng trên chuyến", the driver of A gets a return for goods that are not on the truck, and the statement line of the return order has the full quantity. EP-005-T05-AC1 is not met. The case is rare: it needs a rearranged pickup and a cancellation before the delivery.
- Technical impact: verification round 5 named this as a known limit, but only for the place of the return pickup, not for the quantity and the missing item. With `dispatch.return_auto_attach` (default off) the wrong return order is created without a person.
- Correction: decide the rule first. Proposal: one item per trip that has a finished pickup whose goods are not returned; as soon as goods are on more than one truck, the quantities are unknown, so only `MANUAL` is possible. After a transfer all goods count for the trip that took over. Đ-63 item 7 changes with it. Tests: the case above, with B running and with B completed.

**EP-005-R11 · MAJOR · OPEN** – The work item of a rearranged pickup offers the goods of the other truck (T07).
- Place: the same `findFirst` in `ReturnCargo.cargoOf`; it does not use the point that the item names (`source_ref_type = 'OrderPoint'`). The admin shows the return buttons for every `STOP_ISSUE` item (`WorkItemsPanel.tsx`).
- Reproduce: as above, but the delivery on A ends as `FAILED` while pickup 2 is loaded on B. Item 1 belongs to the failed delivery on A, item 2 to the pickup on B. For item 2 `cargoOf` returns trip A and the whole quantity.
- Business impact: attaching item 2 puts a return of the whole order on trip B, which has only a part. By the rule of EP-005-V25 the real goods on A are then refused as already returned. The text of the item advises a redelivery, but the button is there and is accepted. By reading, `createOnBoard` has no check that would stop it.
- Technical impact: EP-005-T07 added this kind of item without a rule for `ReturnCargo`.
- Correction: for an item with an order point, take the pickup of that point, with unknown quantities, or refuse to attach. A return order from it must not count as "whole order" in `returnCoverage`. Tests: the case above, then item 1 can still be attached.

**EP-005-R12 · MINOR · OPEN** – TC-205-I2 asks for the right loaded km, but nothing checks them.
- Place: `backend/src/test/java/vn/anlogistics/tms/execution/LateCancelIT.java`, `BR26_cancelAfterTransferReturnsTheGoodsOnTheSecondTrip`: it completes the second trip and checks only the tasks.
- Impact: Đ-63 item 9 (loaded from the start) could break unnoticed; the value goes into billing facts.
- Correction: check the loaded km, or `loadedAtStart` in `TripCompleted`, of the second trip.

**Decision of the project owner, 2026-12-24 (R10, R11):** each truck that still has goods of the order gets its own work item. While goods are on more than one truck the quantities are unknown: nothing is attached to a trip, the dispatcher creates the return order by hand. The findings stay OPEN until the plan and the code follow.

### Checked without a finding

- CI at e352b01 is green: 1074 unit tests, 148 and 1089 integration tests, 21 Playwright tests. The log shows that each integration test class of this plan ran.
- The commits after batch 5 change only `DriverTripScenario` and `LateCancelIT`: complete proof (BR-12) and a photo that is uploaded for the order. No assertion was weakened, no application code changed.
- `loadedElsewhere` can give a warning too many after a completed trip; the plan accepts that.
- If the active task ends between the first reading and the lock, the listener reads the final state by ID, so text and trip agree.

### Not reviewed or not proven

- TC-202-E1 and TC-203-E1 (staging, manual) are open. T03 and T04 stay REVIEW_REQUIRED for that reason and for EP-005-V14.
- T06 stays REVIEW_REQUIRED, because EP-005-R10 may change its design.
- The unit suites were not run again here; CI ran them on the reviewed commit.

## Round 4 · 2026-12-24 · CHANGES_REQUIRED · commit 29d595e

Reviewed: EP-005-R10 to R12, V31 and the changes since the last round, `git diff e352b01 29d595e`: `GoodsPlaces`, `ReturnCargo`, `OrderCancelledListener`, `RearrangedPickupListener`, `TripStore`, `WorkItemStore`, their tests, and the documents. Also read: `OrderReturnService`, `StopTaskChangedListener` and `ResolveReturnUseCase`, because the change relies on them. Pull request: https://github.com/anhduc3820/an-logistics/pull/116. The context of this session holds a summary of earlier work on the plan, so the review is not fully independent.

Not part of the review, changes of others in the working tree: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

The plan goes to NEEDS_REVISION: section 6 makes the manual return order the only way when quantities are unknown, but says nothing about the quantities that this return order gets.

### Findings of earlier rounds

| ID | State | Evidence |
| --- | --- | --- |
| EP-005-R10 | CLOSED | `GoodsPlaces.of` names each truck, `OrderCancelledListener` opens one item per place; TC-204-U3 and TC-204-I2. What happens after `MANUAL` is the new finding R13 |
| EP-005-R11 | CLOSED | `ReturnCargo.cargoOf` takes the pickup of the point that the item names, always with unknown quantities; TC-203-U11 |
| EP-005-R12 | CLOSED | `LateCancelIT` checks `loadedAtStart` of the second trip; passes in CI |
| EP-005-V31 | CLOSED | The condition applies only to several pickups; TC-204-U4, and `StopIssuesIT` (TC-204-I3, unchanged) passes in CI |
| EP-005-R05, R06, V26, V33 | OPEN | Unchanged, INFO |
| EP-005-V14 | OPEN | DEC-07 and DEC-08 are not confirmed; blocks acceptance of T03 and T04 |

### New findings

**EP-005-R13 · MAJOR · OPEN** – The manual return order carries the totals of the whole order although the system says that the quantities are unknown (T05).
- Place: `order/application/OrderReturnService.java:92` (`wholeOrder` looks only at the deliveries) and `:284-287` (copies weight, volume, packages and pallets).
- Reproduce: order of 10000 kg and 100 packages with two pickups, done on trip A and trip B, one delivery not done, late cancellation. Two items open, both say "tạo đơn trả thủ công". `POST /orders/{id}/return` for each truck: both return orders have 10000 kg and 100 packages. With the second pickup `FAILED` the only return order also has 10000 kg. With one of two deliveries done the totals are empty, as intended. Reproduced with the real service and mocked stores outside the repository.
- Business impact: Đ-63 item 8 is not met. The return dialog shows no quantity, so the dispatcher does not notice it. The statement line starts from these totals (`StatementLineAssembler.java:139`), so the customer's statement can show the returned goods twice, or goods that were never loaded, unless somebody edits the return order. The case is rare: several pickups and a late cancellation or a failed delivery.
- Technical impact: `OrderReturnService` is older than the plan and unchanged by it. But since batch 6 these cases can only be resolved by hand, and the title of the item sends the dispatcher there. No test checks the totals of a manual return order.
- Correction: copy the totals only if the quantities are known, otherwise leave them empty, as for a partial return. `order` can decide this alone: one pickup, or all latest pickups done on the same trip (`order_points.trip_id`). After a transfer with pickups on both trips this gives "unknown" once too often, which is safe. Tests: the cases above, and a single pickup with unchanged totals. Tab 4 (`POST /orders/{id}/return`) and Đ-63 item 8 should say so.

**EP-005-R14 · INFO · OPEN · NEEDS_VERIFICATION** – The trucks with goods are determined before the trips are locked (T05).
- Place: `dispatch/application/OrderCancelledListener.java:70` reads, `:79` locks.
- Scenario: a pickup on another trip is recorded between the two lines. Its task is then `DONE`, is not cancelled and gets no item. The gap is very short, and reading before locking is older than this round. Not reproduced.
- Recommended: determine the places again after the lock.

### Checked without a finding

- CI at 29d595e is green: 1086 unit tests, 149 and 1089 integration tests, 21 Playwright tests, all with 0 failures.
- `updated_at` is a safe source for the time of a cancellation: every caller of `cancelTask` takes only pending tasks, and `updateProof` touches only pending or new ones, so a cancelled task never changes again.
- After the late cancellation the delivery task is `CANCELLED`. `cargoOf` still finds the goods for each item, also after a transfer, because it falls back to the first place.
- All trips are locked in ID order, before anything is changed. The new query stays in the schema `dispatch` and filters by company.
- Tests: the steps that moved to `DriverTripScenario` are identical; no assertion was removed or weakened.
- No migration, API contract or frontend file changed in this round. BR-06 in tab 2, tab 4 and Đ-63 items 7 and 8 match the code of `dispatch`.

### Tasks

- T06 and T07: ACCEPTED. All criteria are confirmed and no `CI_PENDING` row is left.
- T05: back to READY because of R13. Its three criteria are confirmed; the correction needs a further one for the return order.
- T03 and T04: stay REVIEW_REQUIRED (staging tests, EP-005-V14).

### Not reviewed or not proven

- TC-202-E1 and TC-203-E1 (staging, manual) are open.
- R13 was not run through the API or the statement; the way into the statement line was read in the code.
- The parts accepted in earlier rounds were not read again.

## Round 5 · 2026-12-24 · CHANGES_REQUIRED · commit 83ddd52

Reviewed: EP-005-R13, V34 and the changes since the last round, `git diff 29d595e 83ddd52`: `OrderReturnService`, `OrderRulesGapTest`, `LateCancelIT`, tab 4 and Đ-63 item 8. Also read again, because the last rounds were not independent: `GoodsPlaces`, `ReturnCargo`, `StrandedOrders`, `OrderCancelledListener`, `RearrangedPickupListener`, `CancelTripUseCase`, `TripCompletion.releaseUnfinished`, `OrderStatusCalculator`, `RearrangedPickupPolicy`. Pull request: https://github.com/anhduc3820/an-logistics/pull/116. This session did not write the code.

Not part of the review, changes of others in the working tree: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

The plan goes to NEEDS_REVISION: section 6 prescribes the rule that causes EP-005-R15 ("As today, every delivery must be returned", "An order with a single pickup stays as it is").

### Findings of earlier rounds

| ID | State | Evidence |
| --- | --- | --- |
| EP-005-R13 | CLOSED | `OrderReturnService.allGoodsTogether`; the reported cases give empty totals: TC-204-U5, and TC-204-I2 with one return order per truck passes in CI |
| EP-005-V34 | CLOSED | Its condition is met (TC-204-U5, TC-204-I2). The sentence "It never says known when `dispatch` does not" is not true, see EP-005-R15 |
| EP-005-R05, R06, R14, V26, V33, V35, V36 | OPEN | Unchanged, INFO |
| EP-005-V14 | OPEN | DEC-07 and DEC-08 are not confirmed; blocks acceptance of T03 and T04 |

### New findings

**EP-005-R15 · MAJOR · OPEN** – A second manual return order copies the totals of the whole order although a part of the goods already has a return order (T05).
- Place: `order/application/OrderReturnService.java:92-97`. `wholeOrder` counts the latest deliveries that can be returned. It does not ask whether the order already has a return order. `returnableDeliveries` (`:331`) keeps a `FAILED` delivery in the list for ever.
- Reproduce: order of 10000 kg and 100 packages, one pickup, two deliveries, one trip. Run with the real service and mocked stores outside the repository:
  1. Delivery 1 fails, delivery 2 is open. Work item, `MANUAL`, `POST /orders/{id}/return`: no totals, one pickup point. Correct; the dispatcher enters the weight.
  2. The customer cancels late, or delivery 2 fails as well. `ReturnCargo.cargoOf` says "unknown" (several deliveries), so `MANUAL` is the only return. The second return order has 10000 kg and 100 packages, and delivery 1 is a pickup point again.
- Business impact: the goods of delivery 1 are in two return orders. The statement line starts from these totals (`StatementLineAssembler.java:139`), so the customer's statement shows more returned goods than were loaded, unless somebody edits the order. The return dialog shows no quantity. Two deliveries that fail one after the other are more common than the case of EP-005-R13.
- Technical impact: EP-005-T05-AC4 is not met. The behaviour is older than the plan (same condition at b43f1f3). But this plan decided that a return order covers only its own delivery (EP-005-V19), that such cases are resolved by hand, and that totals stay empty when the quantities are unknown.
- Correction: copy the totals only if the order has no other return order that is not cancelled. `OrderStore.hasReturnOrder` answers exactly this and needs no call to `dispatch`. Section 6, Đ-63 item 8 and tab 4 say so. A single return order for all deliveries keeps its totals. Tests: the two cases above; an earlier return order that was cancelled (totals copied).
- To decide in the revision: whether the repeated pickup point of delivery 1 is accepted. `order` has no link from a return order to the deliveries it covers, so removing the point would need more than this correction.
- **Decision of the project owner, 2026-12-24:** the repeated pickup point is accepted; the dispatcher removes it. Only the totals are corrected.

**EP-005-R16 · INFO · OPEN** – In `LateCancelIT.java:187` the comment about photos of the office now stands above `createReturn`; it belongs to `uploadForOrder`.

### Checked without a finding

- CI at 83ddd52 is green: 1088 unit tests, 149 and 1089 integration tests with 0 failures; `LateCancelIT` 5, `StopIssuesIT` 5, `GoodsNotReadyIT` 2, `TripEditingIT` 12, `DispatchBoardIT` 5.
- `allGoodsTogether`: `UNPLANNED` and cancelled points have no trip, and those states are refused before the trips are compared. A result that has not reached `order` yet gives "unknown". `UpdateTripUseCase.removeOrders` removes only whole orders whose tasks are all `PENDING`, so a delivery cannot leave the trip between two pickups.
- `createOnBoard` is unchanged, and `attach` still refuses unknown quantities.
- Tests: the new unit test fails without the change (evidence of batch 8); the request in `LateCancelIT` moved to a helper without losing an assertion.
- No migration, API contract, permission or frontend file changed in this round. The answer holds no new personal data.

### Tasks

- T05: back to READY because of R15. AC1 to AC3 stay confirmed, AC4 is not.
- T03 and T04: stay REVIEW_REQUIRED (staging tests, EP-005-V14). T01, T02, T06 and T07 stay ACCEPTED.

### Not reviewed or not proven

- TC-202-E1 and TC-203-E1 (staging, manual) are open.
- R15 was not run through the API or the statement; the answer of `ReturnCargo` and the way into the statement line were read in the code.
- Playwright: 20 passed and 1 flaky. `driver-offline-sync.spec.ts:204` (two drivers on one phone) ran into its timeout and passed on the retry. The test belongs to EP-004; whether this branch has an influence was not examined. NEEDS_VERIFICATION

## Round 6 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit bacc96c

Reviewed: EP-005-R15, R16, V37, V38, V39 and the changes since the last round, `git diff 83ddd52 bacc96c`: `OrderReturnService`, `ReturnCargo`, their tests, BR-06 in tab 2, two rows of tab 4 and Đ-63 item 8. Also read, because the diff relies on it: `WorkItemStore.returnCoverage`, `OrderStore.hasReturnOrder`, `ResolveReturnUseCase`, `CreateReturnOrderUseCase`, `OrderFacade`, and the two places in the admin app that create a return order. Pull request: https://github.com/anhduc3820/an-logistics/pull/116. This session did not write the code.

Not part of the review, changes of others in the working tree: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

Conditions: EP-005-V14 (DEC-07 and DEC-08), the staging tests TC-202-E1 and TC-203-E1, and a decision about EP-005-R17.

### Findings of earlier rounds

| ID | State | Evidence |
| --- | --- | --- |
| EP-005-R15, V37 | CLOSED | `OrderReturnService.java:95-104`. The case of round 5, run again with the real service and mocked stores: the second return order has no totals. TC-204-U5 also covers a cancelled earlier return order |
| EP-005-V38 | CLOSED | `OrderReturnService.java:99-102` looks at every attempt; `ReturnCargo.java:180-183` applies both conditions to a failed delivery. TC-204-U5, TC-204-U6 |
| EP-005-V39 | CLOSED | `OrderReturnService.java:72` reads with the lock, before `hasReturnOrder` is asked |
| EP-005-R16 | CLOSED | The comment stands above `uploadForOrder` again |
| EP-005-R05, R06, R14, V26, V33, V35, V36 | OPEN | Unchanged, INFO |
| EP-005-V14 | OPEN | DEC-07 and DEC-08 are not confirmed; blocks acceptance of T03 and T04 |

### New findings

**EP-005-R17 · MINOR · OPEN** – `dispatch` does not see a return order that was made by hand, so an open work item can return the same goods again (T05).
- Place: `dispatch/infrastructure/WorkItemStore.java:386`, `returnCoverage` reads only `work_items.return_order_id`, and `POST /orders/{id}/return` never fills it. `OrderReturnService.createOnBoard` (`:117`) does not ask `hasReturnOrder`.
- Reproduce: order of 10000 kg and 100 packages, one pickup, one delivery, trip still running. The delivery fails and a work item opens. The office creates the return order on the order page (`OrderDetailPage.tsx:95` offers it) and leaves the item open. Somebody then presses "attach to trip" on the item (`WorkItemsPanel.tsx`). With the real `OrderReturnService` and mocked stores both return orders have 10000 kg and 100 packages. In the opposite order the second one has no totals, since this batch. That `cargoOf` lets the item through was read in the code, not run.
- Business impact: two return orders for the same goods, one of them on the driver's trip, and too much returned weight in the statement.
- Technical impact: the last sentence of Đ-63 item 7 (a return order for the whole order exists, so the item of a delivery creates no further one) holds only for return orders made from a work item. Section 6 of the plan describes it that way.
- Severity: MINOR, as EP-005-R09, which had the same effect: it needs two office actions for the same goods, no criterion of the plan is broken, and it is older than the plan (`WorkItemStore.hasReturnOrder` at b43f1f3 read the same column). If the project owner reads Đ-63 item 7 as covering return orders made by hand, it is MAJOR.
- Correction: in `cargoOf`, treat the quantities as unknown, or the goods as returned, if the order has a return order that is not cancelled and belongs to no work item. `dispatch` may ask `OrderApi` for this. Do not refuse in `createOnBoard`: one delivery can have several issues with one return order each (Đ-41 item 9). This changes section 6, so the plan needs NEEDS_REVISION first; otherwise record it as ACCEPTED_RISK.

### Checked without a finding

- CI at bacc96c is green: 1091 unit tests, 149 and 1089 integration tests with 0 failures; `LateCancelIT` 5, `StopIssuesIT` 5, `OrderApiIT` 7, `GoodsNotReadyIT` 2, `TripEditingIT` 12, `DispatchBoardIT` 5, `TripTransferIT` 6. Playwright: 21 passed, none flaky; the test that was flaky in round 5 passed at the first try.
- Locks: `create` locks the original order, then takes the number of the new one, in the same order as `createOnBoard`. `dispatch` locks trips before the order; `create` locks no trip, so no cycle was found.
- A return order that is cancelled at the same moment is not locked. The result is then "no totals", which is the safe side.
- A recorded shortfall stays known: the branch for an issue comes first in `cargoOf` and did not change.
- Existing tests: only the stub of the read changed (`findById` to `findByIdForUpdate`); no assertion was removed or weakened.
- No migration, API contract, permission or frontend file changed. BR-06, tab 4 and Đ-63 item 8 match the changed code.

### Tasks

- T05: ACCEPTED. AC1 to AC4 are confirmed, no `CI_PENDING` row is left, and R17 is MINOR.
- T03 and T04: stay REVIEW_REQUIRED (staging tests, EP-005-V14). T01, T02, T06 and T07 stay ACCEPTED.

### Not reviewed or not proven

- TC-202-E1 and TC-203-E1 (staging, manual) are open.
- No test runs two requests for a return order at the same moment; the lock was checked by reading.
- The integration tests execute `hasReturnOrder`, but none has a result that depends on its answer; the unit test mocks it. The query was checked by reading.
- That the new unit tests fail without the change was taken from the evidence of batch 9 and not repeated.
- The parts accepted in earlier rounds were not read again.
- In section 13 "Specification and `api/openapi.yaml` match the code" stays open because of R17 (Đ-63 item 7).

### Decision after round 6

**Project owner, 2026-12-24:** EP-005-R17 is corrected, not accepted as a risk. The rule is written in section 6 and in EP-005-T05 (AC5, TC-204-U7, TC-204-I4). Because the design changed, the plan goes to NEEDS_REVISION and T05 back to READY. R17 stays OPEN until the code follows.

## Round 7 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 4569e30

Reviewed: EP-005-R17, V40, V41 and the changes since the last round, `git diff bacc96c 4569e30`: `ReturnCargo`, `WorkItemStore`, `OrderApi`, `OrderFacade`, `OrderStore`, `ReturnCargoTest`, `LateCancelIT`, BR-06 in tab 2, the row `resolve-return` in tab 4, Đ-63 items 7 and 8, and one Playwright test. Also read, because the diff relies on it: `OrderReturnService`, `ResolveReturnUseCase`, `StopIssueListener`, `OrderCancelledListener`, `SplitOrderUseCase`, and `tripActions.ts` and `TripActions.tsx` of the driver app. Pull request: https://github.com/anhduc3820/an-logistics/pull/116.

Not part of the review, changes of others in the working tree: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

Conditions: EP-005-V14 (DEC-07 and DEC-08) and the staging tests TC-202-E1 and TC-203-E1.

### Findings of earlier rounds

| ID | State | Evidence |
| --- | --- | --- |
| EP-005-R17 | CLOSED | `ReturnCargo.java:177` makes the quantities unknown, `:282` asks again under the lock on the original order. TC-204-U7; TC-204-I4 on the real database: `ATTACH_TO_TRIP` 409, `MANUAL` 200, one return order |
| EP-005-V40 | CLOSED | `ReturnCargo.java:361-362` reads the return orders before the work items; `BR06_readsReturnOrdersBeforeWorkItems` |
| EP-005-V41 | CLOSED | The new check comes before the branch for a recorded issue (`ReturnCargo.java:177-182`); Đ-63 item 8 says the same; TC-204-U7 |
| EP-005-R05, R06, R14, V26, V33, V35, V36 | OPEN | Unchanged, INFO |
| EP-005-V14 | OPEN | DEC-07 and DEC-08 are not confirmed; blocks acceptance of T03 and T04 |

### New findings

**EP-005-R18 · INFO · CLOSED** – A file outside the plan changed.
- Place: `frontend/e2e/driver-offline-sync.spec.ts:224-227`, commit 4569e30. TC-101-E1 belongs to EP-004.
- Reason: CI of df37b43 was red, because this test failed in both attempts (https://github.com/anhduc3820/an-logistics/actions/runs/51411877307). Opening a trip already queues `TRIP_SEEN` (`tripActions.ts:25`), so the text about waiting entries could appear before `TRIP_ACCEPTED` was stored, and the test reloaded the page too early.
- Impact: none on the application. The test now also waits until the button is gone, which happens after the local write (`tripActions.ts:36-38`). No assertion was removed. That this was the cause was read in the code, not reproduced; the test passed at the first try in the next run.
- Correction: none.

**EP-005-R19 · INFO · OPEN** – No test shows that a cancelled return order made by hand no longer counts (T05).
- Place: `order/infrastructure/OrderStore.java:272-280`, `status <> 'CANCELLED'`. TC-204-U7 mocks the answer of this query, and TC-204-I4 has no cancelled return order.
- Scenario: if the condition were lost, an order whose manual return order was cancelled could never get a return order attached again. The dispatcher would have to use `MANUAL`; no goods would be returned twice.
- Recommended: add a cancelled return order to TC-204-I4 when that test is changed next.

### Checked without a finding

- CI at 4569e30 is green: 1094 unit tests, 150 and 1089 integration tests with 0 failures; `LateCancelIT` 6, `StopIssuesIT` 5, `OrderApiIT` 7, `GoodsNotReadyIT` 2, `TripEditingIT` 12, `DispatchBoardIT` 5, `TripTransferIT` 6. Playwright: 21 passed.
- Two users at the same moment: `create` and `createOnBoard` both lock the original order. Whichever comes second sees the first one, because the default isolation (read committed) is not changed anywhere. If the attachment comes first, the manual return order has no totals (EP-005-V37).
- A return order that is cancelled between the two reads can look like one made by hand. The result is a 409 or an item without a return order, which is the safe side.
- Automatic attachment: a refusal in `attach` rolls back the listener with its entry in `ProcessedEventRegistry`, so the event is sent again.
- An item that already has its own return order can still be confirmed: `ResolveReturnUseCase` then does not call `attach`.
- Splitting a return order does not copy the link to the original order (`SplitOrderUseCase`), so its parts are not taken for return orders made by hand.
- Both new queries filter by company, stay in their own schema and use existing indexes (`ix_orders_return_of`, `ix_work_items_order`). `dispatch` may call `order`.
- No existing test, migration, API contract, permission or application file of the frontend changed in this round. BR-06, tab 4 and Đ-63 items 7 and 8 match the code.

### Tasks

- T05: ACCEPTED. AC1 to AC5 are confirmed and no `CI_PENDING` row is left.
- T03 and T04: stay REVIEW_REQUIRED (staging tests, EP-005-V14). T01, T02, T06 and T07 stay ACCEPTED.

### Not reviewed or not proven

- TC-202-E1 and TC-203-E1 (staging, manual) are open.
- No test runs two real requests at the same moment; the locks were checked by reading, and the second check in `attach` is tested with mocks.
- That the 3 new unit tests fail without the change was taken from the evidence of batch 10 and not repeated.
- The parts accepted in earlier rounds were not read again.
