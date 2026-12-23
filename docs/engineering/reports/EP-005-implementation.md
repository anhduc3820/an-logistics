# EP-005 - Implementation

Paths: `dispatch`, `order`, `execution`, `settlement` are below `backend/src/main/java/vn/anlogistics/tms`.

## Batch 1 · 2026-12-23 · T01, T02, T03 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T01 | New `StrandedOrders`; `TripCompletion`, `CargoOnBoard`, `WorkItemStore`, `OrderCancelledListener`, `OrderStore.findWaiting`, `OrderApi`; e2e `shortfall-failed-reschedule.spec.ts`; tabs 2, 4, 5 | `TripCompletionTest`, `TripBillableTest`, `CargoOnBoardTest`, `TripOrderListenersTest`: 13 run, 0 failures. ITs and e2e wait for CI |
| EP-005-T02 | `CompleteTripSheet.tsx`, `StopExecution.tsx`, `vi.ts` (driver) | `StopExecution.test.tsx`: 9 passed |
| EP-005-T03 | `CancelTripUseCase`, `StrandedOrders`, `TripStore.isTransferTarget`, `TripController`, contract and client types, `statuses.ts`, admin `TripDrawer.tsx`, tabs 2, 4 | 64 run, 0 failures; admin `dispatch.test.tsx`: 14 passed. ITs wait for CI |

Full suites: `./mvnw -o verify -DskipITs`: 1015 run, 0 failures, BUILD SUCCESS. `pnpm verify`: exit 0.

Deviations from the plan:

- T01: TC-011-I1 and I2 are in `StopIssuesIT`, not in `StopMilestonesIT`.
- T03: an order whose delivery already failed is named in the warning, but gets no second work item, because its stop issue opened one.
- T03: `ReturnCargo` needed no change.

Open issues: EP-005-V14, see the end.

Next task: EP-005-T04

## Batch 2 · 2026-12-23 · T04, T07 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T04 | New `FailedPickupPolicy`; `DriverStopActions`, `TripOrderChanges`, `TripPlanning`, `TripStore`, `StopIssuePolicy`, `StopIssueEventHandler`, `OrderFacade`, `OrderStatusCalculator`, `OrderLifecyclePolicy`, `RescheduleOrderUseCase`, `StatementLineAssembler`; driver `exceptionActions.ts`, `ExceptionSheet.tsx`, `localEffects.ts`; admin `orderForm.ts`, `OrderDetailPage.tsx`, `OrderDialogs.tsx`; tabs 2, 4, 5, new Đ-63 | 188 run, 0 failures; driver `exceptionActions.test.ts`: 9 passed; admin orders: 16 passed. `GoodsNotReadyIT` waits for CI |
| EP-005-T07 | New `RearrangedPickupPolicy`, event `RearrangedPickupStranded`, `RearrangedPickupListener`; `StopTaskChangedListener`, `OrderStatusCalculator`, `OrderStore.cancelPoint`; tabs 2, 4, Đ-63 | 142 run, 0 failures. `GoodsNotReadyIT` waits for CI |

Deviations from the plan:

- T07: a pickup that still reads `PLANNED` on the trip of the last delivery is not cancelled. That trip is running, so the copy in `order` is late, and the truck may be loaded. It gets the work item.
- T07: `dispatch` looks at its own tasks before it writes the text of the work item. A task that was finished in the meantime stays and counts as loaded. No item is opened if the loaded goods travelled with a delivery, also after a transfer.
- T07: `OrderStatusCalculator` counts a failed pickup as an issue when its second attempt was cancelled. Without this the order would read `DONE`. The listener has its own test class instead of `TripOrderListenersTest`, and the IT is in `GoodsNotReadyIT` instead of `OrderApiIT`.
- T07: TC-203-I2 checks for one statement line. It does not count `OrderCompleted` events directly.
- T04: `OrderStatusCalculatorPropertyTest` follows the status that the project owner decided (EP-005-V05).

