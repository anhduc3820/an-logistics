# 04 · Testing Strategy

## 1. Aim

The project already has broad tests: every rule from BR-01 to BR-33, every endpoint for every role, and 15 end-to-end specifications ([audit 08](../project-audit/08-testing-and-quality-audit.md)). This plan does not aim at a higher percentage. It adds proof where the audit found none: **failure, parallel work, real configuration and real devices**.

The backlog defines 192 test cases: 88 unit, 78 integration, 26 end-to-end or manual. Their full text is in [03](03-engineering-backlog.md); IDs have the form `TC-<task>-<U|I|E><number>`.

## 2. Levels

| Level | Use it for | Tools in the project | Where it runs |
| --- | --- | --- | --- |
| Unit | Rules, state machines, calculations, sync decisions | JUnit, jqwik, Vitest | Everywhere: `./mvnw verify -DskipITs`, `pnpm verify` |
| Integration (`*IT`) | SQL, constraints, locks, events, permissions | Testcontainers with PostGIS and Redis | CI; locally only with Docker |
| Architecture | Module boundaries, markers | Modulith, ArchUnit | With the unit tests |
| Script and container | Deployment, generated settings, proxy | `infra/tests/*.test.sh` | CI |
| End-to-end | Main flows through both apps | Playwright, `infra/ci/e2e-stack.sh` | CI; staging for ENG-005 |
| Load and recovery | Capacity, restore | k6, `ops/perf`, `ops/restore-check` | Staging |
| Manual on devices | Camera, push, battery, storage | Table with results | Real phones |

Put a test on the lowest level that can show the error. A race cannot be shown with mocks: use the real database.

## 3. Critical scenarios

These 15 scenarios from the audit are mandatory. The task is not done while its scenario has no automated test or recorded drill.

| Scenario | What happens | Task | Test cases |
| --- | --- | --- | --- |
| T-01 | App started with the generated server settings, and a file uploaded | [ENG-002](03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) | TC-002-I1…I2 |
| T-02 | One event in a batch throws unexpectedly | [ENG-010](03-engineering-backlog.md#eng-010--server-isolate-failures-per-driver-event) | TC-010-U1, TC-010-I1…I2 |
| T-03 | Server answers 400 or 500 repeatedly | [ENG-009](03-engineering-backlog.md#eng-009--driver-app-isolate-a-refused-event) | TC-009-U1…U3, TC-009-E1 |
| T-04 | A photo can never be uploaded | [ENG-105](03-engineering-backlog.md#eng-105--handle-photos-that-can-never-be-uploaded) | TC-105-U1…U3, TC-105-E1 |
| T-05 | Two parallel assignments of one truck | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races), [ENG-108](03-engineering-backlog.md#eng-108--lock-truck-trailer-and-driver-while-assigning) | TC-106-I1…I2; TC-108-I1…I2 |
| T-06 | Order cancelled while it is planned | [ENG-106](03-engineering-backlog.md#eng-106--concurrency-test-helper-assignment-and-cancellation-races), [ENG-109](03-engineering-backlog.md#eng-109--lock-orders-while-planning-and-check-them-again-at-dispatch) | TC-106-I1…I2; TC-109-I1…I2 |
| T-07 | Correction approved while the period closes | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) | TC-107-I1…I2 |
| T-08 | The same batch twice in parallel | [ENG-107](03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) | TC-107-I1…I2 |
| T-09 | Session ends, another driver logs in | [ENG-101](03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) | TC-101-U1…U3, TC-101-E1 |
| T-10 | API used while the password must be changed | [ENG-501](03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) | TC-501-U1, TC-501-I1, TC-501-E1 |
| T-11 | Restore of a real backup | [ENG-007](03-engineering-backlog.md#eng-007--restore-drill-on-staging) | TC-007-I1 |
| T-12 | One year of data and expected load | [ENG-601](03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) | TC-601-I1 |
| T-13 | Real phones | [ENG-207](03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) | TC-207-E1 |
| T-14 | Deployment with a migration, then rollback | [ENG-006](03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) | TC-006-I1 |
| T-15 | Slow or unavailable S3 | [ENG-602](03-engineering-backlog.md#eng-602--time-limits-for-storage-calls-and-an-explicit-connection-pool) | TC-602-U1, TC-602-I1 |

## 4. Tests of parallel work

Use the helper from ENG-106. The pattern:

1. Transaction A does its reads and stops at a latch.
2. Transaction B starts and does its work, or waits for a lock.
3. A continues and commits. Then B continues.
4. Check the final state in the database, after all listeners have finished.

Rules:

- No `sleep`. Set a short `lock_timeout` for the waiting side, and a time limit for the whole test.
- Test both orders of events.
- Run a new test 20 times in CI once before the merge.
- Show once in the PR that the test fails without the lock or index.
- Lock order in the code: trip, then orders by ID, then resources by ID. One crossed test proves that there is no deadlock.

## 5. Rules that must always hold

Check these after each flow test, and every night with ENG-111.

| Rule | Source |
| --- | --- |
| No `PENDING` task on a `COMPLETED` or `CANCELLED` trip | DR-01 |
| No active task for a `CANCELLED` order | AUD-14 |
| Every unfinished order is on an open trip, waiting for planning, or has an open work item | DR-01, DR-04 |
| Km is equal in `dispatch`, `execution` and the open statement | DR-09 |
| No two open trips share a truck or driver at the same time without acknowledgement | AUD-13 |
| Every event recorded on a phone is on the server, waiting, or handed over; none is deleted without an answer | AUD-03, AUD-04 |
| A closed version never changes its checksum | BR-24 |

The third rule and the event rule suit jqwik properties: random sequences of plan, skip, fail, cancel and transfer, and random answers of the server.

## 6. What each kind of change needs

| Change | Minimum |
| --- | --- |
| Business rule | One passing and one violating unit test with the BR code in the name; one integration test for the main path |
| New endpoint | Row in `EndpointPermissionIT` for 5 roles; other company gives 404; invalid body gives 422 |
| New or changed event | Same event twice has one effect; events in the wrong order; old stored event can still be read |
| Migration | `MigrationIT`; the previous version works on the new schema for changed tables |
| Change of the phone's local database | Upgrade with a full queue from the previous version |
| Sync protocol | Old app with new server and new app with old server, as far as the release order allows |
| Correction of a defect | A test that fails before the correction; paste its failing output into the PR |
| Script | Success, missing setting, failure in the middle |

## 7. Test data

- Use `TripScenario`, `ReportingSamples` and `StatementSamples` for backend tests, and `ops/seed` for the full stack. Do not copy production data.
- Samples from the GPS provider contain no real plates or positions.
- Use an injected `Clock`. Test times around 04:00 and around the end of a month in Vietnam time.

## 8. Environments and limits

The development machine has no Docker. Run unit tests and `pnpm verify` before each push, then open a PR into `master` early, because integration tests run only there. The changed `api/openapi.yaml` is printed by the CI step and must be committed. For a single SQL question, a temporary PostGIS container in WSL has worked.

Do not repeat a failing test until it passes. An unstable test is a defect: correct it, or remove it from the required set with a task and an owner. The repeated camera step in `frontend/e2e/driver-trip-execution.spec.ts` disappears with ENG-206.

## 9. Tests before each gate

| Gate | Needed in addition to a green CI |
| --- | --- |
| G0 | T-01 in CI |
| G1 | T-02 to T-06, T-09 to T-15; all end-to-end flows on staging; night rehearsal of SOS |
| G2 | T-07, T-08; closing with each kind of finding; distance comparison for one week |
| G3 | One full real period compared line by line; second restore drill, with production settings |
