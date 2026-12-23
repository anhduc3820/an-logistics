# 08 · Testing and Quality Audit

No test was run for this audit. Counts are **verified by search**; pass results are **documented by the project** and not re-checked.

## 1. What exists

| Layer | Amount | Tools |
| --- | --- | --- |
| Backend unit test classes | 143 | JUnit, jqwik |
| Backend integration test classes | 68 | Testcontainers with PostGIS and Redis |
| Annotated backend test methods | 939 | – |
| Frontend unit test files | 48 | Vitest, Testing Library |
| End-to-end specifications | 15 | Playwright on a full stack in CI |
| Architecture rules | Module boundaries, use-case markers | Modulith, ArchUnit |
| Infrastructure tests | Terraform with mocks, container and script tests | `infra/tests/` |
| Load test | k6 scenario and `explain.sql` | `ops/perf/`, no results found |

## 2. Strengths

- **Business rules are traceable.** Every rule from BR-01 to BR-33 has at least two backend tests with its code in the name.
- **Permissions are tested systematically**, by endpoint and by role (`backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`).
- **Integration tests use a real database**, so constraints and triggers are exercised.
- **End-to-end tests run on every PR** and cover order, dispatch, driver, offline, breakdown, outsourcing and settlement flows.
- **The API contract is protected** against drift and breaking changes.

## 3. What the tests do not show

Coverage percentages would look good here and still miss the following.

| # | Missing scenario | Why it matters | Finding |
| --- | --- | --- | --- |
| T-01 | Application started with the generated server settings and a file uploaded | It would have caught the storage defect | AUD-01 |
| T-02 | One event in a batch throws unexpectedly | Shows whether the others survive | AUD-03 |
| T-03 | Server answers 400 or 500 repeatedly to the phone | Shows whether the queue recovers | AUD-03 |
| T-04 | A photo can never be uploaded | Same | AUD-03 |
| T-05 | Two parallel assignments of one vehicle | Overlap warning | AUD-13 |
| T-06 | Order cancelled while it is planned | Cancelled goods on a trip | AUD-14 |
| T-07 | Correction approved while the period closes | Statement and trip data must agree | AUD-05 |
| T-08 | The same event batch sent twice in parallel | The protection was read, not proven | AUD-08 |
| T-09 | Session expires, another driver logs in | Attribution of queued events | AUD-04 |
| T-10 | API used while the password must be changed | The rule is not enforced | AUD-07 |
| T-11 | Restore of a real backup | RPO and RTO | AUD-02 |
| T-12 | Year-size data and expected load | Memory limits and slow queries | AUD-02 |
| T-13 | Real phones: camera, push, background, storage cleaning | Browser engines differ | AUD-02, AUD-12 |
| T-14 | Deployment with a database migration, then rollback | Compatibility of the previous version | AUD-02 |
| T-15 | Slow or unavailable S3 | Connection use | AUD-17 |

**Why the pipeline missed AUD-01:** the end-to-end stack starts the app with the `local` profile and its own variables (`infra/ci/e2e-stack.sh:81-91`). The container smoke test uses the `aws` profile but checks only health, Redis and Actuator (`infra/tests/app-smoke.test.sh:38-75`). Each test is reasonable; the combination that runs in production is not tested.

## 4. Quality of the existing tests

| Area | Assessment |
| --- | --- |
| Domain rules | Good; property tests for the state machine |
| Listeners and idempotency | Good; outbox retry limits are tested |
| Concurrency | Weak: code generation, Casbin, ShedLock and SSE only |
| Driver sync | Good for order, conflict, 426 and network loss; nothing for permanent failures (`frontend/apps/driver/src/sync/syncEngine.test.ts`) |
| Admin screens | Thin compared with their size; end-to-end tests cover the main paths |
| Driver camera | Runs with a simulated camera, and is retried because of blank pictures |
| Security | Permission matrix is strong; no automated test of the login lock as an abuse vector |

## 5. Static quality

| Check | State |
| --- | --- |
| Java format, module rules, null annotations | Enforced |
| Coverage gate for backend `domain/` | At least 90% of lines |
| Coverage gate for frontend | None found ([AUD-27](07-security-and-reliability-audit.md#aud-27)) |
| Secret, code and vulnerability scans | gitleaks, Semgrep and Trivy in CI |
| PR size | Often far above the 400-line convention, which weakens review |

## 6. Minimum tests before production

**Must pass (go-live gate)**

1. T-01, as an automated test and as a post-deployment check.
2. T-02, T-03, T-04 and T-09.
3. T-05 to T-08, on real PostgreSQL.
4. T-10, including the driver app's own screen.
5. T-11, with date, duration and data age recorded.
6. T-13, on every phone model the seven drivers use.
7. One complete business cycle on staging: order, trip, delivery with photos, statement, close, export.

**Should pass:** T-12 and T-14.

**Can follow:** T-15, more admin component tests, accessibility checks.

## 7. How to write the concurrency tests

Avoid sleeps and chance. Open two transactions explicitly, stop the first at a known point with a latch, start the second, and assert that it waits or fails. For lock tests, set a short `lock_timeout` and expect the specific error. This gives the same result on every run and shows clearly which protection was removed when it fails.
