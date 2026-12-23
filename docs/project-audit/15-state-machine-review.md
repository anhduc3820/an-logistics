# 15 · State Machine Review

Second-pass review of revision `b7704bb`. Finding IDs `DR-xx` are registered in [14](14-business-scenario-validation.md#register-of-new-findings).

## Summary

| Requested machine | In this system | Verdict |
| --- | --- | --- |
| Order | `orders.status`, always derived from its points | Sound; can freeze when its inputs freeze (DR-01, DR-04) |
| Dispatch | `trips.status` | Sound; one transition lives outside the main table (DR-19) |
| Delivery | `stops.status`, `stop_tasks.status`, `order_points.status` | One illegal end state (DR-01), one misleading state (DR-05) |
| Driver | Employment status, account status and shift. No online state | Changes do not reach running trips (DR-11) |
| Settlement | Period, reopen request and correction | Strong controls; one dead end (DR-08) |
| Payment, Refund, Wallet | Do not exist | `NOT_APPLICABLE` |

Properties shared by the trip, order and settlement commands:

- **Transaction:** one use case, one transaction. The trip, order or company is locked first.
- **Events:** written to the outbox in the same transaction, so a state never changes without its event.
- **Authorization:** each use case carries one permission marker, checked at build time. Drivers act only on trips assigned to them; others get "not assigned".
- **Recovery:** failed listeners are retried by `EventRepublisher`; after the last attempt an operator is needed (AUD-18).

## Order

The status is never set by hand. `OrderStatusCalculator` derives it from the points (`backend/src/main/java/vn/anlogistics/tms/order/domain/OrderStatusCalculator.java:26-81`).

```mermaid
stateDiagram-v2
  [*] --> UNASSIGNED
  UNASSIGNED --> ASSIGNED: planned on a trip
  ASSIGNED --> UNASSIGNED: removed, trip cancelled
  ASSIGNED --> PICKING_UP: trip starts
  PICKING_UP --> IN_TRANSIT: pickups finished
  IN_TRANSIT --> PARTIALLY_DONE: some deliveries finished
  IN_TRANSIT --> DONE
  IN_TRANSIT --> DONE_WITH_ISSUES
  IN_TRANSIT --> FAILED: all deliveries failed
  PARTIALLY_DONE --> DONE
  PARTIALLY_DONE --> DONE_WITH_ISSUES
  FAILED --> RESCHEDULED: new delivery attempt
  DONE_WITH_ISSUES --> RESCHEDULED: new delivery attempt
  UNASSIGNED --> RESCHEDULED: new time
  RESCHEDULED --> ASSIGNED: planned again
  UNASSIGNED --> CANCELLED
  ASSIGNED --> CANCELLED
  PICKING_UP --> CANCELLED: late cancel
  IN_TRANSIT --> CANCELLED: late cancel
  DONE --> [*]
  CANCELLED --> [*]
```

The diagram shows the main paths; because the status is derived, other jumps are possible when several points change together.

| Aspect | Detail |
| --- | --- |
| Refused | Cancelling a finished or split order; rescheduling `DONE` or `CANCELLED`; rescheduling a point that is on a trip (`backend/src/main/java/vn/anlogistics/tms/order/domain/OrderLifecyclePolicy.java:24-40`) |
| Who | `order.write` for all office commands |
| Side effects | Cancel publishes `OrderCancelled`, `OrderStatusChanged`, `OrderCompleted` and an audit record |
| Period guard | Cancel and reschedule are refused once the period is locked |
| Note | `FAILED` and `DONE_WITH_ISSUES` are finished **but can reopen**, so `OrderCompleted` can be sent more than once. Settlement expects this, except after closing (DR-03) |

**Inconsistent combinations that can occur**

| Combination | Cause | Finding |
| --- | --- | --- |
| Order `PICKING_UP` or `IN_TRANSIT`, its trip `COMPLETED` | Skipped stop | DR-01 |
| Order `IN_TRANSIT`, no trip | Running trip cancelled | DR-04 |
| Order `IN_TRANSIT`, nothing loaded | Goods not ready | DR-05 |
| Order `CANCELLED`, task `PENDING` on a `DRAFT` trip | Cancel during planning | AUD-14, reproduced in [16](16-concurrency-and-consistency-review.md#reproduction-results) |

## Dispatch (trip)

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> DISPATCHED: dispatch
  DISPATCHED --> DRAFT: recall or reject
  DISPATCHED --> ACCEPTED: accept
  ACCEPTED --> IN_PROGRESS: start
  DISPATCHED --> IN_PROGRESS: start arrives before accept, flagged
  DRAFT --> IN_PROGRESS: outside carrier
  IN_PROGRESS --> TRANSFERRED: breakdown
  IN_PROGRESS --> COMPLETED
  TRANSFERRED --> COMPLETED: final km
  DRAFT --> CANCELLED
  DISPATCHED --> CANCELLED
  ACCEPTED --> CANCELLED
  IN_PROGRESS --> CANCELLED: late cancel
  COMPLETED --> [*]
  CANCELLED --> [*]
```

| Transition | Who | Guard | Main side effects |
| --- | --- | --- | --- |
| Dispatch | `trip.dispatch` | Vehicle, driver and at least one task; eligibility re-checked | Proof rules copied to tasks, driver notified |
| Recall | `trip.dispatch` | Still `DISPATCHED` | Trip returns to `DRAFT` |
| Accept, reject | Assigned driver | Still `DISPATCHED`; rejecting needs a reason | Reject clears the driver |
| Start | Assigned driver | Start km and photo | Shift opens, first stop `EN_ROUTE` |
| Transfer | `trip.dispatch` | `IN_PROGRESS` | New `DRAFT` trip with the unfinished tasks |
| Complete | Assigned driver, or office backfill | All stops finished **or skipped**; end km ≥ start km | `TripCompleted`, then billable facts |
| Cancel | `trip.dispatch` | Not `TRANSFERRED` or `COMPLETED`; reason | Unfinished tasks released |

Illegal transitions are refused in `Trip.apply` (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/Trip.java:16-48`). Office commands also check `version`; driver events lock the trip row (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java:582-593`).

### DR-19
**Trip transitions are defined in two places (P3)**

Office commands use `Trip.apply`. Driver events use `StopMilestonePolicy`, which also accepts a start from `DISPATCHED` (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java:114-124`). That is sensible for offline phones, but the spec diagram and `Trip.apply` do not have it, so a reader of either will believe it is impossible.

**Remediation.** Add an explicit `StartWithoutAccept` transition to `Trip` and let the policy delegate to it. Add the arrow to `docs/02-nghiep-vu.md`. Cover it with a table test over all 7 states and all transitions. Size: S.

## Delivery (stop, task, order point)

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> EN_ROUTE
  EN_ROUTE --> ARRIVED
  ARRIVED --> IN_SERVICE: work started
  IN_SERVICE --> DONE
  IN_SERVICE --> DONE_WITH_ISSUES
  IN_SERVICE --> FAILED
  ARRIVED --> FAILED
  PENDING --> SKIPPED
  EN_ROUTE --> SKIPPED
  ARRIVED --> SKIPPED
  SKIPPED --> ARRIVED: driver returns
  SKIPPED --> CANCELLED: recommended when the trip completes
  PENDING --> CANCELLED
  PENDING --> TRANSFERRED
```

The arrow `SKIPPED → CANCELLED` on completion is **recommended, not implemented** (DR-01).

| Level | States | Source of truth |
| --- | --- | --- |
| Stop | 10 | Driver milestones, then its tasks (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopStatusCalculator.java`) |
| Task | `PENDING`, `DONE`, `DONE_WITH_ISSUES`, `FAILED`, `CANCELLED`, `TRANSFERRED` | Driver events, cancel, transfer |
| Order point | `UNPLANNED`, `PLANNED`, `IN_PROGRESS`, `DONE`, `DONE_WITH_ISSUES`, `FAILED`, `CANCELLED` | Copy of the task, by event (`backend/src/main/java/vn/anlogistics/tms/order/application/StopTaskChangedListener.java:66-80`) |

