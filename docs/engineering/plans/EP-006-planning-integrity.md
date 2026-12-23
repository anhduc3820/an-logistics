# EP-006 - Planning integrity under parallel work

## Metadata

- ID: EP-006
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-106, ENG-108, ENG-109, ENG-301, ENG-111)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Two dispatchers, or a dispatcher and an order clerk, working at the same moment cannot assign a truck twice or plan a cancelled order. Contradictions that still occur are found the same night.

Out of scope: races in settlement (ENG-107) and work items for each contradiction (ENG-112).

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Concurrency test helper; assignment and cancellation races | [ENG-106](../../improvement-plan/03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races): IMP-017, AUD-08, AUD-13, AUD-14, TD-06, T-05, T-06 |
| BRQ2 | Lock truck, trailer and driver while assigning | [ENG-108](../../improvement-plan/03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning): IMP-022, AUD-13, GAP-10, T-05 |
| BRQ3 | Lock orders while planning and check them again at dispatch | [ENG-109](../../improvement-plan/03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch): IMP-024, AUD-14, T-06 |
| BRQ4 | Ask for new warnings again at dispatch | [ENG-301](../../improvement-plan/03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch): IMP-023, GAP-10 |
| BRQ5 | Nightly consistency check | [ENG-111](../../improvement-plan/03-engineering-backlog.md#eng-111--nightly-consistency-check): DR-01, DR-04, DR-09, AUD-13, AUD-14 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| No test uses two parallel transactions. The deep review reproduced both races in plain SQL. | ENG-106 | OBSERVED |
| `AssignTripUseCase` locks only its own trip before the overlap check. The spec treats overlap as a warning (BR-09), but the warning must appear. | ENG-108 | OBSERVED |
| `TripPlanning.select` reads orders without a lock; the cancellation listener finds no task yet. | ENG-109 | OBSERVED |
| `DispatchTripUseCase.java:81` calls `check.requireAssigned(trip)` and drops the returned warnings. | ENG-301 | OBSERVED |
| No job compares the modules. `reporting` may read other schemas through views. | ENG-111 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Important races are unproven, and locks could be removed without any test failing. |
| BRQ2 | Two parallel assignments can both miss the overlap, so one truck gets two trips. |
| BRQ3 | An order cancelled during planning can stay on the trip, and the driver collects cancelled goods. |
| BRQ4 | A warning that appears after the assignment, such as a new leave day, is never shown. |
| BRQ5 | Delayed or lost updates between modules stay invisible until someone complains. |

## 5. Proposed Solution

First tests that show the races, then locks in the order trip, orders by ID, resources by ID. New warnings are asked again at dispatch. A nightly read-only check watches the rules.

- **Needs these plans first:** none
- **Why these tasks belong together:** They share assignment and dispatch code and the same test helper. The nightly check proves the same rules on real data.

## 6. Technical Design

### Architecture

- **EP-006-T01:** tests only
- **EP-006-T02:** dispatch
- **EP-006-T03:** order, dispatch
- **EP-006-T04:** dispatch, admin
- **EP-006-T05:** reporting

### Database changes

- **EP-006-T05:** New views only, with the grants used in `V202612121000__reporting_create_views.sql`. Additive.

### API changes

- **EP-006-T03:** Dispatch can answer 409 `INVALID_STATE_TRANSITION` with details per order (code exists).
- **EP-006-T04:** Optional field `acknowledgedWarnings` on `POST /api/v1/trips/{id}/dispatch`.

### Compatibility

- **EP-006-T01:** Test code only.
- **EP-006-T02:** Same results for users working one after the other.
- **EP-006-T03:** Internal interface grows; no contract change.
- **EP-006-T04:** Additive. An unchanged trip is dispatched without a question.
- **EP-006-T05:** Read-only.

### Transactions, concurrency and failure

- **EP-006-T01:** Unstable tests: run each 20 times once in CI before merging.
- **EP-006-T02:** Crossed resources of two trips; hash collision (only causes waiting); lock timeout must give a retryable error.
- **EP-006-T03:** Order cancelled between planning and dispatch while the listener is delayed; two trips planned from the same orders.
- **EP-006-T04:** A warning disappears and another one appears between the two calls.
- **EP-006-T05:** Long run time on large tables: limit to the last 60 days and set a statement timeout.

### Security

- **EP-006-T04:** Same permission; the acknowledgement is audited.
- **EP-006-T05:** Views contain no names or phone numbers; the log contains IDs only. The job is `@SystemOnly` with ShedLock.

## 7. Implementation Tasks

### EP-006-T01 · Concurrency test helper; assignment and cancellation races

- Status: PENDING
- Source: [ENG-106](../../improvement-plan/03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) · Dispatch, order · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/test/java/vn/anlogistics/tms/IntegrationTestBase.java`, `backend/src/test/java/vn/anlogistics/tms/TripScenario.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripAssignmentIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`
- Description: Important races are unproven, and locks could be removed without any test failing.
- Implementation: Helper `ConcurrentTransactions` for `*IT` classes: two threads with explicit transactions, latches for a fixed order, short `lock_timeout`, a time limit, no `sleep`. Write `T-05` (two trips, same truck and overlapping time) and `T-06` (cancel the order while the trip is planned), each first as a test that documents the present result, marked with the task that will change it.
- Tests: TC-106-I1, TC-106-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-006-T01-AC1: 20 consecutive CI runs of the new tests give the same result
  - [ ] EP-006-T01-AC2: The helper is described in `docs/09-quy-chuan-phat-trien.md` with one example

### EP-006-T02 · Lock truck, trailer and driver while assigning

- Status: PENDING
- Source: [ENG-108](../../improvement-plan/03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) · Dispatch · size S · gate G1
- Priority: P2
- Depends on: EP-006-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UpdateTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TransferTripUseCase.java`
- Description: Two parallel assignments can both miss the overlap, so one truck gets two trips.
- Implementation: Add `TripStore.lockResources(companyId, ids)` with `pg_advisory_xact_lock` on a hash of company and resource, called with sorted IDs, after the trip lock and before `AssignmentCheck`. Use it in assign, edit, dispatch and transfer. Lock order everywhere: trip, then orders by ID, then resources by ID.
- Tests: TC-108-I1, TC-108-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-006-T02-AC1: Of two parallel overlapping assignments, exactly one succeeds without a warning

### EP-006-T03 · Lock orders while planning and check them again at dispatch

- Status: PENDING
- Source: [ENG-109](../../improvement-plan/03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) · Order, dispatch · size M · gate G1
- Priority: P2
- Depends on: EP-006-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderFacade.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripDispatchIT.java`
- Description: An order cancelled during planning can stay on the trip, and the driver collects cancelled goods.
- Implementation: New operation in `OrderApi`, `lockForPlanning(companyId, orderIds)`: `select … for share` in ID order inside the caller's transaction (`Propagation.MANDATORY`), returning the present status. Use it in create, edit and return cargo. At dispatch check every pending task's order again and answer 409 with the order codes if one is cancelled.
- Tests: TC-109-I1, TC-109-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-006-T03-AC1: The query "CANCELLED orders with an active task" returns 0 after all race tests

### EP-006-T04 · Ask for new warnings again at dispatch

- Status: PENDING
- Source: [ENG-301](../../improvement-plan/03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) · Dispatch · size S · gate G1
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `frontend/apps/admin/src/features/dispatch/TripDrawer.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripDispatchIT.java`
- Description: A warning that appears after the assignment, such as a new leave day, is never shown.
- Implementation: Compare the present warning codes with `TripStore.acknowledgedWarnings` of the last assignment. If there are new codes and the request does not contain them, answer 409 `WARNINGS_NOT_ACKNOWLEDGED`. Store the acknowledged codes with the `DISPATCHED` entry. Reuse the dialog of the assignment.
- Tests: TC-301-U1, TC-301-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-006-T04-AC1: No trip is dispatched with a warning that nobody acknowledged

### EP-006-T05 · Nightly consistency check

- Status: PENDING
- Source: [ENG-111](../../improvement-plan/03-engineering-backlog.md#eng-111--nightly-consistency-check) · Operations, all modules · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/reporting/application`, `backend/src/main/java/vn/anlogistics/tms/reporting/infrastructure`, `backend/src/test/java/vn/anlogistics/tms/reporting/ReportingViewsIT.java`, `docs/03-co-so-du-lieu.md`, `docs/08-ha-tang-van-hanh.md`
- Description: Delayed or lost updates between modules stay invisible until someone complains.
- Implementation: Read-only views `reporting.v_check_*` and one job at night (after the business-day cutoff) with five checks: pending tasks on completed or cancelled trips; cancelled orders with an active task; unfinished orders on no open trip, not waiting and without an open work item; trips whose km differs between dispatch, execution and an open statement; open trips that share a truck or driver at the same time. Ignore rows younger than 15 minutes. Write the number per check to a metric and the IDs to the log.
- Tests: TC-111-I1, TC-111-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-006-T05-AC1: All five counts are 0 on the data left behind by the end-to-end suite
  - [ ] EP-006-T05-AC2: The metrics are visible, and an alarm exists for a count above 0

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-106-I1` `T-05` shows two open trips with the same truck before ENG-108 | integration | EP-006-T01 | CI |
| `TC-106-I2` `T-06` shows a cancelled order with a pending task before ENG-109, in both orders of events | integration | EP-006-T01 | CI |
| `TC-108-I1` `T-05`: the second assignment gets `WARNINGS_NOT_ACKNOWLEDGED` | integration | EP-006-T02 | CI |
| `TC-108-I2` Crossed case (trip 1 with truck A and driver B, trip 2 with the reverse) ends without a deadlock | integration | EP-006-T02 | CI |
| `TC-109-I1` `T-06` in both orders: no active task belongs to a cancelled order once listeners finish | integration | EP-006-T03 | CI |
| `TC-109-I2` Dispatch with a cancelled order gives 409 and names it | integration | EP-006-T03 | CI |
| `TC-301-U1` New code, known code, no code | unit | EP-006-T04 | here |
| `TC-301-I1` `BR09`: leave added after the assignment gives one warning; the second call with the code succeeds | integration | EP-006-T04 | CI |
| `TC-111-I1` One prepared violation per check is found; clean data gives 0 for all five | integration | EP-006-T05 | CI |
| `TC-111-I2` A violation younger than 15 minutes is ignored | integration | EP-006-T05 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| The locks do not slow down normal planning with one dispatcher | ASSUMED | Longer answer times; measured by the load test ENG-601 | Load report |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-006`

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
