# 02 · Business Domain Audit

Status values are the ones defined in [03-feature-gap-analysis.md](03-feature-gap-analysis.md). Findings (`AUD-xx`) are described in [07](07-security-and-reliability-audit.md).

## 1. Business context

| Aspect | On-demand marketplace | An Logistics (this project) |
| --- | --- | --- |
| Supply | Independent drivers who compete for jobs | 7 company trucks with employed drivers, plus outsourced carriers |
| Demand | Any member of the public | Contract customers; three regular ones, the largest about 70% |
| Assignment | Automatic offer with a timeout | One dispatcher who knows the drivers |
| Price | Instant quote, prepaid | Contract terms, periodic statement |
| Money | Wallet, commission, payout | Statement, then an invoice outside the system |
| Proof | Optional | Central: photos, signature, original paperwork |
| Hard problem | Matching speed | Reliable field data and undisputed statements |

**Conclusion:** the system should be judged on dispatch correctness, offline data capture and settlement integrity. Marketplace features would add cost without solving a problem this client has.

Source for the context: `docs/00-tong-quan.md`, `docs/khao-sat/2026-12-quyet-dinh.md`.

## 2. Customer application (brief 4.1)

There is no customer application. Customers phone or message; the dispatcher enters the order.

| Capability | Status | Assessment |
| --- | --- | --- |
| Registration, login, profile | `NOT_APPLICABLE` | Contract customers are master data |
| Address management | `IMPLEMENTED` | Locations and consignees, office-side: `backend/src/main/java/vn/anlogistics/tms/masterdata/application/CreateLocationUseCase.java` |
| Search and geolocation | `PARTIALLY_IMPLEMENTED` | Vietmap adapter exists, off by default; no map pin in the order form (GAP-07) |
| Pickup, drop and multi-stop | `IMPLEMENTED` | Any number of order points; stops are grouped by location: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopPlanner.java:33` |
| Service selection | `NOT_APPLICABLE` | One service: contract trucking |
| Vehicle type | `IMPLEMENTED` | Capacity-based eligibility instead of customer choice |
| Package information, instructions | `IMPLEMENTED` | `ordering.order_items`, notes on points |
| Scheduling | `IMPLEMENTED` | Time windows and recurring orders |
| Instant booking | `NOT_APPLICABLE` | No on-demand service |
| Price estimate | `NOT_IMPLEMENTED` | GAP-03 |
| Promotions, payment methods, refunds | `NOT_APPLICABLE` | Billing by contract |
| Order creation, history, cancellation | `IMPLEMENTED` | Office-side; late cancellation is recorded: `backend/src/main/java/vn/anlogistics/tms/order/application/CancelOrderUseCase.java:77` |
| Order tracking | `NEEDS_VERIFICATION` | Public link `/t/{code}` is coded, never used in production (GAP-13) |
| Support | `NOT_APPLICABLE` | Handled by phone |
| Ratings | `NOT_APPLICABLE` | On-time and failure KPIs serve this purpose |
| Notifications | `PARTIALLY_IMPLEMENTED` | Email coded; Zalo blocked by the client's account (GAP-13) |

**Observation:** the tracking link is the right first step. A portal is worth discussing only if the largest customer asks for it.

## 3. Driver application (brief 4.2)

| Capability | Status | Assessment |
| --- | --- | --- |
| Registration, approval | `NOT_APPLICABLE` | Employees are created by the office |
| Identity and licence checks | `PARTIALLY_IMPLEMENTED` | Licence class and expiry are enforced at assignment; the legal table is unconfirmed (GAP-19) |
| Vehicle registration | `IMPLEMENTED` | Office-side, with document reminders |
| Availability | `IMPLEMENTED` | Leave, shifts and vehicle availability |
| Online/offline status | `NOT_APPLICABLE` | Replaced by shifts |
| Location tracking | `IMPLEMENTED` | Phone samples during a shift, with consent |
| Job discovery and offer timeout | `NOT_APPLICABLE` | Trips are assigned. The equivalent of a timeout is the 15-minute "not seen" work item: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UnseenTripJob.java` |
| Accept and reject | `IMPLEMENTED` | Rejection needs a reason and returns the trip to draft |
| Navigation | `IMPLEMENTED` | Opens the phone's map application |
| Pickup confirmation and execution | `IMPLEMENTED` | State machine on the server and offline on the phone |
| Proof of delivery and photos | `NEEDS_REFACTORING` | Logic is complete, but production storage is wrong (GAP-01) and the camera issue is open (AUD-12) |
| OTP confirmation | `NOT_APPLICABLE` | Signature, recipient name and photos are the agreed proof |
| Delivery failure | `IMPLEMENTED` | Reason and photo are required (BR-06) |
| Cancellation | `IMPLEMENTED` | By the office; conflicts become work items |
| Earnings, wallet, withdrawal | `NOT_APPLICABLE` | Employed drivers. The shift-hours report supports payroll |
| Ratings | `NOT_APPLICABLE` | – |
| Performance | `PARTIALLY_IMPLEMENTED` | Company KPIs exist; no per-driver view was confirmed (GAP-24) |
| Support | `PARTIALLY_IMPLEMENTED` | SOS and hotline exist; nobody is assigned at night (GAP-20) |