Next task: EP-005-T05

## Batch 3 · 2026-12-23 · T05, T06 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T05 | `ReturnCargo`, tab 2, tab 4, Đ-63 | `ReturnCargoTest` and related: 94 run, 0 failures. `LateCancelIT` waits for CI |
| EP-005-T06 | `ReturnCargo`, `OrderCancelledListener`, tabs 2, 4, Đ-63 | Same run. `LateCancelIT` waits for CI |

Full suites for batches 2 and 3 together: `./mvnw -o verify -DskipITs`: 1061 run, 0 failures, BUILD SUCCESS. `pnpm verify`: exit 0 (admin 111, driver 242).

Deviations from the plan:

- The full suites ran once for batches 2 and 3, not after each.
- T05: quantities are also unknown when the only current delivery is a second attempt and the first one was partly accepted.
- T06: the listener locks every trip of the order in ID order before it cancels tasks, because attaching a return order may write to two trips.
- T06: the ITs are in the new `LateCancelIT`, not in `TripTransferIT`. It shares its driver steps with `GoodsNotReadyIT` through `DriverTripScenario`.
- T06: TC-205-I2 checks where the tasks are stored. The loaded km follow from that: `TripCompletionTest` covers a trip that has only the delivery and counts as loaded from its start.

Open issues:

- No integration test and no Playwright flow of this plan has run yet. The new ITs only compile here.
- EP-005-V14: DEC-07 (dispatcher) and DEC-08 (client) are provisional. They must be confirmed before T03 and T04 are accepted.
- TC-202-E1 and TC-203-E1 are manual checks on staging.
- T04: the phone knows only its own trip. If another pickup of the order succeeded on an earlier trip, the phone can hide the delivery until the next sync; the server decides.
- The change is far above 400 changed lines.

Next task: none, `/review-plan EP-005`

## Batch 4 · 2026-12-23 · T03, T05, T07 (corrections of review round 1) · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T03 (R01, R02) | `StrandedOrders`, `CargoOnBoard.remaining` (now names the open deliveries), `WorkItemStore.returnCoverage`, Đ-63 | `StrandedOrdersTest`, `CargoOnBoardTest` and related: 187 run, 0 failures |
| EP-005-T05 (R02, V22) | `ReturnCargo`, `WorkItemStore` (`hasReturnOrder` removed, no caller left), Đ-63 | Same run |
| EP-005-T07 (R03, R04) | `RearrangedPickupStranded` (new field `deliveryFailed`), `StopTaskChangedListener`, `RearrangedPickupListener`, `StrandedOrders.openForPickup`, `WorkItemStore`, `GoodsNotReadyIT`; tabs 2, 4, Đ-63 | Same run. `GoodsNotReadyIT` waits for CI |

Full suite: `./mvnw -o verify -DskipITs`: 1072 run, 0 failures, BUILD SUCCESS. `pnpm verify` was not run again, because no frontend file and no API contract changed in this batch.

Deviations from the plan:

- T03: for the warning of a trip, only the deliveries on that trip are compared with the return orders, not all deliveries of the order. A delivery on another trip says nothing about the goods on this truck.
- T05: a return order of an earlier delivery attempt also makes the quantities unknown.
- T07: the item is searched by order and point, so the search stays inside the items of one order.

Open issues:

- As in batch 3: no integration test has run; EP-005-V14 is open; TC-202-E1 and TC-203-E1 are manual.
- A return order that the office cancels by hand still counts as covering its goods, as before this plan. Not changed.

Next task: none, `/review-plan EP-005`

## Batch 5 · 2026-12-23 · T03, T05, T07 (corrections of review round 2) · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T03 (R07) | `StrandedOrders` (`loadedElsewhere`), `StrandedOrdersTest`, Đ-63 | 105 run, 0 failures |
| EP-005-T05 (R09) | `ReturnCargo`, `ReturnCargoTest`, Đ-63 | Same run |
| EP-005-T07 (R08) | `RearrangedPickupListener`, `RearrangedPickupListenerTest` | Same run |

