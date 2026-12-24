# EP-006 - Implementation

Paths: `dispatch`, `order`, `shared` are below `backend/src/main/java/vn/anlogistics/tms`.

The integration tests of this plan ran on this machine: Failsafe in a throwaway JDK 25 container on the Docker Engine in WSL, with the classes compiled on Windows. CI remains the reference.

## Batch 1 · 2026-12-24 · T01, T02, T03 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-006-T01 | New `ConcurrentTransactions`, `PlanningRaceIT`; tab 9 | `PlanningRaceIT` before T02 and T03: 3 run, 0 failures. It showed one truck on two trips and a cancelled order with a pending task |
| EP-006-T02 | `TripStore.lockResources`, `AssignmentCheck`, `AssignTripUseCase`, `GlobalExceptionHandler`, new `shared/LockTimeout`; tab 4 | `PlanningRaceIT,TripAssignmentIT,TripEditingIT`: 27 run, 0 failures |
| EP-006-T03 | `OrderApi.lockForPlanning`, `OrderFacade`, `OrderStore.lockAll`, `TripPlanning`, `DispatchTripUseCase`, `TripPlanningTest`; tabs 1, 4 | All `*IT` below `dispatch`: 60 run, 0 failures. `PlanningRaceIT` with every test repeated 20 times: 160 run, 0 failures |

Full suite: `./mvnw -o verify -DskipITs`: 1096 run, 0 failures, BUILD SUCCESS.

Deviations from the plan:

- T01: the races are in the new `PlanningRaceIT`, not in `TripAssignmentIT` and `TripEditingIT`, because they share the setup. `IntegrationTestBase` and `TripScenario` needed no change.
- T01: the tests that documented the violation were changed into the tests of T02 and T03, as planned. Their first result is in section 11 of the plan.
- T02: edit and dispatch take the locks inside `AssignmentCheck.requireAssigned`, which both call, instead of in each use case.
- T02: the lock of the trip row itself keeps no time limit. The limit is set when the orders or resources are locked.
- T02: TC-108-I2 proves the lock order with a third session: a transaction that waits for the smaller ID must not hold the larger one.
- T03: return cargo locks its order through `TripPlanning.select`; no separate call.

Open issues: AC1 of T01 asks for 20 runs in CI; the 20 repetitions ran here.

Next task: EP-006-T04

## Batch 2 · 2026-12-24 · T04, T05 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-006-T04 | `AssignmentCheck.requireAcknowledged`, `DispatchTripUseCase`, `UpdateTripUseCase`, `TripStore.acknowledgedWarnings`, `TripController`; admin `TripDrawer.tsx`; `api/openapi.yaml`, `schema.d.ts`; tabs 2, 4, Đ-64 | `AssignmentCheckTest`; trip `*IT`, `EndpointPermissionIT`, `OpenApiExportIT`: 977 run, 0 failures. `dispatch.test.tsx`: 17 passed, 1 failed with the old drawer |
| EP-006-T05 | New `V202612241000__reporting_create_check_views.sql`, `ConsistencyCheck`, `ConsistencyQueries`, `ConsistencyCheckJob`; `alarms.tf`, `e2e-stack.sh`, `pr.yml`; tabs 1, 3, 8 | `ConsistencyCheckJobTest`; `ConsistencyViewsIT`: 12 run, 0 failures. Terraform: 26 passed, 0 failed |

Full suites: `./mvnw -o verify -DskipITs`: 1101 run, 0 failures, BUILD SUCCESS. `pnpm verify`: exit 0. All `*IT` in the two shards of `pr.yml`: 159 and 1101 run, 0 failures.

Run time of the views with 22 501 simulated trips (`seed-year.sql`): lost orders 390 ms, each other view below 30 ms.

Deviations from the plan:

- T04: `putOnLeave` moved from `TripAssignmentIT` to `TripScenario`, because two test classes need it.
- T05: the views and their tests were written together, not test first. The first run failed because of the test data, not because of a view.
- T05: the tests are in the new `ConsistencyViewsIT`, not in `ReportingViewsIT`.
- T05: a check that fails sets its gauge to `NaN`, and the run is not counted. The other checks still run.

Open issues:

- CI only: AC1 of T01 (20 runs), the Playwright flows with the changed drawer, and AC1 of T05 (views empty after the flows).
- AC2 of T05 needs AWS (P03, finding V14). `staging` is off from 19:00 to 07:00, so the job at 04:30 does not run there. For the proof, `staging` must stay on over one night.
- The gauge lives in memory. After a restart it has no value until the next night, and an alarm that was raised goes back to OK. The IDs stay in the log.
- `seed-year.sql` creates no settlement copies, so `v_check_trip_km` reports every simulated trip. This matters only where that seed is loaded, for example before a load test.

Next task: none; `/review-plan EP-006`

## Batch 3 · 2026-12-24 · findings R01, R02 (T03) · commits "ENG-109" and "ENG-106" of this date

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-006-R01 | `TransferTripUseCase`: calls `TripPlanning.requireActiveOrders` after the trip lock and before the first write; tabs 1, 4, Đ-65 | `PlanningRaceIT`: 10 run, 2 failures before the correction; then 40 run, 0 failures, with `TripTransferIT`, `TripDispatchIT`, `TripEditingIT`, `LateCancelIT` |
| EP-006-R02 | `FieldErrorsAlert.tsx`: the key contains the index | `ui.test.tsx`: 1 failed before the correction, then 5 passed |

Full suites: `./mvnw -o verify -DskipITs`: 1101 run, 0 failures, BUILD SUCCESS. `pnpm verify`: exit 0.

Decision: the owner approved on 2026-12-24 that a transfer is refused like a dispatch. The dispatcher can repeat it: the cancellation removes all pending tasks of the order, also when goods are on board.

Deviations from the plan: transfer now locks orders, which T03 did not name. It still locks no truck or driver (V05).

Open issues: the remaining `*IT` run in CI.

Next task: none; `/review-plan EP-006`
