# EP-006 - Planning integrity under parallel work

## Metadata

- ID: EP-006
- Status: REVIEWED
- Created: 2026-12-22
- Updated: 2026-12-24
- Source: import of docs/improvement-plan (ENG-106, ENG-108, ENG-109, ENG-301, ENG-111)
- Base commit: 66db694
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: f0155c2748a1
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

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

Checked in the code by `/verify-plan` on commit 66db694. Java paths are below `backend/src/main/java/vn/anlogistics/tms/`.

| Fact | Evidence | Label |
| --- | --- | --- |
| No test proves the races of assignment or cancellation. Only `CodeGeneratorIT` runs parallel transactions, without control of their order (corrected: EP-006-V18). The deep review reproduced both races in plain SQL. | `backend/src/test/java/vn/anlogistics/tms/shared/application/CodeGeneratorIT.java:46`; `docs/project-audit/16-concurrency-and-consistency-review.md:20-22` | VERIFIED |
| `AssignTripUseCase` locks only its own trip before the overlap check. The spec treats overlap as a warning (BR-09), but the warning must appear. | `dispatch/application/AssignTripUseCase.java:73,91`, `dispatch/infrastructure/TripStore.java:563` | VERIFIED |
| `TripPlanning.select` reads orders without a lock; the cancellation listener finds no task yet. Create, edit and return cargo all go through `select`. | `dispatch/application/TripPlanning.java:62-71`, `dispatch/infrastructure/TripStore.java:781`; callers `CreateTripUseCase.java:85`, `UpdateTripUseCase.java:208`, `ReturnCargo.java:333` | VERIFIED |
| `DispatchTripUseCase.java:81` calls `check.requireAssigned(trip)` and drops the returned warnings. This follows the text of Đ-38 item 4 and of tab 4. | `dispatch/application/DispatchTripUseCase.java:81`, `docs/dinh-chinh-dac-ta.md:1751`, `docs/04-api-su-kien.md:118` | VERIFIED |
| No job compares the modules. `reporting` may read other schemas through views. | No `@Scheduled` in `reporting`; `V202612121000__reporting_create_views.sql:1-5` | VERIFIED |
| Editing a trip already asks only for warning codes that the last assignment did not acknowledge. | `dispatch/application/UpdateTripUseCase.java:222-234` | VERIFIED |
| A transfer creates a draft without truck and driver and checks no resources. | `dispatch/application/TransferTripUseCase.java:109-127` | VERIFIED |
| No `lock_timeout` is set, and a failed lock ends in HTTP 500. | `shared/web/GlobalExceptionHandler.java` (`unexpected`); no hit for `lock_timeout` in `backend/src/main` and `infra` | VERIFIED |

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
- **EP-006-T02:** dispatch; `shared.web` for the answer to a failed lock (corrected: EP-006-V04)
- **EP-006-T03:** order, dispatch
- **EP-006-T04:** dispatch, admin
- **EP-006-T05:** reporting; `infra` for alarm and CI step (corrected: EP-006-V11, V14)

### Database changes

- **EP-006-T05:** New views only, in a new migration. Additive. No grant statement is needed: the default privileges of `V202612010900__shared_create_schemas.sql:40-41` give `select` to `tms_app` and `tms_readonly` (corrected: EP-006-V13).

### API changes

- **EP-006-T03:** Dispatch can answer 409 `INVALID_STATE_TRANSITION` with details per order (code exists): one `errors[]` entry per order, `field = orderIds`, `code = ORDER_CANCELLED`, message with the order code.
- **EP-006-T02:** A lock that cannot be taken gives 503 `SERVICE_UNAVAILABLE` with `Retry-After` (code exists) instead of 500 (corrected: EP-006-V04).
- **EP-006-T04:** Optional field `acknowledgedWarnings` on `POST /api/v1/trips/{id}/dispatch`; 409 `WARNINGS_NOT_ACKNOWLEDGED` with `warnings[]`, as for `/assign`. `/recall` keeps its present body. Outsourced trips have no truck or driver of the company and ignore the field.

