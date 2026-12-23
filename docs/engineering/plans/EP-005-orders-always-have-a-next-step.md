# EP-005 - Orders always have a next step after exceptions

## Metadata

- ID: EP-005
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-011, ENG-012, ENG-202, ENG-203, ENG-204, ENG-205)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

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

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `StopMilestonePolicy.canComplete` accepts `SKIPPED`. `TripCompletion.java:63-118` does not touch the pending tasks, and the unique index `uq_stop_tasks_active` then refuses a new task for the same order point. | ENG-011 | OBSERVED |
| `activeStop` in `frontend/apps/driver/src/trips/stopActions.ts:307-314` returns to skipped stops last, and `CompleteTripSheet` does not mention them. | ENG-012 | OBSERVED |
| `CancelTripUseCase.java:80-101` keeps done tasks and cancels pending ones; no work item is opened. The waiting list shows only `UNASSIGNED` and `RESCHEDULED`. | ENG-202 | OBSERVED |
| `StopIssuePolicy.java:15` lists `NOT_READY` beside `SHORT`. `StopIssueEventHandler.java:144-149` completes the task. `RescheduleOrderUseCase.java:100-105` offers no new pickup attempt. | ENG-203 | OBSERVED |
| `ReturnCargo.java:134-142` returns empty as soon as one delivery is done. | ENG-204 | OBSERVED |
| `TransferTripUseCase.java:105-181` moves open tasks; `ReturnCargo.cargoOf` looks at tasks of one trip only. | ENG-205 | OBSERVED |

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

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-005-T04 | ENG-011 | EP-005-T01 |

## 6. Technical Design

### Architecture

- **EP-005-T01:** dispatch; order through the existing listener
- **EP-005-T02:** driver app
- **EP-005-T03:** dispatch, admin
- **EP-005-T04:** execution, dispatch, order, driver app
- **EP-005-T05:** dispatch
- **EP-005-T06:** dispatch

### Database changes

- **EP-005-T01:** No schema change. If production already holds trips when this ships, add a one-off repair migration for stranded tasks; before the pilot it is not needed.
- **EP-005-T04:** None expected; `attempt_no` exists for all points. Confirm that no CHECK limits it to deliveries.

### API changes

- **EP-005-T03:** Optional request field `acknowledgedWarnings` on `POST /api/v1/trips/{id}/cancel`; new warning code `CARGO_ON_BOARD`.
- **EP-005-T04:** Reschedule accepts a failed pickup point. Additive.

### Compatibility

- **EP-005-T01:** `StopTaskChanged` is unchanged. Check that every listener accepts `CANCELLED` together with trip status `COMPLETED`.
- **EP-005-T02:** Interface only.
- **EP-005-T03:** Additive. A client without the field gets 409 only when goods are on board.
- **EP-005-T04:** Old apps show the stop as done until the next pull; the server result wins.
- **EP-005-T05:** More work items appear, none disappear.

### Transactions, concurrency and failure

- **EP-005-T01:** Duplicate completion event; completion while the order is being cancelled; a stop with one done and one pending task.
- **EP-005-T02:** Stop cancelled by the office while the sheet is open: refresh from the local database.
- **EP-005-T03:** Goods delivered while the dialog is open: recalculate on the second call. `ReturnCargo.attach` needs a running trip, so for a cancelled trip the work item must lead to a new trip.
- **EP-005-T04:** Several orders at one stop, only one not ready. The order of events: delivery tasks already started offline.
- **EP-005-T05:** Return order already exists: still nothing is offered.
- **EP-005-T06:** Two transfers in a row; transfer before the pickup.

### Security

- **EP-005-T01:** None; the driver may still complete the trip.
- **EP-005-T03:** Permission unchanged. The acknowledgement goes to the audit log.

## 7. Implementation Tasks

### EP-005-T01 · Return skipped stops to planning when a trip completes

