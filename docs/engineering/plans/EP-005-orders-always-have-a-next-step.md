# EP-005 - Orders always have a next step after exceptions

## Metadata

- ID: EP-005
- Status: REVIEWED
- Created: 2026-12-22
- Updated: 2026-12-24
- Source: import of docs/improvement-plan (ENG-011, ENG-012, ENG-202, ENG-203, ENG-204, ENG-205)
- Base commit: bacc96c
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: d23835294a85
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

## 1. Objective

After a skipped stop, a failed pickup, a cancelled trip or a late cancellation, every unfinished order is planned again or has an open work item.

Out of scope: locks against parallel planning, and the charge for vain journeys (DEC-13).

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Return skipped stops to planning when a trip completes | [ENG-011](../../improvement-plan/03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes): DR-01 |
| BRQ2 | Warn the driver before completing with skipped stops | [ENG-012](../../improvement-plan/03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops): DR-01 |
| BRQ3 | Follow-up when a trip with goods on board is cancelled | [ENG-202](../../improvement-plan/03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled): IMP-025, AUD-15, DR-04, GAP-11 |
| BRQ4 | Goods not ready counts as a failed pickup | [ENG-203](../../improvement-plan/03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup): DR-05 |
| BRQ5 | Late cancellation of a partly delivered order | [ENG-204](../../improvement-plan/03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order): DR-06 |
| BRQ6 | Late cancellation after a trip transfer | [ENG-205](../../improvement-plan/03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer): DR-07 |

## 3. Existing Implementation

Checked against commit b43f1f3 on 2026-12-23. Java paths are below `backend/src/main/java/vn/anlogistics/tms/`.

| Fact | Evidence | Label |
| --- | --- | --- |
| Completion accepts `SKIPPED` and does not touch the pending tasks; the unique index then refuses a new task for the same order point. | `dispatch/domain/StopMilestonePolicy.java:132`, `dispatch/application/TripCompletion.java:62-118`, `V202612070910__dispatch_create_trips.sql:110` | VERIFIED |
| `activeStop` returns to skipped stops last. `CompleteTripSheet` gets no stops at all; `StopExecution` offers it when no stop or only a skipped stop is active. | `frontend/apps/driver/src/trips/stopActions.ts:307`, `frontend/apps/driver/src/screens/StopExecution.tsx:131,192` | VERIFIED |
| Cancelling a trip keeps done tasks, cancels pending ones, opens no work item. | `dispatch/application/CancelTripUseCase.java:80-101` | VERIFIED |
| The waiting list shows only `UNASSIGNED` and `RESCHEDULED`. An order with a finished pickup and an `UNPLANNED` delivery is `IN_TRANSIT`, so it is not listed, although it can be planned by its ID. | `order/infrastructure/OrderStore.java:361`, `order/domain/OrderStatusCalculator.java:57-75`, `dispatch/application/TripPlanning.java:75` | VERIFIED |
| `NOT_READY` closes the pickup as `DONE_WITH_ISSUES` and needs the full pickup proof. | `execution/domain/StopIssuePolicy.java:15`, `execution/application/StopIssueEventHandler.java:146,169` | VERIFIED |
| Only deliveries can be rescheduled, on the server and in the admin dialog. | `order/application/RescheduleOrderUseCase.java:100`, `frontend/apps/admin/src/features/orders/OrderDialogs.tsx` (`reschedulableDeliveries`) | VERIFIED |
| A pickup with status `FAILED` counts as finished, so the order becomes `IN_TRANSIT`. | `order/domain/OrderStatusCalculator.java:57-75` | VERIFIED |
| `ReturnCargo.cargoOf` returns empty as soon as one delivery is done, and reads the tasks of one trip only. | `dispatch/application/ReturnCargo.java:104-142` | VERIFIED |
| A return can be attached only to a running trip and only with known quantities (Đ-41 items 11, 13, 16). Without a delivery point `REDELIVER` is refused as well. | `dispatch/application/ReturnCargo.java:179-187`, `dispatch/application/ResolveReturnUseCase.java:93` | VERIFIED |
| A transfer moves only pending tasks. A late cancellation searches only trips that are neither `COMPLETED` nor `CANCELLED`; a `TRANSFERRED` trip with a done pickup is found. | `dispatch/application/TransferTripUseCase.java:105-181`, `dispatch/infrastructure/TripStore.java:781-790` | VERIFIED |
| `attempt_no` has no CHECK; it is unique with `(order_id, seq)`, for pickups too. | `V202612061200__ordering_create_tables.sql:64,79` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | A trip can be completed with skipped stops. The tasks stay `PENDING` on a finished trip, so the order can never be planned again. The deep review reproduced this in SQL. |
| BRQ2 | The driver does not notice that work remains when a skipped stop is left behind. |
| BRQ3 | After cancelling a running trip, orders that are already loaded stay `IN_TRANSIT` and appear on no list. |
| BRQ4 | "Goods not ready" marks the pickup as done with an issue, so the system believes the goods are on the truck. |
| BRQ5 | If one of several deliveries is done, a late cancellation offers no return for the goods still on board. |
| BRQ6 | After a transfer the pickup is recorded on the first trip, so the system does not find the goods on the second one. |

## 5. Proposed Solution

Use the existing release of stop tasks, `ReturnCargo` and work items for each exception. Start with skipped stops, because the later cases use the same mechanism.

- **Needs these plans first:** none
- **Why these tasks belong together:** One business rule for all cases, and the same central classes for trips, returned goods and work items.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-02 | Back to planning, with a work item. Not counted as a failed attempt | Final |
| DEC-07 | Allowed after a warning that recommends a transfer. One work item per loaded order | Dispatcher still to confirm |
| DEC-08 | Failed pickup, caused by the customer; a new pickup can be planned. The vain journey is recorded; its charge stays open (DEC-13) | Client still to confirm |
| EP-005-V19 | A return order removes only the goods of the delivery that it belongs to. Every other unfinished delivery still gives a work item. This replaces the failure scenario "Return order already exists: still nothing is offered" of ENG-204 | Final, project owner 2026-12-23 |

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-005-T04 | ENG-011 | EP-005-T01, now a declared dependency (corrected: EP-005-V13) |

**The next step of an order** (corrected: EP-005-V04). "Back to planning" means that the order is on the waiting list of the dispatch board. An order whose goods are already loaded reads `IN_TRANSIT` or `PARTIALLY_DONE`, and these are not listed today. EP-005-T01 extends the waiting query; the order status table of tab 2 does not change for it.

## 6. Technical Design

### Architecture

- **EP-005-T01:** dispatch; order through the existing listener, and its waiting query (corrected: EP-005-V04)
- **EP-005-T02:** driver app
- **EP-005-T03:** dispatch, admin
- **EP-005-T04:** execution, dispatch, order, settlement, driver app, admin (corrected: EP-005-V03, EP-005-V07)
- **EP-005-T05:** dispatch; order for the totals of a manual return order (corrected: EP-005-V34)
- **EP-005-T06:** dispatch
- **EP-005-T07:** order decides under its own lock, dispatch acts on a new event in `shared.events.order`; no call back from `order` to `dispatch` (added: EP-005-V18)

### Database changes

- **EP-005-T01:** No schema change. If production already holds trips when this ships, add a one-off repair migration for stranded tasks; before the pilot it is not needed.
- **EP-005-T04:** None. Confirmed: no CHECK limits `attempt_no` to deliveries.
- **EP-005-T07:** None. `CANCELLED` exists for order points, and `STOP_ISSUE` with an order exists for work items.

### API changes

- **EP-005-T01:** No new field. `waitingOrders` of the dispatch board also holds orders with status `PICKING_UP`, `IN_TRANSIT` and `PARTIALLY_DONE` (corrected: EP-005-V04).
- **EP-005-T03:** Optional request field `acknowledgedWarnings` on `POST /api/v1/trips/{id}/cancel`; new warning code `CARGO_ON_BOARD`, one entry per loaded order. `api/openapi.yaml`, the generated client types and tab 4 change with it (corrected: EP-005-V12).
- **EP-005-T04:** Reschedule accepts a failed pickup point. Additive.

### Compatibility

- **EP-005-T01:** `StopTaskChanged` is unchanged. Check that every listener accepts `CANCELLED` together with trip status `COMPLETED`.
- **EP-005-T02:** Interface only.
- **EP-005-T03:** Additive. A client without the field gets 409 only when goods are on board.
- **EP-005-T04:** Old apps show the stop as done until the next pull; the server result wins. The server refuses no `NOT_READY` event that it accepts today.
- **EP-005-T05:** More work items appear, none disappear.
- **EP-005-T07:** One new internal event; no API change.

### Transactions, concurrency and failure

- **EP-005-T01:** Duplicate completion event; completion while the order is being cancelled; a stop with one done and one pending task.
  - Order of steps (corrected: EP-005-V01): build `TripCompleted` first, from the tasks as they were on the road, and only then cancel the tasks. `loadedAtStart` and `visited` ignore cancelled tasks, so the opposite order records loaded km as empty km.
  - The stop keeps the status `SKIPPED`. Do not call `recomputeStops`: it would turn the stop into `CANCELLED`, and the skip and its waiting time would disappear.
  - An order that is already cancelled gets its task cancelled, but no "plan again" item.