### Compatibility

- **EP-006-T01:** Test code only.
- **EP-006-T02:** Same results for users working one after the other.
- **EP-006-T03:** Internal interface grows; no contract change.
- **EP-006-T04:** Additive. An unchanged trip is dispatched without a question.
- **EP-006-T05:** Read-only.

### Transactions, concurrency and failure

- **EP-006-T01:** Unstable tests: run each 20 times once in CI before merging. After T02 and T03 the second transaction waits for a lock, so a latch "second one finished" would never open. The helper must detect the waiting session (corrected: EP-006-V01).
- **EP-006-T02:** Crossed resources of two trips; hash collision (only causes waiting); lock timeout must give a retryable error. The locks are held until the end of the transaction, and the overlap is read after they are taken (READ COMMITTED sees the other commit).
- **EP-006-T03:** Order cancelled between planning and dispatch while the listener is delayed; two trips planned from the same orders: with shared locks both would go on and could block each other in `uq_stop_tasks_active`, in a different point order (deadlock). `for update` lets the second one wait and then answers `ORDER_NOT_ASSIGNABLE` (corrected: EP-006-V03). `OrderCancelledListener` and `ReturnCargo` already lock trips before orders, so the lock order fits.
- **EP-006-T04:** A warning disappears and another one appears between the two calls: the comparison is always made with the present codes, so the new one is asked. The comparison runs after the resource locks of T02.
- **EP-006-T05:** Long run time on large tables: limit to the last 60 days and set a statement timeout. The limit does not apply to unfinished orders, because the oldest ones are the lost ones (corrected: EP-006-V10). A job that fails must not look like "0 found".

### Security

- **EP-006-T04:** Same permission; the acknowledgement is audited.
- **EP-006-T05:** Views contain no names or phone numbers; the log contains IDs only. The job is `@SystemOnly` with ShedLock.

## 7. Implementation Tasks

### EP-006-T01 · Concurrency test helper; assignment and cancellation races

- Status: REVIEW_REQUIRED
- Source: [ENG-106](../../improvement-plan/03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races) · Dispatch, order · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/test/java/vn/anlogistics/tms/IntegrationTestBase.java`, `backend/src/test/java/vn/anlogistics/tms/TripScenario.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripAssignmentIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`, `backend/src/test/java/vn/anlogistics/tms/ConcurrentTransactions.java` (new), `docs/09-quy-chuan-phat-trien.md`
- Description: Important races are unproven, and locks could be removed without any test failing.
- Implementation: Helper `ConcurrentTransactions` for `*IT` classes: two threads with explicit transactions, latches for a fixed order, short `lock_timeout`, a time limit, no `sleep`. Write `T-05` (two trips, same truck and overlapping time) and `T-06` (cancel the order while the trip is planned), each first as a test that documents the present result, marked with the task that will change it.
  - Each thread opens a transaction with `TransactionTemplate`, sets the actor in `SecurityContextHolder` (pattern: `AuditLogIT.java:106-109`, with a user from `login`), calls the use case, which joins the transaction, and holds the commit until the test releases it (corrected: EP-006-V01).
  - The helper offers "wait until the second transaction has finished **or** waits for a lock", read from `pg_stat_activity` / `pg_blocking_pids` with Awaitility. The same test then runs before and after T02 and T03.
  - `T-06` has two orders of events. (a) The order is cancelled, and its listener runs, after `select` and before the commit of the planning: today the violation. (b) The planning commits first: correct today, stays as a permanent test (corrected: EP-006-V02).
- Tests: TC-106-I1, TC-106-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-006-T01-AC1: 20 consecutive CI runs of the new tests give the same result
  - [x] EP-006-T01-AC2: The helper is described in `docs/09-quy-chuan-phat-trien.md` with one example

### EP-006-T02 · Lock truck, trailer and driver while assigning

- Status: ACCEPTED
- Source: [ENG-108](../../improvement-plan/03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) · Dispatch · size S · gate G1
- Priority: P2
- Depends on: EP-006-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UpdateTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/web/GlobalExceptionHandler.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripAssignmentIT.java`, `docs/04-api-su-kien.md`
- Description: Two parallel assignments can both miss the overlap, so one truck gets two trips.
- Implementation: Add `TripStore.lockResources(companyId, ids)` with `pg_advisory_xact_lock` on a hash of company and resource, called with sorted IDs, after the trip lock and before `AssignmentCheck`. Use it in assign, edit and dispatch. Lock order everywhere: trip, then orders by ID, then resources by ID.
  - Not in transfer: the new trip has no truck, trailer or driver, and nothing is checked there; the later assignment takes the locks (corrected: EP-006-V05).
  - Lock the new truck, trailer and driver of the request in `assign`, the stored ones in edit and dispatch. In edit take the locks in `recheck`, after `addOrders`.
  - Same SQL as `StatementStore.lockCompany` (`hashtextextended`), with its own key prefix `dispatch:resource:`.
  - `lockResources` first sets `lock_timeout` to 5 s for this transaction (`set_config(…, true)`). `GlobalExceptionHandler` answers 503 `SERVICE_UNAVAILABLE` for SQLState `55P03` and `40P01`, found in the cause chain, as `execution/application/TemporaryFailure.java` does: which Spring exception `55P03` becomes is NEEDS_VERIFICATION (corrected: EP-006-V04).
