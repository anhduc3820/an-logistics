# EP-006 - Review

## Round 1 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 13b5c26

Reviewed: `git diff 66db694 13b5c26` (pull request 117). The review ran in the session that wrote the code, so it is not independent.

Not part of the review, changes of others in the working tree: the plans EP-002, EP-003, EP-004, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

### Findings

**EP-006-R01 · MINOR · OPEN** – An order that is cancelled while its trip is being transferred stays on the new trip (T03).
- Place: `dispatch/application/TransferTripUseCase.java`, `handle`: it creates new tasks without `lockForPlanning`. `dispatch/application/TripOrderChanges.java`, `apply`: `openTripsOfOrder` is read before the trip lock, so the new trip is not in the list.
- Reproduce: hold the commit of a transfer, cancel the order, wait until the listener waits for the trip lock, commit the transfer. Done with a temporary integration test outside the repository: the task of the cancelled order is `PENDING` on the new trip.
- Business impact: small. In the same test the dispatch of the new trip was refused with `ORDER_CANCELLED` and the order code, and `v_check_cancelled_orders` reported it. The dispatcher must remove the order by hand.
- Technical impact: the gap is older than this plan. The plan names create, edit and return cargo, not transfer, and finding V05 looked only at trucks and drivers.
- Correction: in the transfer, lock the orders of the moved tasks after the trip lock. Do not move the tasks of a cancelled order; decide what happens to them, because goods may be on board. Add the case to `PlanningRaceIT`.

**EP-006-R02 · MINOR · OPEN** – Two cancelled orders give two list entries with the same React key (T03).
- Place: `FieldErrorsAlert` in `frontend/packages/ui`, key `field-code`. Dispatch answers with one `orderIds` / `ORDER_CANCELLED` entry per order.
- Reproduce: dispatch a trip with two orders that were just cancelled. Found by reading, not run.
- Impact: React warns, and a later update of the list can show a wrong or repeated line. The first display is correct.
- Correction: add the index or the message to the key.

**EP-006-R03 · INFO · OPEN** – `ConsistencyCheckJob` keeps the counts in memory. With several instances only one runs the check each night. An instance that found violations earlier would keep sending its old count, and the alarm would stay on. Today there is one instance. Solve it before scaling out.

**EP-006-R04 · INFO · OPEN** – The pull request adds about 1900 lines. More than half of the code is tests, and the commits can be read one by one.

### Checked without a finding

- Lock order: assign, edit and dispatch take trip, orders, resources in this order. The resource locks come before the first read of the schedule. Create locks only orders.
- Lock failure: 5 s limit, 503 with `Retry-After`, nothing written (test through the real API).
- Acknowledgement: dispatch and edit share one comparison. A new assignment makes older acknowledgements invalid. The drawer sends the refused call again, not the other one.
- Views: conditions equal `findWaiting` and `busyResources`; a test compares the first one over 144 combinations. Km: `BillableFactsCalculator` uses the odometer when both values exist, so correct trips give no row.
- Job: a failed check gives `NaN`, which the CloudWatch registry does not send, and the run is not counted. The log holds only IDs.
- Database: views only; the previous version runs on the new schema. API: one optional request field; permission unchanged; all roles tested.
- Tests: the first run of the race tests showed both violations on the old code. No test was weakened.
- Verification findings V01 to V04 and V06 to V12: the conditions are met by tests that passed in CI. Closed.

### Conditions and what is not proven

- EP-006-T01-AC1 asks for 20 runs in CI. There are 20 repetitions on the development machine and the CI runs of pull request 117. T01 stays REVIEW_REQUIRED.
- EP-006-T05-AC2 and V14: metrics and alarms were never seen on AWS (P03). `staging` is off at 04:30 and must stay on for one night. T05 stays REVIEW_REQUIRED.
- The suites were not run again for this review; the CI run is from the reviewed commit.

## Round 2 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 6da4320

Reviewed: `git diff 13b5c26 6da4320` (corrections of R01 and R02) and the code it relies on. The review ran in the session that wrote the corrections, so it is not independent.

Not part of the review, changes of others in the working tree: the same five files as in round 1.

### Earlier findings

- **R01 · CLOSED.** `TransferTripUseCase.java:106-107` locks the orders of the moved tasks after the trip lock and before the first write. If the cancellation commits first, the transfer is refused and nothing is written. If the transfer locks first, the cancellation waits, and its listener starts after both commits and finds the new trip. Both orders of events are tested in `PlanningRaceIT` (`BR26_…`). The lock order trip, orders is kept. The answer is the one of dispatch, and the reason dialog of the drawer shows it with the order codes.
- **R02 · CLOSED.** The key contains the index. The test compares both lines and expects no React warning.
- **R03, R04 · INFO · OPEN.** Unchanged.

### New findings

**EP-006-R05 · MINOR · OPEN** – The index table of the errata log ends at Đ-62 (T03, T04).
- Place: `docs/dinh-chinh-dac-ta.md:58`. The entries Đ-64 and Đ-65 of this plan have no row. Đ-63 of EP-005 has none either.
- Reproduce: search the file for lines that start with `| Đ-6`.
- Business impact: none. Technical impact: the table is the place that says which tabs an entry changes; a reader of the table misses three decisions.
- Correction: add three rows with subject, tabs and status.

**EP-006-R06 · INFO · OPEN · NEEDS_VERIFICATION** – A transfer checks whether the order is cancelled, not whether the single point is.
- Place: `dispatch/application/TripPlanning.java:94-104`; `RearrangedPickupListener.java`, `on`: the task of the point is read before the trip lock.
- Scenario, found by reading, not run: the last delivery of an order ends on trip A. Its rearranged pickup is on trip B, which has just started, but the order module still has the point as `PLANNED` and cancels it. If trip B is transferred between the read and the lock of the listener, the task stays `PENDING` on the new trip. The order is not cancelled, so neither the transfer, the dispatch nor `v_check_cancelled_orders` notices it.
- Impact: a pickup without a delivery on a draft trip, only if three actions meet within moments. The code is older than this plan (EP-005), and the plan does not ask for this case.
- Correction, if wanted: read the task again after the trip lock, in a plan of its own.

### Evidence from CI

[Run of commit 6da4320](https://github.com/anhduc3820/an-logistics/actions/runs/51601116979), first attempt: all jobs passed. `PlanningRaceIT`: 10 run, 0 failures. All `*IT`: 161 and 1101 run, 0 failures. In the job `e2e` the five views were empty after the flows.

### Conditions and what is not proven

- EP-006-T01-AC1: the 20 runs in CI are still missing; T01 stays REVIEW_REQUIRED. The 20 repetitions ran on the development machine, before the two transfer tests existed.
- EP-006-T05-AC2 and V14 (MAJOR, open since the verification): no code correction is missing; the proof needs AWS (P03). It does not change the decision, but it stops the acceptance. T05 stays REVIEW_REQUIRED.
- No test repeats a transfer after the refusal (Đ-65, item 2). By reading: the listener cancels the tasks, and `TripTransferPlanner` moves only `PENDING` ones.
- No suite was run again for this review.