- **EP-005-T02:** Stop cancelled by the office while the sheet is open: refresh from the local database.
- **EP-005-T03:** Goods delivered while the dialog is open: recalculate on the second call. `ReturnCargo.attach` needs a running trip, so for a cancelled trip the work item must lead to a new trip. `touchProgress` raises the trip version, so a delivery in between gives `VERSION_CONFLICT`; the dialog loads the trip again. Goods can come from another trip although this trip has a pickup of the same order (corrected: EP-005-V20). Orders can be added to an existing trip, so the order in which trips were created says nothing about where the goods are; only the states of tasks and trips count, here and in EP-005-T07 (corrected: EP-005-V23, V24).
- **EP-005-T04:** Several orders at one stop, only one not ready. The order of events: delivery tasks already started offline. A later `TASK_COMPLETED` for a released task is a conflict and opens a `SYNC_CONFLICT` item, as after any cancellation (BR-16).
- **EP-005-T03, EP-005-T05, return orders** (corrected: EP-005-V19): one rule for both tasks.
  - A delivery point is covered when it is done, or when a work item of its own stop task has a return order.
  - Goods are left while some latest delivery is not covered. A return order without a stop task comes from a late cancellation and covers the whole order.
  - The return order of the work item that is being resolved does not count against that item (corrected: EP-005-V22).
  - If another work item has a return order for the whole order, the item of a delivery offers nothing either. The dispatcher closes it with a note (`CloseWorkItemUseCase`). A return order of the same delivery does not block it, because one delivery can have several issues with one return order each (Đ-41) (corrected: EP-005-V25).
- **EP-005-T05, EP-005-T07, goods on several trucks** (corrected: EP-005-V27, V28, V29; project owner 2026-12-24): one rule, in one package-private helper of `dispatch/application`, used by `ReturnCargo` and `RearrangedPickupListener`.
  - The goods of a finished pickup went with the delivery if the trip of the pickup has a delivery task of the order that was still there after the loading. Otherwise they stay on the trip that loaded them. A delivery task that was `CANCELLED` before the pickup ended does not count; `TripStore.OrderTask` gets the time of the last change for this (`updated_at` of the task). The time of the cancellation is server time and the end of the pickup is phone time, so the cancellation counts as earlier only if it is also before the server time at which the pickup was recorded (corrected: EP-005-V32).
  - All goods that went with the delivery are one place: the open trip with the active delivery task, or without one the trip of the first such pickup, as before. Every other trip that loaded goods is a place of its own, also when it is finished or cancelled.
  - The states are kept simple on purpose: if the office carried goods from one truck to another by hand, the system may name one place too many, never one too few.
  - Quantities are known only if there is one place and, for an order with several pickups, the latest attempt of every pickup is done. Items have no link to a pickup point, so everything else would be a guess (Đ-41 items 6 and 13). This holds for a late cancellation and for a failed delivery. They are also unknown as soon as any attempt of a delivery, also an earlier one, is `DONE` or `DONE_WITH_ISSUES`, or another delivery point than the one of the item, also an earlier attempt, has a return order (corrected: EP-005-V38). The shortfall that a driver recorded for an issue stays known, except when the order has a return order made by hand (corrected: EP-005-V41). For an order with a single pickup the whole quantity stays known after a failed delivery, even if the pickup was never recorded as done: the truck reached the delivery, so most likely the driver forgot to record it (corrected: EP-005-V31; project owner 2026-12-24).
  - A return order made by hand counts in `dispatch` too (corrected: EP-005-R17). It is a return order of the original order that is not cancelled and that no work item of the order names in `return_order_id`.
    - If there is one, the quantities are unknown for every work item of the order, also for an issue with a recorded shortfall: a return order by hand has no link to the delivery that it covers. So nothing can be attached, and `dispatch.return_auto_attach` skips the item.
    - `cargoOf` does not return empty for it. With goods on two trucks the return order of the first truck must not stop `MANUAL` for the second one (TC-204-I2). `REDELIVER` stays possible as today.
    - Without a lock the order of the two reads matters: first the return orders of the order, then the work items. The other way round, an attachment that commits in between looks like a return order by hand (corrected: EP-005-V40).
    - The price: after one return order by hand, a later shortfall of the same order is returned by hand as well.
    - `cargoOf` reads before the original order is locked. So `attach` asks again after `createOnBoardReturnOrder`, which holds that lock, and leaves out the return order that it has just made. If another one was made by hand in between, it answers `INVALID_STATE_TRANSITION` and everything rolls back. An automatic attachment fails the same way; `EventRepublisher` sends the event again, and then the item opens without a return order.
    - The warning before a trip is cancelled (`StrandedOrders`) does not change: a warning too many is accepted there.
  - A return order created by hand (`POST /orders/{id}/return`) follows the same idea: it copies the totals of the original order only if they are known, otherwise all four totals stay empty and the dispatcher enters them. `order` decides this alone, without a call to `dispatch` (corrected: EP-005-V34):
    - As today, every latest delivery must be returned.
    - No attempt of a delivery, also not an earlier one, is `DONE` or `DONE_WITH_ISSUES`: a part was delivered (corrected: EP-005-V38).
    - The original order has no other return order that is not cancelled (`OrderStore.hasReturnOrder`), however that one was created (corrected: EP-005-V37).
    - These three conditions hold for every order, also with a single pickup.
    - The original order is read with a lock (`findByIdForUpdate`), as `createOnBoard` does. Otherwise two dispatchers who create a return order at the same moment both see "no other return order". The use case locks nothing else (corrected: EP-005-V39).
    - A second return order may repeat the pickup point of a delivery that was already returned; the dispatcher removes it while the order is `UNASSIGNED`. No code for it (project owner 2026-12-24).
    - New, only for orders with several pickups: the latest attempt of every pickup is `DONE` or `DONE_WITH_ISSUES`, all with the same `order_points.trip_id`, and every latest delivery is a first attempt. The last condition is needed because a redelivery on another trip counts as a second place in `dispatch`.
    - The rule may say "unknown" although `dispatch` knows the quantities, for example after a transfer between two pickups. In one case it says "known" although `dispatch` does not: several deliveries, none of them done or returned. This is right, because `dispatch` asks for the goods of one delivery, and the manual return order covers all of them (corrected: EP-005-V37).
    - An order with a single pickup needs no further condition.
- **EP-005-T06:** Two transfers in a row; transfer before the pickup. `attach` writes to two trips: lock both in ID order (corrected: EP-005-V02).
- **EP-005-T07:** The office action and the driver can cross: if the pickup is done before dispatch cancels it, the task stays `DONE`, `order` ignores the late event for a `CANCELLED` point, and the work item says that the goods are loaded. A repeated event has no effect (`ProcessedEventRegistry`). The point is cancelled before the status is calculated, so `OrderCompleted` is sent once, with the right points. A redelivery ends the order a second time and publishes a new event with a new ID, so the registry alone does not prevent a second work item (corrected: EP-005-V21).

### Security

- **EP-005-T01:** None; the driver may still complete the trip.
- **EP-005-T03:** Permission unchanged. The acknowledgement goes to the audit log.

## 7. Implementation Tasks

### EP-005-T01 · Return skipped stops to planning when a trip completes