- Tests: TC-108-I1, TC-108-I2, TC-108-I3 (section 8)
- Acceptance criteria:
  - [x] EP-006-T02-AC1: Of two parallel overlapping assignments, exactly one succeeds without a warning
  - [x] EP-006-T02-AC2: A lock that is not free within the time limit gives 503 with `Retry-After`, and nothing is written (added: EP-006-V04)

### EP-006-T03 · Lock orders while planning and check them again at dispatch

- Status: ACCEPTED
- Source: [ENG-109](../../improvement-plan/03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) · Order, dispatch · size M · gate G1
- Priority: P2
- Depends on: EP-006-T01, EP-006-T02
- Files: `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/OrderFacade.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripDispatchIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripEditingIT.java`, `docs/01-kien-truc.md`, `docs/04-api-su-kien.md`
- Description: An order cancelled during planning can stay on the trip, and the driver collects cancelled goods.
- Implementation: New operation in `OrderApi`, `lockForPlanning(companyId, orderIds)`: `select … for update` in ID order (corrected: EP-006-V03; the source said `for share`) inside the caller's transaction (`Propagation.MANDATORY`), returning the present status. Use it in create, edit and return cargo. At dispatch check every pending task's order again and answer 409 with the order codes if one is cancelled.
  - One call at the start of `TripPlanning.select`, before `dispatchViews`, covers create, edit and return cargo. A cancelled order then gives the existing 422 `ORDER_NOT_ASSIGNABLE`.
  - Dispatch calls `lockForPlanning` for the orders of the pending tasks, for own and for outsourced trips, after the trip lock and before `lockResources`.
  - The same `lock_timeout` as in T02.
- Tests: TC-109-I1, TC-109-I2, TC-109-I3 (section 8)
- Acceptance criteria:
  - [x] EP-006-T03-AC1: The query "CANCELLED orders with an active task" returns 0 after all race tests
  - [x] EP-006-T03-AC2: Of two trips planned in parallel from the same orders, one is created and the other gets 422 `ORDER_NOT_ASSIGNABLE`, without a deadlock (added: EP-006-V03)

### EP-006-T04 · Ask for new warnings again at dispatch