- Status: PENDING
- Source: [ENG-011](../../improvement-plan/03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) · Dispatch, order · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripCompletion.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/TripCompletionPolicyTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/StopMilestonesIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- Description: A trip can be completed with skipped stops. The tasks stay `PENDING` on a finished trip, so the order can never be planned again. The deep review reproduced this in SQL.
- Implementation: Inside `TripCompletion.complete`, cancel the `PENDING` tasks of skipped stops with the existing `TripStore.cancelTask`, publish `StopTaskChanged` with `CANCELLED` and trip status `COMPLETED` for each (as `CancelTripUseCase` does), so that `order` recalculates the status, and open one `STOP_ISSUE` work item per order. If goods of that order are on board, the work item must be recognised by `ReturnCargo`. Apply the same to completion through later entry and of transferred trips.
- Tests: TC-011-U1, TC-011-I1, TC-011-I2, TC-011-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-005-T01-AC1: The query "PENDING tasks on COMPLETED trips" returns 0 after every completion test
  - [ ] EP-005-T01-AC2: The order can be put on a new trip without any manual repair

### EP-005-T02 · Warn the driver before completing with skipped stops

- Status: PENDING
- Source: [ENG-012](../../improvement-plan/03-engineering-backlog.md#eng-012--warn-the-driver-before-completing-with-skipped-stops) · Driver · size S · gate G1
- Priority: P2
- Depends on: -
- Files: `frontend/apps/driver/src/screens/CompleteTripSheet.tsx`, `frontend/apps/driver/src/screens/TripActions.test.tsx`, `frontend/apps/driver/src/vi.ts`
- Description: The driver does not notice that work remains when a skipped stop is left behind.
- Implementation: In `CompleteTripSheet` list skipped stops by address, with "go to this stop" as the main action and "complete anyway" as the second one. No new event type.
- Tests: TC-012-U1, TC-012-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-005-T02-AC1: A driver cannot complete a trip with skipped stops without seeing their names

### EP-005-T03 · Follow-up when a trip with goods on board is cancelled

- Status: PENDING
- Source: [ENG-202](../../improvement-plan/03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) · Dispatch · size M · gate G1
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `frontend/apps/admin/src/features/dispatch/TripDrawer.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CargoOnBoardTest.java`, `docs/02-nghiep-vu.md`
- Description: After cancelling a running trip, orders that are already loaded stay `IN_TRANSIT` and appear on no list.
- Implementation: As decided in DEC-07: if goods are on board, the first call answers 409 `WARNINGS_NOT_ACKNOWLEDGED` with the orders and the advice to use a transfer. If the user confirms, cancel and open one `STOP_ISSUE` work item per loaded order, usable by `ReturnCargo` or for a new trip. Reuse the function that decides what is on board (`CargoOnBoard`).
- Tests: TC-202-U1, TC-202-I1, TC-202-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-005-T03-AC1: Every loaded order of a cancelled trip has an open work item or an open trip

### EP-005-T04 · Goods not ready counts as a failed pickup

- Status: PENDING
- Source: [ENG-203](../../improvement-plan/03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) · Execution, order · size M · gate G1
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/StopIssueEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/RescheduleOrderUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/order/domain`, `frontend/apps/driver/src/trips/localEffects.ts`, `backend/src/test/java/vn/anlogistics/tms/execution/StopIssuesIT.java`, `backend/src/test/java/vn/anlogistics/tms/order/OrderApiIT.java`, `docs/02-nghiep-vu.md`
- Description: "Goods not ready" marks the pickup as done with an issue, so the system believes the goods are on the truck.
- Implementation: Result `FAILED` for `NOT_READY` with failure party `CUSTOMER` by default. Release the later delivery tasks of that order as in ENG-011. Allow rescheduling of a failed pickup, with `attempt_no + 1`. Keep the fact of the vain journey for billing.
- Tests: TC-203-U1, TC-203-U2, TC-203-I1, TC-203-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-005-T04-AC1: An order whose goods were not ready is never shown as being on a truck

### EP-005-T05 · Late cancellation of a partly delivered order

- Status: PENDING
- Source: [ENG-204](../../improvement-plan/03-engineering-backlog.md#eng-204--late-cancellation-of-a-partly-delivered-order) · Dispatch · size S · gate G3
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/ReturnCargoTest.java`
- Description: If one of several deliveries is done, a late cancellation offers no return for the goods still on board.
- Implementation: Return empty only when all deliveries of the order are done. If some are done, open the work item with unknown quantities, so the dispatcher enters them; do not guess.
- Tests: TC-204-U1, TC-204-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-005-T05-AC1: Goods on board after a late cancellation always have a work item

### EP-005-T06 · Late cancellation after a trip transfer

- Status: PENDING
- Source: [ENG-205](../../improvement-plan/03-engineering-backlog.md#eng-205--late-cancellation-after-a-trip-transfer) · Dispatch · size S · gate G3
- Priority: P2
- Depends on: EP-005-T05
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripTransferIT.java`
- Description: After a transfer the pickup is recorded on the first trip, so the system does not find the goods on the second one.
- Implementation: Look for the finished pickup along `transferred_from_trip_id`, with a limit of 10 steps. Attach the return order to the trip that runs now.
- Tests: TC-205-U1, TC-205-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-005-T06-AC1: A late cancellation after a transfer gives the same work item as without one

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-011-U1` Skipped stop with one pending and one done task: only the pending one is cancelled | unit | EP-005-T01 | here |
| `TC-011-I1` `DR01`: complete with a skipped delivery; the order is waiting again, can be planned on a second trip, and has one open work item | integration | EP-005-T01 | CI |
| `TC-011-I2` Sending the completion twice creates one work item | integration | EP-005-T01 | CI |
| `TC-011-E1` Extend `frontend/e2e/shortfall-failed-reschedule.spec.ts` with a skipped stop that is planned again | e2e or manual | EP-005-T01 | CI, staging or device |
| `TC-012-U1` The sheet lists skipped stops, and lists nothing when there are none | unit | EP-005-T02 | here |
| `TC-012-U2` "Complete anyway" records exactly one event | unit | EP-005-T02 | here |
| `TC-202-U1` On board: none, one of two orders, all, already returned | unit | EP-005-T03 | here |
| `TC-202-I1` Cancel before pickup (no warning) and after pickup (warning, then one work item per order) | integration | EP-005-T03 | CI |
| `TC-202-E1` Cancel a loaded trip in the office and plan the order again | e2e or manual | EP-005-T03 | CI, staging or device |
| `TC-203-U1` `NOT_READY` gives `FAILED`, all other pickup types stay as they are | unit | EP-005-T04 | here |
| `TC-203-U2` Order status after a failed pickup and after the second attempt | unit | EP-005-T04 | here |
| `TC-203-I1` Not ready, reschedule, second trip, delivery; one statement line with the vain journey | integration | EP-005-T04 | CI |
| `TC-203-E1` The same flow through phone and office | e2e or manual | EP-005-T04 | CI, staging or device |
| `TC-204-U1` 0, 1 of 2 and 2 of 2 deliveries done, with and without an existing return order | unit | EP-005-T05 | here |
| `TC-204-I1` Cancel an order with one of two deliveries done; the work item can be resolved with a return order | integration | EP-005-T05 | CI |
| `TC-205-U1` Chain of length 0, 1 and 2 | unit | EP-005-T06 | here |
| `TC-205-I1` Pickup, transfer, cancel, return order on the second trip | integration | EP-005-T06 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| ENG-204 and ENG-205 are due later (gate G3) than the rest (gate G1) | ASSUMED | The review of the plan waits for two small tasks; if the pilot is urgent, move them to an own plan with the consent of the user | Project owner |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-005`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