- Status: ACCEPTED
- Source: [ENG-011](../../improvement-plan/03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) · Dispatch, order · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripCompletion.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/TripCompletionPolicyTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/StopMilestonesIT.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`, `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/TripBillableTest.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/DispatchBoardIT.java`, `frontend/e2e/shortfall-failed-reschedule.spec.ts`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `docs/05-ung-dung-tai-xe.md`
- Description: A trip can be completed with skipped stops. The tasks stay `PENDING` on a finished trip, so the order can never be planned again. The deep review reproduced this in SQL.
- Implementation: Inside `TripCompletion.complete`, cancel the `PENDING` tasks of skipped stops with the existing `TripStore.cancelTask`, publish `StopTaskChanged` with `CANCELLED` and trip status `COMPLETED` for each (as `CancelTripUseCase` does), so that `order` recalculates the status, and open one `STOP_ISSUE` work item per order. If goods of that order are on board, the work item must be recognised by `ReturnCargo`. Apply the same to completion through later entry and of transferred trips.
  - Corrected: EP-005-V01. Cancel after `TripCompleted` is built, and leave the stop `SKIPPED` (section 6).
  - Corrected: EP-005-V04. `OrderStore.findWaiting` also returns orders in `PICKING_UP`, `IN_TRANSIT` or `PARTIALLY_DONE` whose latest attempt of some point is `UNPLANNED`, and shows the address of that point. Not listed: orders where the latest pickup is `FAILED` and no other pickup succeeded (EP-005-T04).
  - Corrected: EP-005-V10. The work item names the skip reason and says whether goods are on board. The trip is finished, so nothing can be attached to it: the way forward is a new trip, and then the item is closed with a note. `ReturnCargo` must recognise the item, but `ATTACH_TO_TRIP` and `REDELIVER` keep answering `INVALID_STATE_TRANSITION` (tab 4). To send the goods back, the order is cancelled first; EP-005-T06 covers that case.
- Tests: TC-011-U1, TC-011-U2, TC-011-I1, TC-011-I2, TC-011-I3, TC-011-E1 (section 8)
- Acceptance criteria:
  - [x] EP-005-T01-AC1: The query "PENDING tasks on COMPLETED trips" returns 0 after every completion test
  - [x] EP-005-T01-AC2: The order can be put on a new trip without any manual repair
  - [x] EP-005-T01-AC3: The order is on the waiting list of the dispatch board, also when its goods are already loaded (added: EP-005-V04)
  - [x] EP-005-T01-AC4: Loaded and empty km of the finished trip are the same as before this change (added: EP-005-V01)

### EP-005-T02 · Warn the driver before completing with skipped stops

- Status: ACCEPTED
- Source: [ENG-012](../../improvement-plan/03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops) · Driver · size S · gate G1
- Priority: P2
- Depends on: -
- Files: `frontend/apps/driver/src/screens/CompleteTripSheet.tsx`, `frontend/apps/driver/src/screens/StopExecution.tsx`, `frontend/apps/driver/src/screens/StopExecution.test.tsx`, `frontend/apps/driver/src/vi.ts`
- Description: The driver does not notice that work remains when a skipped stop is left behind.
- Implementation: In `CompleteTripSheet` list skipped stops by address, with "go to this stop" as the main action and "complete anyway" as the second one. No new event type.
  - Corrected: EP-005-V11. `StopExecution` passes its live `stops` to the sheet. "Go to this stop" closes the sheet, because the first skipped stop is then the active one. A `TRANSFERRED` trip shows no list: its open work has moved.
- Tests: TC-012-U1, TC-012-U2 (section 8)
- Acceptance criteria:
  - [x] EP-005-T02-AC1: A driver cannot complete a trip with skipped stops without seeing their names

### EP-005-T03 · Follow-up when a trip with goods on board is cancelled

- Status: REVIEW_REQUIRED
- Source: [ENG-202](../../improvement-plan/03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) · Dispatch · size M · gate G1
- Priority: P2
- Depends on: EP-005-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/StrandedOrders.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/StrandedOrdersTest.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CargoOnBoard.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/web/TripController.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `frontend/apps/admin/src/features/dispatch/TripDrawer.tsx`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `frontend/apps/admin/src/features/dispatch/dispatch.test.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CargoOnBoardTest.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- Description: After cancelling a running trip, orders that are already loaded stay `IN_TRANSIT` and appear on no list.
- Implementation: As decided in DEC-07: if goods are on board, the first call answers 409 `WARNINGS_NOT_ACKNOWLEDGED` with the orders and the advice to use a transfer. If the user confirms, cancel and open one `STOP_ISSUE` work item per loaded order, usable by `ReturnCargo` or for a new trip. Reuse the function that decides what is on board (`CargoOnBoard`).
  - Corrected: EP-005-V12. `CargoOnBoard.after` gives only "loaded" and a weight. Extract the set of loaded orders from it, so that both callers use one rule. Check trips that are `IN_PROGRESS`, and trips with `transferred_from_trip_id` in any state, because their goods lie on the broken truck. Other drafts give no warning.
  - Corrected: EP-005-V10. The work item follows the same rule as in EP-005-T01. The order is on the waiting list through EP-005-T01.
  - Corrected: EP-005-V20, V23. In `StrandedOrders.onBoard` an order also counts as loaded from the start if this trip has a delivery of it and one of its pickups is done on another trip that is not `IN_PROGRESS`, even if this trip has a pickup of the order too. While the other trip is running, the goods are on its truck. If the goods may be somewhere else, for example after a completed trip, the dispatcher gets a warning too many rather than one too few. `TripCompletion.preloaded` and the km stay as they are (section 9). Đ-63 item 7 says the same.
  - Corrected: EP-005-V19. `loadedOrders` uses the rule for return orders in section 6. A new query in `WorkItemStore` gives the order points covered by a return order; it stays inside the schema `dispatch` (`work_items` with `stop_tasks`).
  - The acknowledgement is part of the `after` value of the `TRIP_CANCELLED` audit record, as `ReturnAudit` does it.
- Tests: TC-202-U1, TC-202-U2, TC-202-U3, TC-202-I1, TC-202-I2, TC-202-E1 (section 8)
- Acceptance criteria:
  - [x] EP-005-T03-AC1: Every loaded order of a cancelled trip has an open work item or an open trip

### EP-005-T04 · Goods not ready counts as a failed pickup

- Status: REVIEW_REQUIRED
- Source: [ENG-203](../../improvement-plan/03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) · Execution, order · size M · gate G1
- Priority: P2
- Depends on: EP-005-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/StopIssueEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/RescheduleOrderUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/order/domain`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderFacade.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `frontend/apps/driver/src/trips/localEffects.ts`, `frontend/apps/driver/src/trips/exceptionActions.ts`, `frontend/apps/driver/src/screens/ExceptionSheet.tsx`, `frontend/apps/admin/src/features/orders/OrderDialogs.tsx`, `frontend/apps/admin/src/features/orders/orderForm.ts`, `backend/src/test/java/vn/anlogistics/tms/execution/StopIssuesIT.java`, `backend/src/test/java/vn/anlogistics/tms/order/OrderApiIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `docs/05-ung-dung-tai-xe.md`, `docs/dinh-chinh-dac-ta.md`
- Description: "Goods not ready" marks the pickup as done with an issue, so the system believes the goods are on the truck.
- Implementation: Result `FAILED` for `NOT_READY` with failure party `CUSTOMER` by default. Release the later delivery tasks of that order as in ENG-011. Allow rescheduling of a failed pickup, with `attempt_no + 1`. Keep the fact of the vain journey for billing.
  - Corrected: EP-005-V03. `StatementLineAssembler` takes the end of any pickup as "first pickup done", also of a failed one. It must skip `FAILED` pickups; otherwise the rule `FIRST_PICKUP_DONE` puts the order into the wrong period.
  - Corrected: EP-005-V07.
    - The release happens in `DriverStopActions.closeTaskWithResult` for every failed pickup, so `TASK_FAILED` on a pickup behaves the same.
    - `TripPlanning.select` refuses an order whose latest pickup is `FAILED` while no other pickup succeeded: otherwise the delivery could be planned without goods.
    - `OrderFacade.billingView` counts only deliveries as redelivery (Đ-41 item 5); a second pickup is not a `REDELIVERY_COUNT`.
    - The vain journey stays visible as the `FAILED` pickup attempt with its times in the statement details. No new fact type; the charge waits for DEC-13.
    - `NOT_READY` needs a reason and the photos required today, but no signature, document photo or recipient name (DR-05, Đ-41 item 8).
    - The phone marks the pickup `FAILED` and hides the open deliveries of the same order at once.
    - The admin dialog offers failed pickups for a new appointment.
  - Decided by the project owner on 2026-12-23 (EP-005-V05): while no pickup of the order succeeded, one is `FAILED` in its latest attempt and a delivery is unfinished, the order is `PICKING_UP`. `OrderStatusCalculator` checks this before the row `RESCHEDULED`. After the new appointment the order is `UNASSIGNED` and on the waiting list.
  - Decided by the project owner on 2026-12-23 (EP-005-V06): when another pickup of the order succeeded, the deliveries stay on the trip, and only the failed pickup is arranged again. The planning guard above does not apply then.
  - Corrected: EP-005-V15. Release the deliveries only when no pickup of the order succeeded and none is still open on the trip. If a second pickup is still to come, the check runs again when that one ends. The phone uses the same rule.
  - Corrected: EP-005-V16. A failed pickup can be arranged again only while a delivery of the order is unfinished; otherwise `INVALID_STATE_TRANSITION`, and the rest of the goods needs a new order.
  - The same PR writes both decisions into tab 2 (order status table, BR-05, BR-13) and a new Đ-xx.
- Tests: TC-203-U1, TC-203-U2, TC-203-U3, TC-203-U4, TC-203-U5, TC-203-U6, TC-203-I1, TC-203-E1 (section 8)
- Acceptance criteria:
  - [x] EP-005-T04-AC1: An order whose goods were not ready is never shown as being on a truck

### EP-005-T05 · Late cancellation of a partly delivered order