- Status: ACCEPTED
- Source: [ENG-301](../../improvement-plan/03-engineering-backlog.md#eng-301--ask-for-new-warnings-again-at-dispatch) · Dispatch · size S · gate G1
- Priority: P2
- Depends on: EP-006-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UpdateTripUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/web/TripController.java`, `frontend/apps/admin/src/features/dispatch/TripDrawer.tsx`, `frontend/apps/admin/src/features/dispatch/dispatch.test.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/TripDispatchIT.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `docs/dinh-chinh-dac-ta.md`
- Description: A warning that appears after the assignment, such as a new leave day, is never shown.
- Implementation: Compare the present warning codes with `TripStore.acknowledgedWarnings` of the last assignment. If there are new codes and the request does not contain them, answer 409 `WARNINGS_NOT_ACKNOWLEDGED`. Store the acknowledged codes with the `DISPATCHED` entry. Reuse the dialog of the assignment.
  - Rule of the project owner, 2026-12-24: dispatch asks for BR-09 warnings that nobody acknowledged; it does not block. This changes Đ-38 item 4 and the row `/dispatch` of tab 4: update BR-09 in tab 2 and tab 4, and add a new Đ-xx (corrected: EP-006-V06).
  - Move the comparison out of `UpdateTripUseCase.recheck` into `AssignmentCheck` and use it in both places; do not write a second one (corrected: EP-006-V07).
  - `TripStore.acknowledgedWarnings` reads only the last `ASSIGNED` row. It must return the union of the last `ASSIGNED` row and all later `DISPATCHED` rows. Otherwise a warning acknowledged at dispatch is asked again after a recall or an edit. Old `DISPATCHED` rows hold an empty list, so reading only the newest row would be wrong (corrected: EP-006-V07).
  - `TripDrawer`: the button of the warning panel calls `save.mutate`, whichever call failed (`TripDrawer.tsx:151,202`). After a refused dispatch it must send the dispatch again with the codes, not save the trip. An old error of one call must not hide the other. The recall request must not carry the new field, because unknown fields are refused (corrected: EP-006-V08).
- Tests: TC-301-U1, TC-301-U2, TC-301-I1, TC-301-I2 (section 8)
- Acceptance criteria:
  - [x] EP-006-T04-AC1: No trip is dispatched with a warning that nobody acknowledged
  - [x] EP-006-T04-AC2: A code acknowledged at dispatch is not asked again after a recall or an edit, while truck and driver stay the same (added: EP-006-V07)

### EP-006-T05 · Nightly consistency check

- Status: REVIEW_REQUIRED
- Source: [ENG-111](../../improvement-plan/03-engineering-backlog.md#eng-111--nightly-consistency-check) · Operations, all modules · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/reporting/application`, `backend/src/main/java/vn/anlogistics/tms/reporting/infrastructure`, `backend/src/main/resources/db/migration` (new file), `backend/src/test/java/vn/anlogistics/tms/reporting/ReportingViewsIT.java`, `infra/terraform/modules/tms-env/alarms.tf`, `infra/ci/e2e-stack.sh`, `.github/workflows/pr.yml`, `docs/03-co-so-du-lieu.md`, `docs/08-ha-tang-van-hanh.md`
- Description: Delayed or lost updates between modules stay invisible until someone complains.
- Implementation: Read-only views `reporting.v_check_*` and one job at night (after the business-day cutoff) with five checks: pending tasks on completed or cancelled trips; cancelled orders with an active task; unfinished orders on no open trip, not waiting and without an open work item; trips whose km differs between dispatch, execution and an open statement; open trips that share a truck or driver at the same time. Ignore rows younger than 15 minutes. Write the number per check to a metric and the IDs to the log. Exact meaning of the checks:
  - **Pending tasks:** `stop_tasks.status = 'PENDING'` on a trip that is `COMPLETED` or `CANCELLED`.
  - **Cancelled orders:** "active" means `PENDING`. A late cancellation keeps its finished pickup (BR-04), so the condition of `uq_stop_tasks_active` would report every one of them (corrected: EP-006-V09).
  - **Unfinished orders:** not final, not a split parent, no `PENDING` task on an open trip, not matching the condition of `OrderStore.findWaiting`, no work item with this `order_id` that is not `CLOSED`. No 60-day limit. A test compares the view with `findWaiting`, so that the two conditions stay equal (corrected: EP-006-V10).
  - **Km:** per completed trip, three values: `odometer_end_km - odometer_start_km` in `dispatch` (skipped when one is missing), `TOTAL_KM` in `execution.billable_facts`, `TOTAL_KM` in `settlement.trip_snapshots.facts_data`. Not `statement_lines`, which add up all trips of an order. Trips with a line in a period that is not `OPEN` are left out (corrected: EP-006-V12). Until ENG-110 (EP-013) this check can find real cases of DR-09.
  - **Shared truck, trailer or driver:** pairs of trips with the same condition as `TripStore.busyResources`, reported only when neither trip has an acknowledged `SCHEDULE_OVERLAP` since its last `ASSIGNED` row. BR-09 allows an acknowledged overlap (corrected: EP-006-V09).
  - The views return the time of the last change and contain no age filter; the job applies the 15 minutes. The CI step can then read the views without the filter (corrected: EP-006-V11).
  - Job: `@Scheduled(cron = "0 30 4 * * *", zone = "Asia/Ho_Chi_Minh")`, ShedLock, `@SystemOnly`. Gauge `tms.consistency.violations` with tag `check`, registered at start (pattern: `EventRepublisher`). Counter `tms.consistency.runs` after a complete run, with an alarm like `cleanup_stale` for `prod` only (corrected: EP-006-V14).
  - CI step after Playwright (new command of `e2e-stack.sh`): wait until the outbox is empty, then fail when a view returns a row (corrected: EP-006-V11).
- Tests: TC-111-I1, TC-111-I2, TC-111-I3, TC-111-C1, TC-111-C2 (section 8)
- Acceptance criteria:
  - [x] EP-006-T05-AC1: All five counts are 0 on the data left behind by the end-to-end suite
  - [ ] EP-006-T05-AC2: The metrics are visible, and an alarm exists for a count above 0

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-106-I1` `T-05` shows two open trips with the same truck before ENG-108 | integration | EP-006-T01 | CI |
| `TC-106-I2` `T-06` in both orders of events: (a) cancelled during planning shows a cancelled order with a pending task before ENG-109; (b) cancelled after planning is already correct (corrected: EP-006-V02) | integration | EP-006-T01 | CI |
| `TC-108-I1` `T-05`: the second assignment gets `WARNINGS_NOT_ACKNOWLEDGED` | integration | EP-006-T02 | CI |
| `TC-108-I2` Crossed case (trip 1 with truck A and driver B, trip 2 with the reverse) ends without a deadlock | integration | EP-006-T02 | CI |
| `TC-108-I3` A resource lock held longer than the time limit gives 503 with `Retry-After`; the trip is unchanged (added) | integration | EP-006-T02 | CI |
| `TC-109-I1` `T-06` in both orders: no active task belongs to a cancelled order once listeners finish | integration | EP-006-T03 | CI |
| `TC-109-I2` Dispatch with a cancelled order gives 409 and names it | integration | EP-006-T03 | CI |
| `TC-109-I3` Two trips planned in parallel from the same two orders, given in opposite order: one trip, one 422, no deadlock (added) | integration | EP-006-T03 | CI |
| `TC-301-U1` New code, known code, no code | unit | EP-006-T04 | here |
| `TC-301-U2` Admin: after a refused dispatch, "acknowledge" sends the dispatch with the codes and no `PUT`; recall sends no new field (added) | unit | EP-006-T04 | here |
| `TC-301-I1` `BR09`: leave added after the assignment gives one warning; the second call with the code succeeds | integration | EP-006-T04 | CI |
| `TC-301-I2` `BR09`: a code acknowledged at dispatch is not asked again after recall and dispatch, nor after an edit; an unchanged trip needs no question (added) | integration | EP-006-T04 | CI |
| `TC-111-I1` One prepared violation per check is found; clean data gives 0 for all five | integration | EP-006-T05 | CI |
| `TC-111-I2` A violation younger than 15 minutes is ignored | integration | EP-006-T05 | CI |
| `TC-111-I3` Not reported: late cancellation with a finished pickup, acknowledged overlap, waiting order, split parent. Reported: a lost order older than 60 days (added) | integration | EP-006-T05 | CI |
| `TC-111-C1` The five views are empty after the end-to-end flows, without the age filter (added) | CI step | EP-006-T05 | CI |
| `TC-111-C2` `terraform-check.sh`: one alarm per check above 0, one for missing runs (added) | infra | EP-006-T05 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED | The design may not fit | Done on 2026-12-24, commit 66db694 |
| The locks do not slow down normal planning with one dispatcher | ASSUMED | Longer answer times; measured by the load test ENG-601 | Load report |
| Dispatch asks for BR-09 warnings that nobody acknowledged | VERIFIED | T04 would contradict Đ-38 | Project owner, answered in the chat on 2026-12-24 |
| Acknowledgement is per code, not per truck, driver or other trip (Đ-27) | ASSUMED | A second overlap of the same trip is not asked again; the dispatcher of the other trip is asked | – |
| Real metrics and alarms can be seen only on AWS, which is blocked (P03) | NEEDS_VERIFICATION | EP-006-T05-AC2 stays open | Project owner, EP-009 |

## 10. Implementation Progress

- Branch: `feat/ENG-106-planning-integrity`
- Changed files: see the implementation report
- Blockers: -
- Next action: the owner decides on EP-006-T01-AC1: 20 runs of `PlanningRaceIT` in CI, or another proof. EP-006-R05 (three rows in the errata index) can be corrected with `/impl-plan EP-006`. EP-006-T05-AC2 waits for AWS (P03, V14); after that `/review-plan EP-006`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-24 | EP-006-T01 | `PlanningRaceIT` before T02 and T03 (Failsafe in a JDK 25 container on the WSL Docker) | PASS | `Tests run: 3, Failures: 0, Errors: 0`; T-05 and T-06 (a) show the violation, T-06 (b) is correct |
| 2026-12-24 | EP-006-T02 | `PlanningRaceIT,TripAssignmentIT,TripEditingIT` (same way) | PASS | `Tests run: 27, Failures: 0, Errors: 0` |
| 2026-12-24 | EP-006-T03 | all `*IT` below `dispatch` (same way) | PASS | `Tests run: 60, Failures: 0, Errors: 0` |
| 2026-12-24 | EP-006-T01 | `PlanningRaceIT`, every test 20 times (same way) | PASS | `Tests run: 160, Failures: 0, Errors: 0`; the 20 runs in CI are still open |
| 2026-12-24 | EP-006-T03 | `./mvnw -o verify -DskipITs` | PASS | `Tests run: 1096, Failures: 0, Errors: 0`, BUILD SUCCESS |
| 2026-12-24 | EP-006-T04 | `TripDispatchIT`, `EndpointPermissionIT`, `OpenApiExportIT` and the trip `*IT` (same way) | PASS | `Tests run: 977, Failures: 0, Errors: 0` |
| 2026-12-24 | EP-006-T04 | `npx vitest run src/features/dispatch/dispatch.test.tsx` | PASS | 17 passed; with the old `TripDrawer` 1 failed |
| 2026-12-24 | EP-006-T05 | `ConsistencyCheckJobTest` and the architecture tests | PASS | part of `Tests run: 1101` below |
| 2026-12-24 | EP-006-T05 | `ConsistencyViewsIT,ReportingViewsIT` (Failsafe in a JDK 25 container on the WSL Docker) | FAIL | `Tests run: 27, Failures: 0, Errors: 1`; the sample of the late cancellation created the same order point twice |
| 2026-12-24 | EP-006-T05 | `ConsistencyViewsIT,ReportingViewsIT` (Failsafe in a JDK 25 container on the WSL Docker) | PASS | sample corrected; run as part of the shard below: 12 and 15 run, 0 failures, 0 errors |
| 2026-12-24 | EP-006-T05 | `terraform fmt -check`, `terraform test` in `modules/tms-env` (Terraform 1.17.2, mock providers) | PASS | `26 passed, 0 failed` |
| 2026-12-24 | EP-006-T05 | `bash infra/ci/e2e-stack.sh check` after Playwright in the CI job `e2e` (TC-111-C1) | CI_PENDING | shellcheck and actionlint: no finding; on the data of `ops/seed/seed.sql` all five views are empty |
| 2026-12-24 | EP-006-T01 | `PlanningRaceIT` in CI, 20 runs | CI_PENDING | – |
| 2026-12-24 | EP-006-T04 | Playwright flows in the CI job `e2e` | CI_PENDING | – |
| 2026-12-24 | EP-006-T05 | `./mvnw -o verify -DskipITs` (all tasks) | PASS | `Tests run: 1101, Failures: 0, Errors: 0`, BUILD SUCCESS |
| 2026-12-24 | EP-006-T05 | `pnpm verify` (all tasks) | PASS | exit 0; admin 114, driver 242, domain 9, ui 4, api-client 3 passed |
| 2026-12-24 | EP-006-T05 | All `*IT`, in the two shards of `pr.yml` (same way) | PASS | `Tests run: 159` and `Tests run: 1101`, 0 failures, 0 errors; `api/openapi.yaml` unchanged |
| 2026-12-24 | EP-006-T05 | `bash infra/ci/e2e-stack.sh check` after Playwright in the CI job `e2e` (TC-111-C1) | PASS | five views empty after 21 flows; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51484239811), commit 13b5c26 |
| 2026-12-24 | EP-006-T04 | Playwright flows in the CI job `e2e` | PASS | `21 passed`; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51484239811) |
| 2026-12-24 | EP-006-T05 | `./mvnw -B verify` in CI, both shards, and all other jobs of pull request 117 | PASS | 159 and 1101 `*IT`, 0 failures; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51484239811), second attempt: in the first the job `containers` could not download Maven |
| 2026-12-24 | EP-006-T03 | `PlanningRaceIT` with the two transfer tests for R01 (Failsafe in a JDK 25 container on the WSL Docker) | FAIL | `Tests run: 10, Failures: 2`; before the correction, shows R01 |
| 2026-12-24 | EP-006-T03 | `PlanningRaceIT` with the two transfer tests for R01 (Failsafe in a JDK 25 container on the WSL Docker) | PASS | run again after the correction, with `TripTransferIT`, `TripDispatchIT`, `TripEditingIT`, `LateCancelIT`: `Tests run: 40, Failures: 0, Errors: 0` |
| 2026-12-24 | EP-006-T03 | `npx vitest run` in `frontend/packages/ui` (R02) | PASS | 5 passed; with the old `FieldErrorsAlert` 1 failed, "two children with the same key" |
| 2026-12-24 | EP-006-T03 | `./mvnw -o verify -DskipITs` and `pnpm verify`, after R01 and R02 | PASS | `Tests run: 1101, Failures: 0, Errors: 0`, BUILD SUCCESS; exit 0, ui 5 passed |
| 2026-12-24 | EP-006-T03 | All CI jobs of pull request 117 on the commit with R01 and R02 | CI_PENDING | – |
| 2026-12-24 | EP-006-T03 | All CI jobs of pull request 117 on the commit with R01 and R02 | PASS | `PlanningRaceIT` 10 run; 161 and 1101 `*IT`, 0 failures; five views empty after the flows; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51601116979), commit 6da4320 |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-006-V01 | MAJOR | CLOSED | T01: latches alone hang once the locks exist; the helper must see a waiting session. Condition: the same tests run in EP-006-T01 and again after EP-006-T02 and EP-006-T03 |
| EP-006-V02 | MAJOR | CLOSED | T01: only one of the two orders of T-06 shows the violation today. Condition: TC-106-I2 in EP-006-T01 |
| EP-006-V03 | MAJOR | CLOSED | T03: shared locks leave a deadlock between two trips planned from the same orders. Condition: TC-109-I3 in EP-006-T03 |
| EP-006-V04 | MAJOR | CLOSED | T02: no lock timeout exists, and a failed lock gives 500. Condition: TC-108-I3 in EP-006-T02 |
| EP-006-V05 | MINOR | CLOSED | T02: transfer assigns no resources, so it needs no lock |
| EP-006-V06 | MAJOR | CLOSED | T04 changes Đ-38 item 4; project owner 2026-12-24: ask for acknowledgement. Condition: tabs 2 and 4 and a new Đ-xx in EP-006-T04 |
| EP-006-V07 | MAJOR | CLOSED | T04: an acknowledgement stored at dispatch is never read again, and the comparison would exist twice. Condition: TC-301-I2 in EP-006-T04 |
| EP-006-V08 | MAJOR | CLOSED | T04: the warning button of the drawer saves the trip instead of dispatching. Condition: TC-301-U2 in EP-006-T04 |
| EP-006-V09 | MAJOR | CLOSED | T05: late cancellations and acknowledged overlaps would raise an alarm every night. Condition: TC-111-I3 in EP-006-T05 |
| EP-006-V10 | MAJOR | CLOSED | T05: the 60-day limit hides the oldest lost orders, and "waiting" was not defined. Condition: TC-111-I3 in EP-006-T05 |
| EP-006-V11 | MAJOR | CLOSED | T05: AC1 would always pass, because end-to-end data is younger than 15 minutes, and no step ran the check. Condition: TC-111-C1 in EP-006-T05 |
| EP-006-V12 | MAJOR | CLOSED | T05: statement lines add up the km of several trips and cannot be compared per trip. Condition: TC-111-I1 in EP-006-T05 |
| EP-006-V13 | MINOR | CLOSED | T05: the cited migration has no grants; default privileges are enough |
| EP-006-V14 | MAJOR | OPEN | T05: AC2 needs AWS, which is blocked (P03); alarm, Terraform file and a sign of missing runs were not planned. Condition: TC-111-C2 in EP-006-T05, and proof on staging before EP-006-T05 is accepted |
| EP-006-V15 | MINOR | CLOSED | T02, T03 and T04 change the same files; dependencies and missing files added |
| EP-006-V16 | INFO | OPEN | T04: acknowledgement is per code (Đ-27), not per resource |
| EP-006-V17 | MINOR | CLOSED | The code of EP-005 was not on `master`; merged with PR 116 (`1ba5812`), same content as the verified commit |
| EP-006-V18 | MINOR | CLOSED | Section 3: `CodeGeneratorIT` already uses parallel transactions |
| EP-006-R01 | MINOR | CLOSED | T03: an order cancelled while its trip is being transferred stays `PENDING` on the new trip. Dispatch refuses it and the nightly check reports it. Corrected: the transfer locks the orders and refuses (Đ-65) |
| EP-006-R02 | MINOR | CLOSED | T03: `FieldErrorsAlert` builds the same React key for two cancelled orders |
| EP-006-R03 | INFO | OPEN | T05: with several app instances an old count above 0 would stay on the instance that did not run the next check |
| EP-006-R04 | INFO | OPEN | The pull request adds about 1900 lines, far above the limit of 400 |
| EP-006-R05 | MINOR | OPEN | T03, T04: the index table of `docs/dinh-chinh-dac-ta.md` has no rows for Đ-63, Đ-64 and Đ-65 |
| EP-006-R06 | INFO | OPEN | T03: a transfer does not notice a single cancelled point of an order that is not cancelled (rearranged pickup, EP-005); NEEDS_VERIFICATION |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [x] CI is green: [run of commit 6da4320](https://github.com/anhduc3820/an-logistics/actions/runs/51601116979)
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: -