Full suite: `./mvnw -o verify -DskipITs`: 1074 run, 0 failures, BUILD SUCCESS. `pnpm verify` was not run again: no frontend file and no API contract changed.

Deviations from the plan: none. The two tests of EP-005-T03 for "earlier" and "later" trips were rewritten for the new rule, as round 5 of the verification says. While doing this, `DEC07_opensAnItemOnlyForOrdersThatCanBePlannedAgain` was deleted by mistake; the test count showed it, and it was put back unchanged before the final run.

Open issues: as in batch 4. EP-005-V26 (transfer at the same moment) is not reproduced.

Next task: none, `/review-plan EP-005`

## Batch 6 · 2026-12-24 · T05, T07, T06 (corrections of review round 3) · commit "ENG-204 mỗi xe còn hàng có một việc cần xử lý"

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T05 (R10) | `GoodsPlaces` (new), `ReturnCargo`, `OrderCancelledListener`, `TripStore` (`OrderTask.changedAt`), `ReturnCargoTest`, `TripOrderListenersTest`, `LateCancelIT`, `DriverTripScenario`, Đ-63, tab 2 (BR-06), tab 4 | 107 run, 0 failures; `LateCancelIT` CI_PENDING |
| EP-005-T07 (R11) | `ReturnCargo`, `RearrangedPickupListener`, `WorkItemStore` (`ORDER_POINT` is public), `ReturnCargoTest`, `RearrangedPickupListenerTest`, `GoodsNotReadyIT` (steps moved to `DriverTripScenario`) | Same run; `GoodsNotReadyIT` CI_PENDING |
| EP-005-T06 (R12) | `LateCancelIT` | CI_PENDING |

Full suite: `./mvnw -o verify -DskipITs`: 1085 run, 0 failures, BUILD SUCCESS. `pnpm verify` was not run: no frontend file and no API contract changed.

Deviations from the plan:

- T05: the plan compares the time of the cancellation only with the time of the loading. The first is server time, the second is phone time. With a phone that runs a little ahead, a skipped delivery that is planned again would look as if it had been taken off before the loading, and the work item would go to the old trip. So a delivery counts as taken off before the loading only if the server time at which the pickup was recorded says so too. `OrderTask` therefore carries the last change of every task, not only of cancelled ones.

Open issues:

- The new query in `TripStore.findOrderTasks` and the new integration tests have not run yet; they need CI.
- EP-005-V14 is open; TC-202-E1 and TC-203-E1 are manual.

Next task: none, `/review-plan EP-005`

## Batch 7 · 2026-12-24 · T05 (EP-005-V31) · commit "ENG-204 đơn một điểm lấy vẫn gắn được đơn trả"

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T05 | `ReturnCargo`, `ReturnCargoTest`, Đ-63 item 8, tab 2 (BR-06), tab 4 (`resolve-return`) | `ReturnCargoTest`: 25 run, 0 failures; the new case fails without the change. `StopIssuesIT` CI_PENDING |

Cause: CI of 66db30d failed in `StopIssuesIT.BR06_attachReturnCreatesDonePickupAtSameStop`. Batch 6 treated the goods as unknown whenever a pickup was not recorded as done, also for orders with a single pickup. The condition now applies only to orders with several pickups. The integration test did not change.

Full suite: `./mvnw -o verify -DskipITs`: 1086 run, 0 failures, BUILD SUCCESS. After that only the line break of a comment in `ReturnCargo` changed. `pnpm verify` was not run: no frontend file and no API contract changed.

Deviations from the plan: none.

Open issues: `StopIssuesIT` needs CI. EP-005-V14 is open; TC-202-E1 and TC-203-E1 are manual.

Next task: none, `/review-plan EP-005`