- Status: ACCEPTED
- Source: [ENG-204](../../improvement-plan/03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) · Dispatch · size S · gate G3
- Priority: P2
- Depends on: EP-005-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/test/java/vn/anlogistics/tms/order/application/OrderUseCasesTest.java`, `docs/dinh-chinh-dac-ta.md`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/ReturnCargoTest.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/OrderCancelledListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/TripOrderListenersTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/LateCancelIT.java`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverTripScenario.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderReturnService.java`, `backend/src/test/java/vn/anlogistics/tms/order/application/OrderRulesGapTest.java`, `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderFacade.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`
- Description: If one of several deliveries is done, a late cancellation offers no return for the goods still on board.
- Implementation: Return empty only when all deliveries of the order are done. If some are done, open the work item with unknown quantities, so the dispatcher enters them; do not guess.
  - Corrected: EP-005-V09. Unknown quantities cannot be attached to a trip (Đ-41 items 13 and 16). The item is resolved with `MANUAL`, and the dispatcher creates the return order with `POST /orders/{id}/return`, which already accepts a late-cancelled order with unfinished deliveries.
  - "All deliveries" are the latest attempts of the order, not the tasks of this trip.
  - Corrected: EP-005-V19. `cargoOf` uses the rule for return orders in section 6 instead of "any return order of this order". As soon as one delivery is done or covered, the quantities are unknown. Đ-63 item 7 gets the same rule.
  - Corrected: EP-005-V25. For the item of a delivery, `cargoOf` returns empty if `returnCoverage` without this item says that the whole order was returned.
  - Corrected: EP-005-V22. With `dispatch.return_auto_attach` the item of a late cancellation already has its return order when the dispatcher opens it. `cargoOf` must still return the goods, so that the dispatcher can confirm it or change to `MANUAL` (Đ-17).
  - Corrected: EP-005-V27. A late cancellation opens one work item per place of section 6. `lateCancel` returns a list; `OrderCancelledListener` locks the trips of all entries in ID order before it changes anything, and opens the items in the same transaction. With one place, trip and title stay as today. With several, each title keeps its beginning and adds the trip code and the advice to create the return order by hand, because the list of work items shows no trip.
  - Corrected: EP-005-V27, V29. `cargoOf` gives unknown quantities as section 6 says, also for the item of a failed delivery. `attach` then refuses, and `dispatch.return_auto_attach` skips the item, as today.
  - Corrected: EP-005-V31. The condition "every pickup is done" applies only to orders with several pickups. Đ-63 item 8, BR-06 in tab 2 and the row `resolve-return` in tab 4 say so as well.
  - Đ-63 items 7 and 8, BR-06 in tab 2 and the row `resolve-return` in tab 4 say "one work item per truck with goods" and when quantities are unknown.
  - Corrected: EP-005-V34 (EP-005-R13). `OrderReturnService.create` copies the totals only under the conditions of section 6. Nothing else in the service changes, `createOnBoard` neither. Đ-63 item 8 and the row `POST /orders/{id}/return` in tab 4 say when the totals stay empty.
  - Corrected: EP-005-V37, V39 (EP-005-R15). `OrderReturnService.create` also asks `OrderStore.hasReturnOrder` and reads the original order with `findByIdForUpdate`. Only the stubs of the unit tests that call `create` change with the lock, no assertion.
  - Corrected: EP-005-V38. `create` looks at every attempt of the deliveries, not only at the latest. In `ReturnCargo.cargoOf` the conditions "a delivery is done" and "a delivery has a return order" apply to a failed delivery too, not only to a late cancellation; the point of the item itself does not count as returned. The branch for a recorded issue does not change here; EP-005-R17 adds the return order made by hand to it (corrected: EP-005-V41).
  - Đ-63 item 8 names all these cases and the decision about the repeated pickup point; the row `POST /orders/{id}/return` in tab 4 names an earlier return order and a partial delivery.
  - The comment in `LateCancelIT` moves back to `uploadForOrder` (EP-005-R16).
  - Corrected: EP-005-R17. `ReturnCargo.cargoOf` and `attach` follow the rule for return orders by hand in section 6.
    - New read method in `OrderApi`: the IDs of the return orders of an order that are not cancelled (`OrderStore`, index `ix_orders_return_of`). `findReturnOrderIds` stays as it is, because the statement also needs the cancelled ones.
    - New query in `WorkItemStore`: the `return_order_id` values of all work items of the order, open or closed, with the own item. It stays in the schema `dispatch`.
    - `OrderReturnService` does not change. `createOnBoard` must not refuse, because one delivery can have several issues with one return order each (Đ-41).
    - Đ-63 items 7 and 8, BR-06 in tab 2 and the row `resolve-return` in tab 4 name the return order made by hand.
- Tests: TC-204-U1, TC-204-U2, TC-204-U3, TC-204-U4, TC-204-U5, TC-204-U6, TC-204-U7, TC-204-I1, TC-204-I2, TC-204-I3, TC-204-I4 (section 8)
- Acceptance criteria:
  - [x] EP-005-T05-AC1: Goods on board after a late cancellation always have a work item
  - [x] EP-005-T05-AC2: Each truck that still has goods of the cancelled order has exactly one new work item (added: EP-005-V27)
  - [x] EP-005-T05-AC3: A return order can be attached only if the goods on that truck are known as section 6 says; a failed delivery of an order with a single pickup counts as known (added: EP-005-V27, V29; corrected: EP-005-V31)
  - [x] EP-005-T05-AC4: A return order created by hand shows no totals when the quantities on the truck are unknown, a part was delivered, or the order already has another return order (added: EP-005-V34; corrected: EP-005-V37, V38)
  - [x] EP-005-T05-AC5: While the order has a return order made by hand that is not cancelled, no work item can attach another one to a trip, and `MANUAL` still closes the item (added: EP-005-R17)

### EP-005-T06 · Late cancellation after a trip transfer

- Status: ACCEPTED
- Source: [ENG-205](../../improvement-plan/03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) · Dispatch · size S · gate G3
- Priority: P2
- Depends on: EP-005-T05
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/OrderCancelledListener.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/ReturnCargoTest.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/TripOrderListenersTest.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripTransferIT.java`, `docs/02-nghiep-vu.md`
- Description: After a transfer the pickup is recorded on the first trip, so the system does not find the goods on the second one.
- Implementation: Look for the finished pickup along `transferred_from_trip_id`, with a limit of 10 steps. Attach the return order to the trip that runs now.
  - Corrected: EP-005-V08. Look for the finished pickup among all tasks of the order, not only along the transfer chain. Since EP-005-T01 and EP-005-T03 an order can be planned again on a trip that has no link to the first one. The chain and its limit of 10 steps are then not needed.
  - Corrected: EP-005-V02. One work item per cancelled order. Since EP-005-V27 this holds for goods in one place; EP-005-T05 adds the case of several trucks. Its trip is the open trip with the active delivery task; without one, the trip of the pickup, also when that trip is `COMPLETED` or `CANCELLED`.
  - Corrected: EP-005-V02. `attach` records the done pickup of the return order at the stop and on the trip where the goods were loaded, with that trip in its events. Only the delivery goes to the running trip, which then counts as loaded from its start, as after a transfer.
  - Corrected: EP-005-V30. The code is written. Open is only the check of the loaded km in `LateCancelIT` (TC-205-I2): `TripCompleted` of the second trip says `loadedAtStart = true`.
- Tests: TC-205-U1, TC-205-U2, TC-205-I1, TC-205-I2, TC-205-I3 (section 8)
- Acceptance criteria:
  - [x] EP-005-T06-AC1: A late cancellation after a transfer gives the same work item as without one

### EP-005-T07 · A rearranged pickup ends with the last delivery

