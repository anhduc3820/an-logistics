# 14 · Business Scenario Validation

Second-pass review of revision `b7704bb` (2026-12-22). It follows real situations through the code from start to end. First-pass findings are cited (`AUD-xx`, `IMP-xxx`), not repeated. This file also holds the **register of new findings, `DR-xx`**.

Companion reports: [15 state machines](15-state-machine-review.md) · [16 concurrency](16-concurrency-and-consistency-review.md) · [17 business rules](17-business-rules-review.md) · [07 first-pass register](07-security-and-reliability-audit.md#master-findings-register)

## How to read the verdicts

| Verdict | Meaning |
| --- | --- |
| HANDLED | The code covers the scenario, including the usual failure cases |
| PARTIAL | The main path works, but a realistic variant leaves wrong or stuck data |
| GAP | The scenario is not covered |
| NOT_APPLICABLE | The business does not work this way; the closest real equivalent is named |

**Method.** Verdicts come from reading the code. Six database-level situations were also run against the real schema ([16](16-concurrency-and-consistency-review.md#reproduction-results)). The application itself was not started and no test suite was run for this pass.

**Framing.** This is a private-fleet TMS: one dispatcher assigns work to employed drivers. There is no driver marketplace, wallet or online payment. "Customer" actions are entered by the office.

## Main result

The normal flow is sound: create, dispatch, run, deliver and close all hold together, and repeated or late driver events are safe. The weak points are **orders that leave the normal flow halfway**. Three deserve attention before go-live:

1. A stop the driver skips can strand its orders permanently (DR-01).
2. An SOS sent outside an open shift is discarded by the server while the phone says it is being sent (DR-02).
3. A redelivery that finishes after the period closed never reaches the statement (DR-03).

## Register of new findings

| ID | Priority | Finding | Confidence | Detail | Related |
| --- | --- | --- | --- | --- | --- |
| DR-01 | P1 | Skipped stop strands its orders after the trip completes | Verified in code; database part reproduced | [below](#dr-01) | - |
| DR-02 | P1 | SOS or incident outside an open shift is rejected | Verified in code; matches the written spec | [below](#dr-02) | AUD-04, AUD-11 |
| DR-03 | P1 | Redelivery finished after period close is lost to the statement | Verified in code | [below](#dr-03) | AUD-05, IMP-012 |
| DR-04 | P2 | Cancelling a running trip leaves picked-up orders `IN_TRANSIT` with no trip | Verified in code | [below](#dr-04) | AUD-15, IMP-025 |
| DR-05 | P2 | "Goods not ready" counts as picked up | Verified in code | [below](#dr-05) | - |
| DR-06 | P2 | Late cancel of a partly delivered order ignores the remaining goods | Verified in code | [below](#dr-06) | AUD-15 |
| DR-07 | P2 | Late cancel after a vehicle transfer looks at the wrong truck | Verified in code | [below](#dr-07) | AUD-15 |
| DR-08 | P2 | A pending correction can be neither approved nor rejected after closing | Verified in code | [15](15-state-machine-review.md#dr-08) | AUD-05, IMP-011 |
| DR-09 | P2 | Two recalculations of the same trip lose one result | SQL-level reproduction | [16](16-concurrency-and-consistency-review.md#dr-09) | AUD-08 |
| DR-10 | P2 | Changing the delivery time can move an order to another period without approval | Verified in code; rule unclear | [17](17-business-rules-review.md#dr-10) | AUD-16 |
| DR-11 | P2 | Suspending a driver ignores the trip they are running | Verified in code | [below](#dr-11) | - |
| DR-12 | P2 | No alert when a driver does not accept, start or arrive | Verified in code | [below](#dr-12) | - |
| DR-13 | P2 | A sync conflict can be closed but not resolved | Verified in code | [15](15-state-machine-review.md#dr-13) | AUD-04 |
| DR-14 | P3 | A concurrent duplicate SOS can publish an event without an incident | Potential risk | [16](16-concurrency-and-consistency-review.md#dr-14) | - |
| DR-15 | P3 | Shift hours are overstated by late sync and idle time | Verified in code | [17](17-business-rules-review.md#dr-15) | - |
| DR-16 | P3 | Missing loading party is recorded as "warehouse" | Verified in code | [17](17-business-rules-review.md#dr-16) | - |
| DR-17 | P3 | Whole-trip km appears on every order line of a shared trip | Verified in code; client question | [17](17-business-rules-review.md#dr-17) | AUD-09, IMP-018 |
| DR-18 | P3 | Phone time decides billing dates even when flagged as wrong | Verified in code | [17](17-business-rules-review.md#dr-18) | - |
| DR-19 | P3 | Trip transitions are defined in two places | Observation | [15](15-state-machine-review.md#dr-19) | AUD-25 |
| DR-20 | P3 | Waiting-order list is cut at 200 without notice; KPI targets are in code | Verified in code | [17](17-business-rules-review.md#dr-20) | - |
| DR-21 | P3 | Some rules are written more than once | Verified in code | [17](17-business-rules-review.md#dr-21) | - |
| DR-22 | P3 | Changing a setting changes the recalculation of past trips | Verified in code | [17](17-business-rules-review.md#dr-22) | - |

## Order scenarios

| Scenario | Verdict | What the code does |
| --- | --- | --- |
| Customer creates an order | HANDLED | Entered by the office, or generated by a recurring template (at most one per pickup date, BR-31). An `Idempotency-Key` guards creation ([06](06-api-and-integration-audit.md)); the stuck-key case is AUD-23. Self-service ordering is not in scope |
| Customer modifies an order | HANDLED | Points and items change only while `UNASSIGNED`; other fields need a reason (`docs/02-nghiep-vu.md`, Đ-35) |
| Customer cancels before pickup | PARTIAL | Reason required, order row locked, version checked (`backend/src/main/java/vn/anlogistics/tms/order/application/CancelOrderUseCase.java:62-86`). A trip being planned at the same moment can keep the cancelled order: AUD-14, now [reproduced](16-concurrency-and-consistency-review.md#reproduction-results) |
| Driver accepts the order | HANDLED | Drivers accept **trips**. `DISPATCHED` → `ACCEPTED`; rejecting needs a reason and returns the trip to `DRAFT` (BR-29) |
| Driver fails to arrive | GAP | Only "trip not opened" and "GPS position stale" raise work items: DR-12 |
| Cancellation after driver acceptance | HANDLED | Pending tasks are cancelled and the trip continues for other orders (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/OrderCancelledListener.java:60-70`) |
| Cancellation after goods are loaded | PARTIAL | Normal case opens a return work item. Partly delivered orders and transferred trips are missed: DR-06, DR-07 |
| Pickup completed | HANDLED | Proof rules come from the customer, copied at dispatch time (BR-12) |
| Pickup fails or goods not ready | GAP | DR-05 |
| Delivery completed | HANDLED | Order status is recalculated and `OrderCompleted` carries the full statement snapshot |
| Delivery fails | HANDLED | Photo, reason and responsible party required (`backend/src/main/java/vn/anlogistics/tms/execution/application/StopIssueEventHandler.java:110-117`); the office picks return order or redelivery |
| Redelivery crosses a closed period | GAP | DR-03 |
| Stop postponed and never visited | GAP | DR-01 |
| Reassignment required | HANDLED | Driver may change until acceptance. Later, the trip must be cancelled or transferred (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java:81-84`) |
| Refund requested | NOT_APPLICABLE | No money is collected. Equivalents: a return order for goods, a correction or reopened period for figures |

## Dispatch scenarios

| Scenario | Verdict | What the code does |
| --- | --- | --- |
| Multiple eligible drivers | HANDLED | The dispatcher sees eligible drivers with reasons and warnings (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleDriversUseCase.java`). Choice stays human, which suits 7 trucks |
| Multiple drivers accept simultaneously | NOT_APPLICABLE | A trip has one assigned driver. A former driver's event returns `CONFLICT` |
| Two trips take the same truck or driver | PARTIAL | A warning, not a block (BR-09). Concurrent assignment misses the warning: AUD-13, [reproduced](16-concurrency-and-consistency-review.md#reproduction-results) |
| Acceptance timeout | PARTIAL | Alert after 15 minutes if the trip was never **opened** (`backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java:138-145`). Opened but not accepted: DR-12 |
| Driver becomes unavailable | PARTIAL | Checked at assignment and again at dispatch (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java:80-81`), not afterwards: DR-11 |
| Stale driver location | HANDLED | `StalePositionJob` opens a work item after 10 minutes, provided the GPS integration is on (AUD-06) |
| No available drivers | HANDLED | The trip stays `DRAFT`, or the office uses an outside carrier (`OUTSOURCED`) |
| Driver rejects | HANDLED | Reason required, driver cleared, dispatcher informed |
| Dispatch service temporarily fails | HANDLED | One process, so there is no partial failure between services. The state change and its events commit together; the outbox retries. Exhausted events need a manual tool: AUD-18 |

## Payment scenarios

A search of `backend/src/main/java/vn/anlogistics/tms/`, the migrations and both frontend apps for wallet, refund, payment, commission and invoice found **no matches**. The owner shelved pricing on 2026-12-14 (AUD-09). None of these scenarios can occur today.

| Scenario | Verdict | Closest real equivalent and its status |
| --- | --- | --- |
| Payment succeeds | NOT_APPLICABLE | Customer confirms a statement version (`backend/src/main/java/vn/anlogistics/tms/settlement/application/RecordCustomerConfirmationUseCase.java`) |
| Payment fails | NOT_APPLICABLE | Customer disputes a statement: request reopening, a different person approves (BR-25) |
| Callback duplicated | NOT_APPLICABLE | Repeated driver events (BR-15) and repeated module events (`ProcessedEventRegistry`) are both safe |
| Callback late | NOT_APPLICABLE | Late driver event after closing: only logged. AUD-05, DR-03 |
| Customer cancels after payment | NOT_APPLICABLE | Late cancel keeps the billable facts and creates a statement line |
| Delivery done but settlement fails | NOT_APPLICABLE as payment | The settlement listener retries through the outbox; exhausted events are AUD-18 |
| Refund partially completed | NOT_APPLICABLE | Partial rejection creates a return for the missing quantity only (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/ReturnCargoPolicy.java:28-39`) |

What a payment feature would need, if the business ever approves one, is in [15](15-state-machine-review.md#payment-refund-and-wallet).

## Driver scenarios

| Scenario | Verdict | What the code does |
| --- | --- | --- |
| Online/offline | HANDLED by design | There is no online status. A shift opens at the first trip start and closes by hand or after 2 idle hours with no running trip (BR-27) |
| Multiple jobs | HANDLED | One trip holds many orders. Overlapping trips raise a warning |
| Loses network | PARTIAL | Events and photos queue on the phone. One bad item can block the queue: AUD-03 |
| GPS unavailable | HANDLED | Milestones are still recorded, flagged `geofence_mismatch` (BR-10). SOS waits at most 500 ms for a position |
| Invalid proof of delivery | HANDLED | Server checks the stored object and the customer's rules, then rejects. The driver has no way to correct a rejected event: AUD-04 |
| Account suspended during an active order | GAP | DR-11 |
| Emergency | PARTIAL | DR-02 |
| Truck breaks down | HANDLED | Remaining tasks move to a new trip (BR-26); a later cancel is DR-07 |

## Finding details

### DR-01
**Skipped stop strands its orders (P1)**

**Scenario.** A customer's gate is closed. The driver taps "skip" with a reason, finishes the other stops, enters the final km and completes the trip.

**What happens**

1. Completion accepts `SKIPPED` stops (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java:131-139`), and the phone offers it (`frontend/apps/driver/src/trips/stopActions.ts:307-314`).
2. Completing the trip never looks at the unfinished tasks and opens no work item (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripCompletion.java:63-118`). Skipping itself writes only an audit entry (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java:193-198`).
3. The task stays `PENDING` on a `COMPLETED` trip, and the order point stays `IN_PROGRESS`.

Every way out is then closed:

| Attempt | Result |
| --- | --- |
| Put the order on a new trip | Refused: the point still has an active task (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java:66-86`, `backend/src/main/resources/db/migration/V202612070910__dispatch_create_trips.sql:110`) |
| Reschedule | Refused: only `UNPLANNED` or `FAILED` points (`backend/src/main/java/vn/anlogistics/tms/order/domain/OrderLifecyclePolicy.java:33-35`) |
| Cancel | Allowed, but completed trips are not searched, so no return work item opens (`backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java:781-789`) |
| Notice it on the board | The waiting list shows only `UNASSIGNED` and `RESCHEDULED` (`backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java:361`) |
| Bill it | The order never completes, so no statement line is created |

The glossary calls the state "temporarily skipped", so a permanent outcome contradicts its meaning. The existing unit test asserts only that completion is allowed.

**Remediation.** Keep completion possible, because the driver may be far away.

1. In `TripCompletion`, for each `PENDING` task on a `SKIPPED` stop: cancel the task and publish `StopTaskChanged`, so the point returns to `UNPLANNED`.
2. Open one `STOP_ISSUE` work item per affected order, naming the skip reason. A delivery point whose goods are on board needs this, because the order will read `IN_TRANSIT` (DR-04).
3. Warn the driver on the completion screen when skipped stops remain.
4. Tests: skipped pickup, skipped delivery with goods on board, mixed stop, and re-planning afterwards.
5. Add a one-off query to the go-live checklist: `PENDING` tasks on `COMPLETED` trips must be zero.

**Owner decision:** should a skipped delivery count as a failed attempt, and by whom? Size: M.

### DR-02
**SOS outside an open shift is discarded (P1)**

**Scenario.** A driver finishes the last trip and drives the empty truck back. After two idle hours the server closes the shift. An accident follows and the driver holds SOS.

**What happens**

- The handler rejects SOS and incidents without an open shift, before anything else (`backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java:62-65`). No incident, work item or escalation is created.
- The phone still shows the button. Its local "in shift" mark is removed only when the driver ends the shift by hand (`frontend/apps/driver/src/App.tsx:186`), not when the server auto-closes it (`frontend/apps/driver/src/trips/useInShift.ts:6-15`).
- The phone displays "SOS recorded, sending. Call the duty number." (`frontend/apps/driver/src/vi.ts:168`). The call button appears only if a hotline is configured, and `sos.hotline` defaults to empty (`backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java:67-68`).
- After the rejection, the shift screen only counts it among "events rejected by the server" (`frontend/apps/driver/src/vi.ts:83-84`); it does not say that the SOS failed.
- Before the first trip start, the button is not shown at all.

While a trip is running the shift stays open, so SOS works during trips. Mitigation in place: the text tells the driver to call. The behaviour follows the written spec ("during a shift"), so this is a gap in the rule, not a coding slip.

**Remediation**

1. Always accept `SOS_RAISED` from an authenticated driver. Record the incident with a flag such as `outside_shift`.
2. Keep the consent rule: without an open shift, store no location (BR-28). The dispatcher still gets the name and phone.
3. Show the button whenever a driver is logged in. Clear the local mark when the server reports no open shift.
4. If the server rejects an SOS for any reason, replace the reassuring text with "not received, call now".
5. Require `sos.hotline` before go-live ([11](11-production-readiness-checklist.md)); night duty is AUD-11.

Update the spec tab and add an Đ-xx entry in the same PR. Size: S–M.

### DR-03
**Redelivery finished after closing is lost to the statement (P1)**

**Scenario.** Delivery fails on the 14th. A redelivery is arranged for the 16th. The accountant closes the 1–15 period on the 16th in the morning. The driver delivers that afternoon.

**What happens.** `FAILED` is a finished order state, so a line already exists in the first period. Rescheduling is refused only when the period is **already** closed (`backend/src/main/java/vn/anlogistics/tms/order/application/RescheduleOrderUseCase.java:76-78`). When the redelivery completes, settlement sees a closed period, writes a log warning and returns (`backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java:71-83`). The statement keeps saying "failed", with no second trip, km or redelivery count. Nobody is told.

This is a concrete, ordinary route into AUD-05: no phone needs to be offline.

**Remediation**

1. In the closing readiness check (IMP-011), list orders in the period that have an unfinished delivery attempt.
2. For data arriving later (IMP-012), create a visible record instead of a log line: a work item for the accountant with the order, the period and the difference.
3. **Owner decision:** carry the redelivery into the next period as a supplementary line, or require reopening. The first fits BR-23 ("next period, never reopen automatically") but needs the one-line-per-order constraint to be relaxed (`backend/src/main/resources/db/migration/V202612111100__settlement_create_statement_tables.sql:48`).

Size: M, on top of IMP-011 and IMP-012.

### DR-04
**Cancelling a running trip hides picked-up orders (P2)**

Cancelling an `IN_PROGRESS` trip cancels only the `PENDING` tasks (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java:80-101`). An order already picked up has a finished pickup and an `UNPLANNED` delivery. Its status becomes `IN_TRANSIT`, though no trip carries it, and the waiting list does not show it. The delivery point can still be planned if the dispatcher remembers the order code.

AUD-15 reported the missing follow-up for the goods. The new point is that the order also disappears from the work list.

**Remediation.** Extend IMP-025: open a work item per loaded order. Add "in transit without a trip" to the waiting query (delivery point `UNPLANNED` and no active task) with its own label. Size: S–M.

### DR-05
**"Goods not ready" counts as picked up (P2)**

`NOT_READY` is a pickup exception (`backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java:15`). Like every exception it closes the task as `DONE_WITH_ISSUES`, and it must meet the pickup proof rules (`backend/src/main/java/vn/anlogistics/tms/execution/application/StopIssueEventHandler.java:144-149`). The system then treats the goods as loaded, and the delivery stays open on the trip.

The office cannot repair this: only delivery points can be rescheduled (`backend/src/main/java/vn/anlogistics/tms/order/application/RescheduleOrderUseCase.java:100-105`), and an order with a finished task cannot be removed from the trip (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/UpdateTripUseCase.java:144-150`). What remains is a late cancel, which records a late-cancel billing fact, plus a re-typed order.

**Remediation.** Treat `NOT_READY` as a failed pickup: no goods on board, no signature required, reason and photo kept. Cancel the order's remaining tasks on that trip and return both points to planning, using a new pickup attempt as BR-05 does for deliveries. Confirm with the client whether the wasted journey is billable. Size: M.

### DR-06
**Late cancel of a partly delivered order (P2)**

An order has two delivery points. The first is delivered, then the customer cancels. `ReturnCargo` treats **any** finished delivery as "no goods left" (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java:134-142`), so no work item opens, although the goods for the second point are still on the truck.

**Remediation.** Compare finished deliveries with all deliveries of the order. If any delivery is unfinished, open the work item; quantities may be unknown, a case the code already supports (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/ReturnCargo.java:82-85`). Add a test with two delivery points. Size: S.

### DR-07
**Late cancel after a vehicle transfer (P2)**

After a breakdown, finished pickups stay on the old trip and only unfinished tasks move (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/TransferTripUseCase.java:105-181`). `cargoOf` searches for a finished pickup within **one** trip:

- old trip `COMPLETED`: it is not searched, and the new trip has no finished pickup, so no work item opens;
- old trip still `TRANSFERRED`: the work item points to the broken truck, and a return cannot be attached there.

**Remediation.** When a trip has `transferred_from_trip_id`, look for the pickup along the transfer chain and place the work item on the trip that holds the order's active delivery task. Size: S–M.

### DR-11
**Suspending a driver ignores the running trip (P2)**

`UpdateDriverUseCase` saves the new status and an audit record, nothing else (`backend/src/main/java/vn/anlogistics/tms/fleet/application/UpdateDriverUseCase.java:47-74`). Disabling the user account also ends all sessions (`backend/src/main/java/vn/anlogistics/tms/identity/application/UpdateUserUseCase.java:153-155`). In both cases no active trip is checked and no event tells dispatch. With a disabled account, actions still queued on the phone receive 401 and stay there.

Suspension alone leaves the driver able to accept and start an already dispatched trip.

**Remediation**

1. Publish `DriverAvailabilityChanged` from `fleet` and `UserDisabled` from `identity`. Modules may not call `dispatch`, so an event is the correct route (ADR-22).
2. `dispatch` opens a work item listing the driver's open trips.
3. Warn in the admin form before saving. Do not block: suspension after an accident must work immediately.
4. Document the recovery: the office uses backfill (BR-18) for work still on the phone.

Size: M.

### DR-12
**No alert for "does not accept, start or arrive" (P2)**

`findUnseenTrips` requires `first_seen_at is null`. Once the driver opens the trip, the system never complains again. Nothing compares planned start or delivery windows with the clock, although the data exists: `planned_start_at` is mandatory for assignment (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java:100-109`).

**Remediation.** Add one job beside `UnseenTripJob` with three checks: opened but not accepted, accepted but not started after the planned start, and delivery window passed without arrival. Reuse work items, one per trip and type, with thresholds as settings keys. Start with the first two; the third depends on customers supplying windows. Ask the dispatcher for the thresholds. Size: M.

## Hypotheses checked and rejected

| Hypothesis | Why it is wrong |
| --- | --- |
| The driver can be swapped while a trip runs | Blocked (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java:81-84`) |
| Trips without planned times escape the overlap check | Assignment refuses them (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java:100-109`) |
| SOS fails while a trip is running | The shift cannot auto-close during a trip (`backend/src/main/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJob.java:48-49`) |
| One order point can be on two trips | Unique index; second insert failed in the test |
| A driver opens two shifts by retrying | Unique index; four parallel inserts left one shift |

## Suggested order of work

| Step | Items | Why |
| --- | --- | --- |
| Before go-live | DR-01, DR-02 | Lost orders and lost emergency calls |
| Before the first real closing | DR-03, DR-08, with IMP-011 and IMP-012 | They change the same code |
| First month | DR-04 to DR-07, DR-11, DR-12 | Exceptions the dispatcher can work around by phone at 12–20 trips a day |

These items are not yet in [13](13-implementation-backlog.md). Add them once the owner decisions above are made.