**Main weakness:** the app records correctly but does not degrade well. A single failing item stops the queue (GAP-02).

## 4. Merchant and business customers (brief 4.3)

| Capability | Status | Assessment |
| --- | --- | --- |
| Registration and verification | `NOT_APPLICABLE` | Office master data |
| Business profile, contracts | `IMPLEMENTED` | Proof rules, settlement cycle, photo retention |
| Multiple pickup locations | `IMPLEMENTED` | – |
| Customer-specific pricing | `NOT_IMPLEMENTED` | GAP-03 |
| Bulk order creation | `PARTIALLY_IMPLEMENTED` | Recurring orders and "create similar". No file import was found (GAP-25) |
| Scheduled deliveries | `IMPLEMENTED` | `backend/src/main/java/vn/anlogistics/tms/order/application/GenerateRecurringOrdersJob.java` |
| API integration | `NOT_IMPLEMENTED` | No demand recorded (GAP-17) |
| Order management and history | `IMPLEMENTED` | Office-side, Excel export |
| Billing and invoicing | `PARTIALLY_IMPLEMENTED` | Statements yes; amounts and invoices no (GAP-03, GAP-04) |
| Account management | `NOT_APPLICABLE` | No external users |

## 5. Dispatch and order management (brief 4.4)

### 5.1 Trip lifecycle

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> DISPATCHED: dispatch
  DISPATCHED --> DRAFT: recall or driver rejects
  DISPATCHED --> ACCEPTED: driver accepts
  ACCEPTED --> IN_PROGRESS: driver starts
  DRAFT --> IN_PROGRESS: outsourced trip starts
  IN_PROGRESS --> TRANSFERRED: breakdown
  IN_PROGRESS --> COMPLETED
  TRANSFERRED --> COMPLETED
  DRAFT --> CANCELLED
  DISPATCHED --> CANCELLED
  ACCEPTED --> CANCELLED
  IN_PROGRESS --> CANCELLED
```

The transitions are enforced in one place, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/Trip.java`, so an unlisted move is refused with `INVALID_STATE_TRANSITION`.

### 5.2 Capability review