## Batch 8 · 2026-12-24 · T05 (EP-005-R13, V34) · commit "ENG-204 đơn trả tạo tay để trống tổng"

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T05 | `OrderReturnService`, `OrderRulesGapTest`, `LateCancelIT`, Đ-63 item 8, tab 4 (`POST /orders/{id}/return`) | `OrderRulesGapTest`, `OrderUseCasesTest`: 34 run, 0 failures; the new case fails without the change. `LateCancelIT` CI_PENDING |

`OrderReturnService.create` copies the totals of an order with several pickups only if all of them are done on one trip and every delivery is a first attempt. An order with a single pickup behaves as before.

Full suite: `./mvnw -o verify -DskipITs`: 1088 run, 0 failures, BUILD SUCCESS. `pnpm verify` was not run: no frontend file and no API contract changed.

Deviations from the plan: none.

Open issues: `LateCancelIT` needs CI. EP-005-V14 is open; TC-202-E1 and TC-203-E1 are manual. EP-005-V35, V36 and R14 are INFO and were not changed.

Next task: none, `/review-plan EP-005`

## Batch 9 · 2026-12-24 · T05 (EP-005-R15, R16, V37, V38, V39) · commit "ENG-204 đơn trả sau không chép tổng"

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T05 | `OrderReturnService`, `ReturnCargo`, `OrderRulesGapTest`, `OrderUseCasesTest`, `ReturnCargoTest`, `LateCancelIT` (comment only), Đ-63 item 8, tab 4 (two rows), tab 2 (BR-06) | `OrderRulesGapTest`, `OrderUseCasesTest`, `ReturnCargoTest` and neighbours: 145 run, 0 failures. Integration tests CI_PENDING |

- `OrderReturnService.create` locks the original order. It copies the totals only if no attempt of a delivery was done and the order has no other return order that is not cancelled.
- `ReturnCargo.cargoOf` treats the quantities as unknown after a partial delivery or an earlier return order also for a failed delivery, not only for a late cancellation.
- In existing tests only the stub of the read changed (`findById` to `findByIdForUpdate`); no assertion was changed.

Full suite: `./mvnw -o verify -DskipITs`: 1091 run, 0 failures, BUILD SUCCESS. `pnpm verify` was not run: no frontend file and no API contract changed.

Deviations from the plan: the sentence of BR-06 in tab 2 names the partial delivery too, so that it agrees with Đ-63 item 8.

Open issues: the integration tests need CI. No test runs two requests at the same moment. EP-005-V14 is open; TC-202-E1 and TC-203-E1 are manual. EP-005-V35, V36 and R14 are INFO and were not changed.

Next task: none, `/review-plan EP-005`

## Batch 10 · 2026-12-24 · T05 (EP-005-R17, V40, V41) · commit "ENG-204 không gắn thêm đơn trả"

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-005-T05 | `ReturnCargo`, `WorkItemStore`, `OrderApi`, `OrderFacade`, `OrderStore`, `ReturnCargoTest`, `LateCancelIT`, Đ-63 items 7 and 8, tab 4 (`resolve-return`), tab 2 (BR-06) | `ReturnCargoTest` and neighbours: 202 run, 0 failures; the 3 new tests fail without the change. `LateCancelIT` CI_PENDING |

- `ReturnCargo.cargoOf` treats the quantities as unknown while the original order has a return order made by hand that is not cancelled, also for a recorded shortfall. It reads the return orders before the work items.
- `attach` asks again after `createOnBoardReturnOrder`, which holds the lock on the original order.
- No existing test was changed.

Full suite: `./mvnw -o verify -DskipITs -DforkCount=3`: 1094 run, 0 failures, BUILD SUCCESS. `pnpm verify` was not run: no frontend file and no API contract changed.

Deviations from the plan: none.

Open issues: TC-204-I4 needs CI. The second check in `attach` is tested with mocks only; no test runs two real requests at the same moment. EP-005-V14 is open; TC-202-E1 and TC-203-E1 are manual.

Next task: none, `/review-plan EP-005`