Out-of-order milestones are recorded and flagged rather than refused (BR-11). This suits phones that sync late. A second result for a finished task returns `CONFLICT`.

**Missing invariant.** "A `COMPLETED` trip has no `PENDING` task" is not enforced anywhere. It is the single rule that would have exposed DR-01. Assert it in `TripCompletion` and in the jqwik state-machine test.

### DR-13
**A sync conflict can be closed but not resolved (P2)**

**Scenario.** The driver delivers while offline. Meanwhile the office cancels the stop. The delivery arrives as `CONFLICT`: the event is kept and a work item opens, as BR-16 requires.

BR-16 also says the dispatcher decides. The only action available is to close the item with a note (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/CloseWorkItemUseCase.java:36-51`). The real delivery cannot be applied, so the order stays cancelled and the photos stay outside the order's proof.

**Remediation.** Offer two explicit outcomes on `SYNC_CONFLICT` items:

- *keep the office decision*: close with a reason;
- *accept the driver's result*: replay the stored event's data through the office path used by backfill (BR-18), with a reference to the original event.

Refuse the second choice when the period is closed or the order is on another active trip. Never modify the original event. Size: M–L; a written manual procedure is acceptable for the first months.

## Driver

There is no online/offline state, and none is needed: work is assigned, not offered. Three independent states exist:

- **Fleet status:** `ACTIVE` ↔ `SUSPENDED` (`backend/src/main/java/vn/anlogistics/tms/fleet/domain/DriverStatus.java`).
- **User account:** active ↔ `DISABLED`. Disabling ends all sessions.
- **Shift:** open or closed, as below.

```mermaid
stateDiagram-v2
  [*] --> OPEN: first trip starts
  OPEN --> CLOSED: driver ends, no running trip
  OPEN --> CLOSED: idle 2 hours, no running trip
  CLOSED --> [*]
```

| Aspect | Detail |
| --- | --- |
| Who | Fleet status: `fleet.write`. Account: user administration. Shift: the driver or the system job |
| Integrity | One open shift per driver, by unique index; confirmed with parallel inserts |
| Events | Fleet status publishes an audit record only |
| Inconsistent combination | `SUSPENDED` or `DISABLED` with a trip `IN_PROGRESS`: DR-11 |
| Inconsistent combination | Shift closed on the server, still open on the phone: DR-02 |

## Settlement

```mermaid
stateDiagram-v2
  [*] --> OPEN
  OPEN --> CLOSED: close, version N+1
  CLOSED --> REOPEN_REQUESTED: accountant asks
  REOPEN_REQUESTED --> OPEN: director approves, lines rebuilt
  REOPEN_REQUESTED --> CLOSED: director refuses
```

Correction of a completed trip:

```mermaid
stateDiagram-v2
  [*] --> APPLIED: within the threshold
  [*] --> PENDING_APPROVAL: above the threshold
  PENDING_APPROVAL --> APPLIED: another person approves
  PENDING_APPROVAL --> REJECTED: another person refuses
```

| Aspect | Detail |
| --- | --- |
| Authorization | Close, request, approve and correct are separate permissions. The requester cannot approve their own request |
| Transaction | Company-wide advisory lock (`backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java:95-96`) |
| Immutability | Each close writes a new version; earlier versions are never updated |
| Stale approval | Refused if the value changed since the request |
| Weak point | Closing does not check readiness (AUD-05, IMP-011) |

### DR-08
**Pending correction is stuck after closing (P2)**

**Scenario.** The dispatcher corrects km from 100 to 140, which needs approval. Before anyone decides, the accountant closes the period.

`assertCanDecide` throws `PERIOD_CLOSED` for **both** approve and reject (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java:89-100`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RejectCorrectionUseCase.java:61`). The work item cannot be finished until the period is reopened. The closed statement also contains a figure someone had formally disputed.

**Remediation**

1. Rejecting changes no figure, so allow it after closing. Keep the block on approval.
2. List pending corrections as a blocker in the readiness check (IMP-011).
3. Test: close with a pending correction, then reject; approve must still fail.

Size: S.

## Paperwork and work items

| Machine | States | Verdict |
| --- | --- | --- |
| Original documents | `NOT_REQUIRED`; `NOT_COLLECTED` → `COLLECTED_BY_DRIVER` → `RECEIVED_BY_OFFICE` → `RETURNED_TO_CUSTOMER` | Steps cannot be jumped (`backend/src/main/java/vn/anlogistics/tms/documents/domain/Paperwork.java`) |
| Work item | `OPEN` → `IN_PROGRESS` → `CLOSED` | Version-checked; closing is a note, not an outcome (DR-13) |

## Payment, refund and wallet

**These machines do not exist, and none is recommended now.** The company bills three regular customers on statements. The owner has shelved pricing. Inventing states for unused features would add risk without value.

If the business later approves pricing and payment, the minimum safe design is:

Payment:

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> SUCCEEDED: verified callback or reconciliation
  PENDING --> FAILED
  PENDING --> EXPIRED
  EXPIRED --> SUCCEEDED: late callback
```

Refund:

```mermaid
stateDiagram-v2
  [*] --> REQUESTED
  REQUESTED --> PROCESSING: another person approves
  PROCESSING --> COMPLETED
  PROCESSING --> FAILED
  FAILED --> PROCESSING: retry, same key
```

| Need | Rule |
| --- | --- |
| Duplicate callback | Unique (provider, provider reference); a repeat returns the first result |
| Late callback | Accept after `EXPIRED`, then open a work item |
| Partial refund | Sum of non-failed refunds ≤ amount paid, checked under a lock on the payment |
| Balance | Append-only ledger; a balance is derived, never edited |
| Provider down | Daily reconciliation against the provider's report |

The project already has the needed pieces: outbox, idempotency keys, advisory locks and separate approval. For bank transfer against a monthly invoice, recording receipts by hand is enough. A wallet serves marketplaces and has no use here.

## Recommended tests

| Test | Covers |
| --- | --- |
| Every trip state × every transition, both entry points | DR-19 |
| Property: completed trip has no `PENDING` task | DR-01 |
| Property: every unfinished order is on an open trip, in the waiting list, or has an open work item | DR-01, DR-04, DR-05 |
| Close with a pending correction, then reject | DR-08 |
| Offline delivery against a cancelled stop, then each resolution | DR-13 |

The third property is the most valuable: it states the business need, "no order is forgotten", in one assertion.