| Capability | Status | Assessment |
| --- | --- | --- |
| Driver discovery, proximity | `NOT_APPLICABLE` | The dispatcher sees all 7 trucks; the eligible list explains each refusal |
| Vehicle compatibility | `IMPLEMENTED` | Peak load along the route, licence class, documents: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java` |
| Driver availability | `IMPLEMENTED` | Leave and overlap produce warnings (BR-09) |
| Automatic assignment | `NOT_IMPLEMENTED` | Not justified at this scale (GAP-14) |
| Manual assignment | `IMPLEMENTED` | Warnings must be acknowledged and are stored |
| Acceptance timeout | `IMPLEMENTED` | Alert instead of automatic reassignment, which suits employed drivers |
| Reassignment | `IMPLEMENTED` | Before acceptance by reassigning, during a trip by transfer |
| Concurrent assignment protection | `NEEDS_REFACTORING` | Complete for order points, incomplete for vehicles and drivers (GAP-10) |
| Location freshness | `IMPLEMENTED` | Stale positions raise a work item: `backend/src/main/java/vn/anlogistics/tms/tracking/application/StalePositionJob.java` |
| Dispatch failure | `IMPLEMENTED` | Checks run again at dispatch |
| Order lifecycle | `IMPLEMENTED` | Order status is derived from its points |
| Cancellation | `PARTIALLY_IMPLEMENTED` | Order cancellation handles goods on board; trip cancellation does not (GAP-11) |
| Completion | `IMPLEMENTED` | – |
| Exceptions | `IMPLEMENTED` | Shortfall, refusal, failure, incident, conflict, stale position |

### 5.3 Does it hold under concurrency?

| Scenario | Outcome | Verdict |
| --- | --- | --- |
| Two people put one order point on two trips | The unique index rejects the second | Safe |
| Two people edit one trip | Row lock and version check; the second gets 409 | Safe |
| Dispatcher recalls while the driver accepts offline | The event becomes a conflict and a work item | Safe |
| A phone sends the same batch twice at once | The trip lock and `eventId` make it idempotent | Safe |
| Two people assign one truck to two trips | Both may succeed without a warning | AUD-13 |
| An order is cancelled while being planned | It may stay on the trip | AUD-14 |

These verdicts come from reading the code; none has a parallel test (AUD-08). With one dispatcher, the last two are unlikely today. They become likely when a second dispatcher starts.

## 6. Pricing and payment (brief 4.5)

| Capability | Status | Assessment |
| --- | --- | --- |
| Base, distance, vehicle, time and stop prices | `NOT_IMPLEMENTED` | GAP-03 |
| Waiting, extra stop, late cancellation | `PARTIALLY_IMPLEMENTED` | Facts are recorded in `execution.billable_facts`; the free-waiting limit and charge rules are not applied (GAP-12) |
| Surcharge and peak price | `NOT_IMPLEMENTED` | Only if contracts contain them (GAP-03) |
| Promotions | `NOT_APPLICABLE` | – |
| Price lock and recalculation | `NOT_IMPLEMENTED` | The versioned statement is a sound base for it (GAP-03) |
| Authorisation, capture, failure, refund | `NOT_APPLICABLE` | No online payment |
| Driver commission | `NOT_APPLICABLE` | – |
| Settlement | `NEEDS_REFACTORING` | Immutable versions; closing controls are missing (GAP-08) |
| Reconciliation | `PARTIALLY_IMPLEMENTED` | Version comparison and customer confirmation exist; no comparison with the accounting system (GAP-04) |

**Financial consistency risks**

1. Late data after closing is dropped quietly (AUD-05).
2. Billing inputs can drift in small steps without approval (AUD-16).
3. Manual pricing outside the system is not versioned or audited (AUD-09).

No race on money was found, because the system stores no money. If pricing is added, amounts must be calculated from the immutable statement version, not from live data.

## 7. Administration and operations (brief 4.6)

| Capability | Status | Evidence or gap |
| --- | --- | --- |
| Dashboard | `IMPLEMENTED` | Dispatch board, fleet map, KPI report |
| Customer, driver, order and dispatch management | `IMPLEMENTED` | `frontend/apps/admin/src/router.tsx` |
| Merchant management | `NOT_APPLICABLE` | Same as customers |
| Pricing configuration | `NOT_IMPLEMENTED` | GAP-03 |
| Service configuration | `NOT_APPLICABLE` | – |
| Vehicle configuration | `IMPLEMENTED` | – |
| Promotions, payments, refunds | `NOT_APPLICABLE` | – |
| Driver settlement | `PARTIALLY_IMPLEMENTED` | Shift-hours report; payroll stays outside (GAP-24) |
| Disputes and claims | `NOT_IMPLEMENTED` | GAP-15 |
| Support tickets | `PARTIALLY_IMPLEMENTED` | Work items cover operations, not customer complaints (GAP-15) |
| Reports | `IMPLEMENTED` | Performance on one year of data is unmeasured |
| Audit log | `IMPLEMENTED` | Append-only, searchable |
| Roles and permissions | `IMPLEMENTED` | Branch scope deferred (GAP-16) |

## 8. Advanced capabilities (brief 4.7)

| Capability | Status | Business value here | Priority |
| --- | --- | --- | --- |
| Multi-stop delivery | `IMPLEMENTED` | High | – |
| Several orders per trip | `IMPLEMENTED` | High; warns above two customers | – |
| Route optimisation | `NOT_IMPLEMENTED` | Low: about 60% of trips are fixed routes (GAP-14) | P3 |
| Geofencing | `IMPLEMENTED` | High: flags arrivals recorded away from the point | – |
| Dynamic pricing | `NOT_APPLICABLE` | None with contracts | – |
| Batch delivery | `IMPLEMENTED` | Covered by several orders per trip | – |
| Scheduled delivery | `IMPLEMENTED` | High: recurring orders | – |
| Fleet management | `PARTIALLY_IMPLEMENTED` | Documents yes; maintenance and fuel no (GAP-23) | P3 |
| Corporate logistics | `IMPLEMENTED` | This is the core business | – |
| SLA management | `PARTIALLY_IMPLEMENTED` | On-time KPI; no per-contract targets (GAP-24) | P3 |
| Proof of delivery | `NEEDS_REFACTORING` | Critical (GAP-01) | P0 |
| Failed delivery, reverse logistics, return to sender | `IMPLEMENTED` | High: three handling options (BR-06) | – |
| Exception handling | `IMPLEMENTED` | High: work items with owners | – |

## 9. Domain strengths to preserve

- Rules have codes that appear in the specification, the code and the tests.
- The phone's record is never overwritten; disagreement becomes visible work.
- Statements copy their data, so later edits cannot change a closed version.
- Warnings and hard blocks are kept separate, which matches how dispatchers work.