- Status: ACCEPTED
- Source: EP-005-V18, decided by the project owner on 2026-12-23; belongs to ENG-203 · Order, dispatch · size S · gate G1
- Priority: P2
- Depends on: EP-005-T04, EP-005-T05
- Files: `backend/src/main/java/vn/anlogistics/tms/order/application/StopTaskChangedListener.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/order/RearrangedPickupStranded.java` (new), `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RearrangedPickupListener.java` (new), `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/TripOrderListenersTest.java`, `backend/src/test/java/vn/anlogistics/tms/order/OrderApiIT.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/ReturnCargoTest.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/RearrangedPickupListenerTest.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `docs/dinh-chinh-dac-ta.md`
- Description: One pickup of an order succeeded, another failed and got a new appointment, then the last delivery ends. The goods of the second pickup would have no delivery point, and the order would still read as done.
- Implementation: In `StopTaskChangedListener`, when a delivery ends and no latest delivery of the order is unfinished, look at each latest pickup with `attempt_no > 1`:
  - `UNPLANNED` or `PLANNED`: cancel the point (`OrderStore.cancelPoint`, which must accept the system without a user) before the status is calculated. The failed first attempt counts again, so the order reads `DONE_WITH_ISSUES`.
  - `IN_PROGRESS`, or finished with goods on another trip than the last delivery: do not cancel, the truck may be loaded already.
  - A pickup that succeeded on the trip of the last delivery before that delivery ended needs nothing.
  - In the first two cases publish `RearrangedPickupStranded` (order, point, trip of the last delivery, cancelled or not). `dispatch` cancels the `PENDING` task of a cancelled point with `TripOrderChanges.apply`, which also tells the driver, and opens one `STOP_ISSUE` work item for the order. Its text says whether goods are loaded and advises a new order for the rest.
  - Corrected: EP-005-V21. A delivery that ends as `FAILED` still ends the order, so the pickup is cancelled as before. The event says whether a latest delivery failed, and the work item then does not say "delivered": it names the failed delivery, says whether goods are loaded, and advises a redelivery for the loaded goods and a new order for the rest.
  - Corrected: EP-005-V24. The task of the point is the one that is neither `CANCELLED` nor `TRANSFERRED`; `uq_stop_tasks_active` allows at most one. The listener finds it before it cancels anything and, after the lock, reads the same task again by its ID. The work item belongs to the trip of that task; without an active task it belongs to the trip of the last delivery.
  - Corrected: EP-005-V21. At most one work item per order point, also after a redelivery and also if the first item is closed. The item stores the point as its source (`source_ref_type = 'OrderPoint'`), and the listener looks for it before it opens one. The column has no CHECK, and no reader depends on the value `Order`.
  - Corrected: EP-005-V28. "Went with the delivery" is the rule of section 6, not any delivery task that the trip ever had. A delivery that was taken off the draft before the loading must not hide the goods.
  - Corrected: EP-005-V27. For an item with an order point, `ReturnCargo.cargoOf` takes the finished pickup of exactly that point; without one it returns empty. The quantities are always unknown, so nothing can be attached and `MANUAL` closes the item. As before it returns empty when all deliveries are done; the dispatcher then closes the item with a note.
  - The rule goes into tab 2 (BR-05), the event into tab 4, both into the Đ-xx of EP-005-T04.
- Tests: TC-203-U7, TC-203-U8, TC-203-U9, TC-203-U10, TC-203-U11, TC-203-I2 (section 8)
- Acceptance criteria:
  - [x] EP-005-T07-AC1: After the last delivery of an order ended, no pickup of that order is waiting or planned
  - [x] EP-005-T07-AC2: Goods that were not picked up, or are loaded without a delivery, have exactly one open work item

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-011-U1` Skipped stop with one pending and one done task: only the pending one is cancelled | unit | EP-005-T01 | here |
| `TC-011-I1` `DR01`: complete with a skipped delivery; the order is waiting again, can be planned on a second trip, and has one open work item | integration | EP-005-T01 | CI |
| `TC-011-I2` Sending the completion twice creates one work item | integration | EP-005-T01 | CI |
| `TC-011-U2` Trip that only redelivers, delivery skipped: `TripCompleted` still says loaded at the start; the stop stays `SKIPPED` | unit | EP-005-T01 | here |
| `TC-011-I3` Waiting list: loaded order with an `UNPLANNED` delivery is listed; one on an open trip and one that is finished are not | integration | EP-005-T01 | CI |
| `TC-011-E1` Extend `frontend/e2e/shortfall-failed-reschedule.spec.ts` with a skipped stop that is planned again | e2e or manual | EP-005-T01 | CI, staging or device |
| `TC-012-U1` The sheet lists skipped stops, and lists nothing when there are none | unit | EP-005-T02 | here |
| `TC-012-U2` "Complete anyway" records exactly one event | unit | EP-005-T02 | here |
| `TC-202-U1` On board: none, one of two orders, all, already returned | unit | EP-005-T03 | here |
| `TC-202-U3` On board, two pickups: first one done on a cancelled, transferred or completed trip and second one pending or failed on this trip with the delivery: loaded, whichever trip was created first. First one done on a trip that is still running, or this trip has no delivery: not loaded. Two deliveries, first one covered by a return order: still loaded; both covered: not loaded (EP-005-V19, V20, V23) | unit | EP-005-T03 | here |
| `TC-202-I1` Cancel before pickup (no warning) and after pickup (warning, then one work item per order) | integration | EP-005-T03 | CI |
| `TC-202-U2` The admin dialog shows the loaded orders and sends the acknowledgement | unit | EP-005-T03 | here |
| `TC-202-I2` Cancel the draft that a transfer created: warning and work item. Cancel an ordinary draft: none. Every role: only `trip.dispatch` may cancel | integration | EP-005-T03 | CI |
| `TC-202-E1` Cancel a loaded trip in the office and plan the order again | e2e or manual | EP-005-T03 | CI, staging or device |
| `TC-203-U1` `NOT_READY` gives `FAILED`, all other pickup types stay as they are | unit | EP-005-T04 | here |
| `TC-203-U2` Order status after a failed pickup and after the second attempt | unit | EP-005-T04 | here |
| `TC-203-U3` A failed pickup does not set the first pickup time of the statement; the second one does | unit | EP-005-T04 | here |
| `TC-203-U4` A second pickup gives no `REDELIVERY_COUNT`; a delivery with a failed pickup cannot be planned | unit | EP-005-T04 | here |
| `TC-203-U5` Phone: `NOT_READY` marks the pickup `FAILED`, hides the delivery of that order only, and asks for no signature | unit | EP-005-T04 | here |
| `TC-203-U6` Two pickups: first fails and second still open, second succeeds, second fails too, first succeeded before; deliveries are released only when both failed. No new pickup when all deliveries are finished | unit | EP-005-T04 | here |
| `TC-203-U7` Last delivery ends with a rearranged pickup that is unplanned, planned, in progress, done on another trip, done on the same trip; and with another delivery still open. Active task on a trip that is older than one with a cancelled task of the same point: pending gives a cancelled task and an item on that trip, done gives "loaded" (EP-005-V24) | unit | EP-005-T07 | here |
| `TC-203-U8` The dispatch listener cancels only the task of that point, opens one work item, and does nothing the second time; a task that is already done stays | unit | EP-005-T07 | here |
| `TC-203-U9` Last delivery `FAILED`, retry unplanned and retry done on another trip: the text names the failed delivery. Then a redelivery ends: no second work item | unit | EP-005-T07 | here |
| `TC-203-U10` The delivery was taken off the draft before the pickup was loaded on that trip: one item with "loaded". Taken off after the loading, or transferred: no item (EP-005-V28) | unit | EP-005-T07 | here |
| `TC-203-U11` Failed delivery on trip A, rearranged pickup loaded on trip B: the item of the pickup names trip B and has unknown quantities; the item of the delivery is not blocked by it. Pickup never loaded: nothing to return (EP-005-V27) | unit | EP-005-T07 | here |
| `TC-203-I2` Two pickups, one not ready and rearranged on a second trip, delivery ends on the first: point and task cancelled, order `DONE_WITH_ISSUES`, one work item, one `OrderCompleted` (distinct event IDs in `shared.event_publication`) | integration | EP-005-T07 | CI |
| `TC-203-I1` Not ready, reschedule, second trip, delivery; one statement line with the vain journey | integration | EP-005-T04 | CI |
| `TC-203-E1` The same flow through phone and office | e2e or manual | EP-005-T04 | CI, staging or device |
| `TC-204-U1` 0, 1 of 2 and 2 of 2 deliveries done; the same with a return order for the first delivery (the second one still gives goods) and with one for the whole order (nothing). Item of a failed delivery: nothing if another item returned the whole order, unchanged if only the same delivery has a return order (EP-005-V25) | unit | EP-005-T05 | here |
| `TC-204-U2` The return order was attached automatically to the item of the late cancellation: confirming it and changing to `MANUAL` both work | unit | EP-005-T05 | here |
| `TC-204-U3` Two pickups on two trips, delivery open on the first: two items with trip codes, unknown quantities, nothing attached automatically. The same with the second trip completed and cancelled, and with the first trip transferred. Both pickups on the way of the delivery (one trip, transfer, planned again): one item, as before (EP-005-V27) | unit | EP-005-T05 | here |
| `TC-204-U4` Second pickup `FAILED`, cancelled or still open: unknown quantities for a late cancellation and for a failed delivery. All pickups done in one place: known as before. Recorded shortfall: unchanged (EP-005-V29). Single pickup not done, delivery failed: the whole quantity is known (EP-005-V31) | unit | EP-005-T05 | here |
| `TC-204-U5` Totals of a manual return order. Empty: two pickups done on two trips; second pickup `FAILED`, `UNPLANNED` or `CANCELLED`; two pickups on one trip but the delivery is a second attempt; one of two deliveries done (as today). Copied: single pickup, late cancellation and failed delivery; two pickups done on one trip with a first delivery attempt (EP-005-V34). Single pickup, two deliveries, an earlier return order for the first one: empty after a late cancellation and after the second one failed too; copied if there is no return order or it was cancelled (EP-005-V37). First attempt `DONE_WITH_ISSUES`, redelivery failed or cancelled late: empty (EP-005-V38) | unit | EP-005-T05 | here |
| `TC-204-U6` Work item of a failed redelivery, single delivery point: unknown quantities if the earlier attempt was `DONE_WITH_ISSUES` or has a return order; whole quantity if the earlier attempt only failed (EP-005-V38) | unit | EP-005-T05 | here |
| `TC-204-U7` Return order by hand, single pickup and delivery: unknown quantities for a failed delivery, for a recorded shortfall and for a late cancellation. Known as before if there is none, if it was cancelled, or if every return order belongs to a work item, also to the own one. Made by hand between `cargoOf` and `attach`: `INVALID_STATE_TRANSITION` (EP-005-R17) | unit | EP-005-T05 | here |
| `TC-204-I1` Cancel an order with one of two deliveries done; the work item can be resolved with a return order (`MANUAL`, then `POST /orders/{id}/return`) | integration | EP-005-T05 | CI |
| `TC-204-I2` Two pickups on two running trips, then a late cancellation: one open item per trip; `ATTACH_TO_TRIP` answers 409, `MANUAL` closes each. Then one return order per truck by `POST /orders/{id}/return`: 201, no totals (EP-005-V34) | integration | EP-005-T05 | CI |
| `TC-204-I3` Existing test, stays unchanged: `StopIssuesIT.BR06_attachReturnCreatesDonePickupAtSameStop`, single pickup without a completed event, failed delivery, `ATTACH_TO_TRIP` answers 200 (EP-005-V31) | integration | EP-005-T05 | CI |
| `TC-204-I4` Late cancellation, single pickup and delivery, trip still running: `POST /orders/{id}/return` first, then `ATTACH_TO_TRIP` answers 409 and `MANUAL` 200; the order has exactly one return order (EP-005-R17) | integration | EP-005-T05 | CI |
| `TC-205-U1` Chain of length 0, 1 and 2 | unit | EP-005-T06 | here |
| `TC-205-U2` Old trip `TRANSFERRED` or `COMPLETED`: exactly one work item, on the trip with the active delivery | unit | EP-005-T06 | here |
| `TC-205-I2` The done pickup of the return order is stored on the loading trip, the delivery on the running trip; loaded km are right | integration | EP-005-T06 | CI |
| `TC-205-I3` Skipped delivery, trip completed, order cancelled before and after it was planned again: one work item each time | integration | EP-005-T06 | CI |
| `TC-205-I1` Pickup, transfer, cancel, return order on the second trip | integration | EP-005-T06 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED | – | – |
| DEC-07 and DEC-08 are provisional (EP-005-V14) | ASSUMED | EP-005-T03 or EP-005-T04 changes again | Dispatcher, client |
| ENG-204 and ENG-205 are due later (gate G3) than the rest (gate G1). Until EP-005-T06 is done, cancelling an order after its trip is finished opens no work item | ASSUMED | The review of the plan waits for two small tasks; if the pilot is urgent, move them to an own plan with the consent of the user | Project owner |
| A trip that takes over goods and also has a pickup of the same order counts its km as empty until that pickup. This is older than the plan and changes billing facts, so EP-005-T03 does not touch it (EP-005-V20) | VERIFIED | Loaded km too low for orders with several pickups after a transfer | Project owner, in a plan of its own |

## 10. Implementation Progress

- Branch: feat/ENG-011-orders-next-step
- Changed files: see `docs/engineering/reports/EP-005-implementation.md`; batches 1 to 5 are committed, pull request https://github.com/anhduc3820/an-logistics/pull/116; batches 6 to 8 are committed as well; batches 9 and 10 are committed
- Blockers: -
- Next action: Project owner: confirm DEC-07 and DEC-08 (EP-005-V14) and run TC-202-E1 and TC-203-E1 on staging. Then `/review-plan EP-005` accepts EP-005-T03 and EP-005-T04 and asks for the final acceptance. No code is open; the review does not stop the merge of pull request 116

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-23 | EP-005-T01 | `./mvnw test -o -Dtest='TripCompletionTest,TripBillableTest,CargoOnBoardTest,TripOrderListenersTest'` | PASS | Tests run: 13, Failures: 0. TC-011-U1, U2. Without `releaseUnfinished` 3 of the 4 new tests fail |
| 2026-12-23 | EP-005-T01 | `./mvnw -B verify` (`StopIssuesIT`, `DispatchBoardIT`) | CI_PENDING | TC-011-I1, I2, I3 |
| 2026-12-23 | EP-005-T01 | Playwright `shortfall-failed-reschedule.spec.ts` | CI_PENDING | TC-011-E1 |
| 2026-12-23 | EP-005-T02 | `npx vitest run src/screens/StopExecution.test.tsx` | PASS | Tests 9 passed (9). TC-012-U1, U2 |
| 2026-12-23 | EP-005-T03 | `./mvnw -o test -Dtest='StrandedOrdersTest,TripCompletionTest,TripBillableTest,CargoOnBoardTest,TripOrderListenersTest,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 64, Failures: 0. TC-202-U1 |
| 2026-12-23 | EP-005-T03 | `npx vitest run src/features/dispatch/dispatch.test.tsx` | PASS | Tests 14 passed (14). TC-202-U2 |
| 2026-12-23 | EP-005-T03 | `./mvnw -B verify` (`TripEditingIT`, `EndpointPermissionIT`) | CI_PENDING | TC-202-I1, I2 |
| 2026-12-23 | EP-005-T03 | Office flow on staging | CI_PENDING | TC-202-E1, manual |
| 2026-12-23 | EP-005-T04 | `./mvnw -o test -Dtest='Order*Test,StopIssue*Test,FailedPickup*,TripPlanningTest,DriverStopActionsPalletTest,StatementLineAssemblerTest,*Arch*,*Modul*,*UseCaseRules*,ReturnCargoTest,TripOrderListenersTest'` | PASS | Tests run: 188, Failures: 0. TC-203-U1 to U4, U6. Before the change: 11 failures, 1 error |
| 2026-12-23 | EP-005-T04 | `npx vitest run src/trips/exceptionActions.test.ts` (driver) | PASS | Tests 9 passed (9). TC-203-U5, U6 on the phone |
| 2026-12-23 | EP-005-T04 | `npx vitest run src/features/orders` (admin) | PASS | Tests 16 passed. Dialog offers failed pickups |
| 2026-12-23 | EP-005-T04 | `./mvnw -B verify` (`GoodsNotReadyIT`) | CI_PENDING | TC-203-I1 |
| 2026-12-23 | EP-005-T04 | Phone and office flow on staging | CI_PENDING | TC-203-E1, manual; no Playwright test written |
| 2026-12-23 | EP-005-T07 | `./mvnw -o test -Dtest='RearrangedPickup*,Order*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 142, Failures: 0. TC-203-U7, U8. With empty stubs 9 tests fail |
| 2026-12-23 | EP-005-T07 | `./mvnw -B verify` (`GoodsNotReadyIT`) | CI_PENDING | TC-203-I2 |
| 2026-12-23 | EP-005-T05 | `./mvnw -o test -Dtest='ReturnCargoTest,TripOrderListenersTest,ResolveReturn*Test,StopIssueListenerTest,Stranded*Test,TripCompletionTest,TripBillableTest,CargoOnBoardTest,Rearranged*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 94, Failures: 0. TC-204-U1. Before the change 5 tests of T05 and T06 fail |
| 2026-12-23 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | CI_PENDING | TC-204-I1 |
| 2026-12-23 | EP-005-T06 | Same command as EP-005-T05 | PASS | Tests run: 94, Failures: 0. TC-205-U1, U2 |
| 2026-12-23 | EP-005-T06 | `./mvnw -B verify` (`LateCancelIT`) | CI_PENDING | TC-205-I1, I2, I3 |
| 2026-12-23 | all, batch 1 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1015, Failures: 0, BUILD SUCCESS |
| 2026-12-23 | all, batch 1 | `pnpm verify` | PASS | exit 0 |
| 2026-12-23 | all, batches 2 and 3 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1061, Failures: 0, BUILD SUCCESS |
| 2026-12-23 | all, batches 2 and 3 | `pnpm verify` | PASS | exit 0; admin 111, driver 242 passed |
| 2026-12-23 | EP-005-T03 | `./mvnw -o test -Dtest='StrandedOrdersTest,ReturnCargoTest,ResolveReturn*Test,RearrangedPickup*Test,TripOrderListenersTest,CargoOnBoardTest,TripCompletionTest,TripBillableTest,Order*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 187, Failures: 0. TC-202-U3. With the old logic 3 tests fail |
| 2026-12-23 | EP-005-T05 | Same command as the row above | PASS | Tests run: 187, Failures: 0. TC-204-U1, U2. With the old logic 4 tests fail |
| 2026-12-23 | EP-005-T07 | Same command as the row above | PASS | Tests run: 187, Failures: 0. TC-203-U7, U9. With plain stubs 2 tests fail |
| 2026-12-23 | EP-005-T03, T05, T07 | Conditions of the two new queries in `psql` on a temporary `postgis/postgis:18-3.6` (WSL) | PASS | Expected rows returned; reduced tables, not the real schema |
| 2026-12-23 | all, batch 4 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1072, Failures: 0, BUILD SUCCESS |
| 2026-12-23 | EP-005-T03 | `./mvnw -o test -Dtest='StrandedOrdersTest,ReturnCargoTest,ResolveReturn*Test,StopIssueListenerTest,RearrangedPickup*Test,TripOrderListenersTest,CargoOnBoardTest,TripCompletionTest,TripBillableTest,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 105, Failures: 0. TC-202-U3. With the old rule 2 tests fail |
| 2026-12-23 | EP-005-T05 | Same command as the row above | PASS | Tests run: 105, Failures: 0. TC-204-U1. With the old rule 1 test fails |
| 2026-12-23 | EP-005-T07 | Same command as the row above | PASS | Tests run: 105, Failures: 0. TC-203-U7. With the old rule 1 test fails |
| 2026-12-23 | all, batch 5 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1074, Failures: 0, BUILD SUCCESS |
| 2026-12-24 | EP-005-T01 | `./mvnw -B verify` (`StopIssuesIT`, `DispatchBoardIT`) | PASS | TC-011-I1, I2, I3. Commit e352b01, 5 and 5 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769159 |
| 2026-12-24 | EP-005-T01 | Playwright `shortfall-failed-reschedule.spec.ts` | PASS | TC-011-E1. Commit e352b01, 21 passed. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769084 |
| 2026-12-24 | EP-005-T03 | `./mvnw -B verify` (`TripEditingIT`, `EndpointPermissionIT`) | PASS | TC-202-I1, I2. Commit e352b01, 12 and 936 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769159 and https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769070 |
| 2026-12-24 | EP-005-T04 | `./mvnw -B verify` (`GoodsNotReadyIT`) | PASS | TC-203-I1. Commit e352b01, 2 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769159 |
| 2026-12-24 | EP-005-T07 | `./mvnw -B verify` (`GoodsNotReadyIT`) | PASS | TC-203-I2. Commit e352b01, 2 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769159 |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-204-I1. Commit e352b01, 4 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769159 |
| 2026-12-24 | EP-005-T06 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-205-I1, I3; I2 without the loaded km (EP-005-R12). Commit e352b01, 4 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51392526056/job/158790769159 |
| 2026-12-24 | EP-005-T05 | `./mvnw -o test -Dtest='ReturnCargoTest,TripOrderListenersTest,ResolveReturn*Test,StopIssueListenerTest,StrandedOrdersTest,RearrangedPickup*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 107, Failures: 0. TC-204-U3, U4. Before the change 5 new tests fail; without the check of the server time 1 test fails |
| 2026-12-24 | EP-005-T07 | `./mvnw -o test -Dtest='ReturnCargoTest,TripOrderListenersTest,ResolveReturn*Test,StopIssueListenerTest,StrandedOrdersTest,RearrangedPickup*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 107, Failures: 0. TC-203-U10, U11. Before the change 2 new tests fail |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | CI_PENDING | TC-204-I2; the shared steps moved to `DriverTripScenario` |
| 2026-12-24 | EP-005-T06 | `./mvnw -B verify` (`LateCancelIT`) | CI_PENDING | TC-205-I2 with `loadedAtStart` |
| 2026-12-24 | EP-005-T07 | `./mvnw -B verify` (`GoodsNotReadyIT`) | CI_PENDING | TC-203-I2 again, because the listener changed |
| 2026-12-24 | all, batch 6 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1085, Failures: 0, BUILD SUCCESS |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`StopIssuesIT`) | FAIL | Commit 66db30d: `BR06_attachReturnCreatesDonePickupAtSameStop` expects 200, gets 409. The other 148 tests of the job pass, with TC-204-I2 and TC-205-I2. https://github.com/anhduc3820/an-logistics/pull/116 |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-204-I2, commit 66db30d; the job itself is red because of `StopIssuesIT`. https://github.com/anhduc3820/an-logistics/actions/runs/51397949957/job/158809561259 |
| 2026-12-24 | EP-005-T06 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-205-I2 with `loadedAtStart`, commit 66db30d. https://github.com/anhduc3820/an-logistics/actions/runs/51397949957/job/158809561259 |
| 2026-12-24 | EP-005-T07 | `./mvnw -B verify` (`GoodsNotReadyIT`) | PASS | TC-203-I2, commit 66db30d, 2 tests. https://github.com/anhduc3820/an-logistics/actions/runs/51397949957/job/158809561259 |
| 2026-12-24 | EP-005-T05 | `./mvnw -o test -Dtest=ReturnCargoTest` | PASS | Tests run: 25, Failures: 0 (as part of the full suite below). New case of TC-204-U4; it fails without the change |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`StopIssuesIT`) | CI_PENDING | TC-204-I3, test unchanged |
| 2026-12-24 | all, batch 7 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1086, Failures: 0, BUILD SUCCESS |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`StopIssuesIT`) | PASS | TC-204-I3. Commit 29d595e, 5 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51400456423/job/158818276319 |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-204-I1, I2. Commit 29d595e, 5 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51400456423/job/158818276319 |
| 2026-12-24 | EP-005-T06 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-205-I1, I2, I3. Commit 29d595e, 5 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51400456423/job/158818276319 |
| 2026-12-24 | EP-005-T07 | `./mvnw -B verify` (`GoodsNotReadyIT`) | PASS | TC-203-I2. Commit 29d595e, 2 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51400456423/job/158818276319 |
| 2026-12-24 | EP-005-T05 | Review round 4: the real `OrderReturnService.create` with mocked stores, outside the repository | FAIL | EP-005-R13: order of 10000 kg, pickups done on two trips, two manual returns: 10000 kg each |
| 2026-12-24 | EP-005-T05 | `./mvnw -o test -Dtest='OrderRulesGapTest,OrderUseCasesTest'` | PASS | Tests run: 34, Failures: 0. TC-204-U5. Before the change `BR06_returnOfUnknownQuantitiesHasNoTotals` fails |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | CI_PENDING | TC-204-I2 with one return order per truck |
| 2026-12-24 | all, batch 8 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1088, Failures: 0, BUILD SUCCESS |
| 2026-12-24 | EP-005-T05 | Review round 4: the real `OrderReturnService.create` with mocked stores, outside the repository | PASS | Same program after the change: no totals with goods on two trips, with a second pickup never loaded, and with one of two deliveries done |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-204-I1, I2 with one return order per truck. Commit 83ddd52, 5 tests, Failures: 0. https://github.com/anhduc3820/an-logistics/actions/runs/51403635118/job/158829420092 |
| 2026-12-24 | EP-005-T05 | Review round 5: the real `OrderReturnService.create` with mocked stores, outside the repository | FAIL | EP-005-R15: order of 10000 kg, two deliveries, delivery 1 already returned; the second return order has 10000 kg |
| 2026-12-24 | EP-005-T05 | `./mvnw -o test -Dtest='OrderRulesGapTest,OrderUseCasesTest,ReturnCargoTest,ResolveReturn*Test,StopIssueListenerTest,TripOrderListenersTest,StrandedOrdersTest,RearrangedPickup*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 145, Failures: 0. TC-204-U5, U6. Before the rules 3 new tests fail (EP-005-V37, V38); before the lock the tests of `create` fail with NOT_FOUND (V39) |
| 2026-12-24 | EP-005-T05 | Review round 5: the real `OrderReturnService.create` with mocked stores, outside the repository | PASS | Same program after the change: the second return order and the one after a partial delivery have no totals |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`, `StopIssuesIT`, `OrderApiIT`) | CI_PENDING | The locked read and `hasReturnOrder` on the real database |
| 2026-12-24 | all, batch 9 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1091, Failures: 0, BUILD SUCCESS |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`, `StopIssuesIT`, `OrderApiIT`) | PASS | Commit bacc96c, 5, 5 and 7 tests, Failures: 0; whole run 1091 unit, 149 and 1089 integration tests, 21 Playwright tests passed. https://github.com/anhduc3820/an-logistics/actions/runs/51408154904/job/158845057513 |
| 2026-12-24 | EP-005-T05 | Review round 6: the real `OrderReturnService` with mocked stores, outside the repository | PASS | EP-005-R15 and V38: no totals. Also shows EP-005-R17: manual return order first, then the one of `ATTACH_TO_TRIP`: 10000 kg each |
| 2026-12-24 | EP-005-T05 | `./mvnw -o test -Dtest='ReturnCargoTest,ResolveReturn*Test,StopIssueListenerTest,TripOrderListenersTest,StrandedOrdersTest,RearrangedPickup*Test,Order*Test,*Arch*,*Modul*,*UseCaseRules*'` | PASS | Tests run: 202, Failures: 0. TC-204-U7. Before the change the 3 new tests fail |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | CI_PENDING | TC-204-I4; both new queries on the real database |
| 2026-12-24 | all, batch 10 | `./mvnw -o verify -DskipITs` | PASS | Tests run: 1094, Failures: 0, BUILD SUCCESS (with `-DforkCount=3`) |
| 2026-12-24 | EP-005-T05 | `./mvnw -B verify` (`LateCancelIT`) | PASS | TC-204-I4 and both new queries. Commit 4569e30, 6 tests, Failures: 0; whole run 1094 unit, 150 and 1089 integration tests, 21 Playwright tests passed. https://github.com/anhduc3820/an-logistics/actions/runs/51413682717/job/158864258349 |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-005-V01 | CRITICAL | CLOSED | T01: cancelling tasks before `TripCompleted` is built records loaded km as empty; the skipped stop would become `CANCELLED` |
| EP-005-V02 | CRITICAL | CLOSED | T06: the return pickup would mix two trips, and two work items could open |
| EP-005-V03 | CRITICAL | CLOSED | T04: a failed pickup sets the first pickup time, so the order can land in the wrong period |
| EP-005-V04 | MAJOR | CLOSED | T01, T03: loaded orders are not on the waiting list |
| EP-005-V05 | MAJOR | CLOSED | T04: order status after a failed pickup was not specified; project owner 2026-12-23: `PICKING_UP` |
| EP-005-V06 | MAJOR | CLOSED | T04: one of several pickups fails while other goods are loaded; project owner 2026-12-23: deliveries stay |
| EP-005-V07 | MAJOR | CLOSED | T04: release, planning guard, redelivery count, proof, phone and admin dialog were missing |
| EP-005-V08 | MAJOR | CLOSED | T06: the transfer chain does not cover orders that were planned again or whose trip is finished |
| EP-005-V09 | MAJOR | CLOSED | T05: unknown quantities cannot be attached; the way is a manual return order |
| EP-005-V10 | MAJOR | CLOSED | T01, T03: the return actions do not work on a finished or cancelled trip |
| EP-005-V11 | MINOR | CLOSED | T02: the sheet does not know the stops; `StopExecution` was missing |
| EP-005-V12 | MAJOR | CLOSED | T03: `CargoOnBoard` does not name orders; transferred drafts and the API files were missing |
| EP-005-V13 | MINOR | CLOSED | Tasks on the same files had no dependency |
| EP-005-V14 | MINOR | OPEN | DEC-07 and DEC-08 are provisional; condition: confirm before EP-005-T03 and EP-005-T04 are accepted |
| EP-005-V15 | MAJOR | CLOSED | T04: deliveries were released although another pickup was still open; condition: shown by TC-203-U6 in EP-005-T04 |
| EP-005-V16 | MINOR | CLOSED | T04: a new pickup was possible after all deliveries were finished |
| EP-005-V17 | MINOR | CLOSED | T04: `orderForm.ts` was missing in the file list |
| EP-005-V18 | MAJOR | CLOSED | Goods of a second pickup have no delivery point when the deliveries end on the first trip; project owner 2026-12-23: cancel the pickup and open a work item; new task EP-005-T07, condition: shown by TC-203-U7 and TC-203-I2 there |
| EP-005-V19 | MAJOR | CLOSED | T05, T03: one return order hid the goods of the other deliveries; project owner 2026-12-23: decide per delivery. Condition: TC-202-U3 in EP-005-T03, TC-204-U1 in EP-005-T05 |
| EP-005-V20 | MAJOR | CLOSED | T03: goods from an earlier trip were not seen beside a pickup on this trip. Condition: TC-202-U3 in EP-005-T03 |
| EP-005-V21 | MAJOR | CLOSED | T07: a failed last delivery read as delivered, and a redelivery opened a second item. Condition: TC-203-U9 in EP-005-T07 |
| EP-005-V22 | MINOR | CLOSED | T05: an automatically attached return order blocks its own work item. Condition: TC-204-U2 in EP-005-T05 |
| EP-005-V23 | MAJOR | CLOSED | T03: the correction V20 used the order in which trips were created. Now by state. Condition: TC-202-U3 in EP-005-T03 |
| EP-005-V24 | MAJOR | CLOSED | T07: the design did not say which task of a point counts. Condition: TC-203-U7 in EP-005-T07 |
| EP-005-V25 | MINOR | CLOSED | T05: two work items could return the same goods twice. Condition: TC-204-U1 in EP-005-T05 |
| EP-005-V26 | INFO | OPEN | T07: a transfer at the same moment can leave the waiting pickup on the new trip; NEEDS_VERIFICATION |
| EP-005-V27 | MAJOR | CLOSED | T05, T07: goods of one order on two trucks had no rule (EP-005-R10, R11); project owner 2026-12-24: one item per truck, quantities unknown. Condition: TC-204-U3 and TC-204-I2 in EP-005-T05, TC-203-U11 in EP-005-T07 |
| EP-005-V28 | MAJOR | CLOSED | T07: a delivery taken off a draft before the loading counts as "went with the goods", so no item opens. Condition: TC-203-U10 in EP-005-T07 |
| EP-005-V29 | MAJOR | CLOSED | T05: the whole quantity is offered although a pickup of the order was never loaded. Condition: TC-204-U4 in EP-005-T05 |
| EP-005-V30 | MINOR | CLOSED | T06: the loaded km of TC-205-I2 were never checked (EP-005-R12). Condition: TC-205-I2 in EP-005-T06 |
| EP-005-V31 | MAJOR | CLOSED | T05: the rule of EP-005-V29 also covered orders with a single pickup, so an existing flow answers 409 (CI of 66db30d); project owner 2026-12-24: keep the old behaviour there. Condition: TC-204-U4 and TC-204-I3 in EP-005-T05 |
| EP-005-V32 | MINOR | CLOSED | T05, T07: section 6 compared server time with phone time; the code already uses the safer rule, the design now says so |
| EP-005-V33 | INFO | OPEN | T05: a single pickup that the driver reports as failed after the failed delivery still offers the whole order; older behaviour, kept by the decision of 2026-12-24 |
| EP-005-V34 | MAJOR | CLOSED | T05: section 6 sends the dispatcher to a manual return order but did not say when its totals are known (EP-005-R13). Condition: TC-204-U5 and TC-204-I2 in EP-005-T05 |
| EP-005-V35 | INFO | OPEN | T05: empty totals count as 0 kg when a trip is planned, and nothing asks the dispatcher to enter them; already so for partial returns |
| EP-005-V36 | INFO | OPEN | T05: single pickup recorded with a shortfall: the manual return order still copies the whole totals; older than the plan |
| EP-005-V37 | MAJOR | CLOSED | T05: the design let a second manual return order copy the totals of the whole order (EP-005-R15). Condition: TC-204-U5 in EP-005-T05 |
| EP-005-V38 | MAJOR | CLOSED | T05: after a partial delivery and a failed redelivery the whole order is offered and copied, although a part was delivered. Condition: TC-204-U5 and TC-204-U6 in EP-005-T05 |
| EP-005-V39 | MINOR | CLOSED | T05: two manual return orders at the same moment would both copy the totals; `create` reads without a lock. Condition: `create` uses `findByIdForUpdate` in EP-005-T05 |
| EP-005-V40 | MINOR | CLOSED | T05: the design did not fix the order of the two reads that find a return order made by hand. Condition: `cargoOf` reads the return orders first in EP-005-T05 |
| EP-005-V41 | MINOR | CLOSED | T05: section 6 said both that a recorded shortfall stays known and that it does not. Condition: TC-204-U7 and Đ-63 item 8 in EP-005-T05 |
| EP-005-R01 | MAJOR | CLOSED | T03: goods from an earlier trip are not seen when the new trip also has a pickup of the order; no warning, no item |
| EP-005-R02 | MAJOR | CLOSED | T05, T03: a return order for one delivery hides the goods of the other deliveries; caused by section 6 |
| EP-005-R03 | MAJOR | CLOSED | T07: a failed last delivery is reported as delivered, and a redelivery opens a second item |
| EP-005-R04 | MINOR | CLOSED | T07: TC-203-I2 does not check that `OrderCompleted` is sent once |
| EP-005-R05 | INFO | OPEN | T06: the item of a skipped stop stays open after the order is cancelled |
| EP-005-R06 | INFO | OPEN | The change is far above 400 lines |
| EP-005-R07 | MAJOR | CLOSED | T03: goods from another trip are missed when the present trip was created first; caused by the rule of V20 |
| EP-005-R08 | MAJOR | CLOSED | T07: an old cancelled task on a trip created later hides the active one; the pickup is not cancelled or the text is wrong |
| EP-005-R09 | MINOR | CLOSED | T05, T07: two work items can give two return orders for the same goods; older than this plan |
| EP-005-R10 | MAJOR | CLOSED | T05, T06: goods of one order on two trucks: a late cancellation opens an item for one truck only and offers the whole quantity there |
| EP-005-R11 | MAJOR | CLOSED | T07: the item of a rearranged pickup offers the goods of the other truck; attaching returns the whole order on the wrong trip |
| EP-005-R12 | MINOR | CLOSED | T06: `LateCancelIT` does not check the loaded km that TC-205-I2 asks for |
| EP-005-R13 | MAJOR | CLOSED | T05: a manual return order copies the totals of the whole order although the quantities are unknown; with goods on two trucks both returns carry the full weight |
| EP-005-R14 | INFO | OPEN | T05: the trucks are determined before the trips are locked; a pickup recorded in between gets no item; NEEDS_VERIFICATION |
| EP-005-R15 | MAJOR | CLOSED | T05: a second manual return order copies the totals of the whole order although one delivery already has a return order; caused by the rule in section 6 |
| EP-005-R16 | INFO | CLOSED | T05: a comment in `LateCancelIT` stands above the wrong method |
| EP-005-R17 | MINOR | CLOSED | T05: `dispatch` does not see a return order made by hand; if the work item stays open, `ATTACH_TO_TRIP` returns the whole order a second time; older than the plan |
| EP-005-R18 | INFO | CLOSED | Commit 4569e30 changes `frontend/e2e/driver-offline-sync.spec.ts` (TC-101-E1 of EP-004), which is not in this plan; checked, the test became stricter |
| EP-005-R19 | INFO | OPEN | T05: no test runs the condition "not cancelled" of `findActiveReturnOrderIds` with a cancelled return order; checked by reading |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [x] Every acceptance criterion is VERIFIED
- [x] CI is green: https://github.com/anhduc3820/an-logistics/actions/runs/51413682717
- [x] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: -
