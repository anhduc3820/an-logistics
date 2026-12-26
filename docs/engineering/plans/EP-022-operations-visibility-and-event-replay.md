# EP-022 - Visible integrations, event replay and separate migrations

## Metadata

- ID: EP-022
- Status: IN_PROGRESS
- Created: 2026-12-22
- Updated: 2026-12-25
- Source: import of docs/improvement-plan (ENG-505, ENG-506, ENG-507)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: b2c079e36907
- Implementation: IN_PROGRESS
- Review: NOT_REVIEWED

## 1. Objective

Administrators see which integration really works, failed events can be processed again, and a migration can fail without stopping the running application.

Out of scope: backup outside the account.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Show the state of integrations to administrators | [ENG-505](../../improvement-plan/03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators): IMP-013, AUD-06 |
| BRQ2 | Replay events that used up their retries | [ENG-506](../../improvement-plan/03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries): IMP-028, AUD-18, GAP-21 |
| BRQ3 | Run migrations in a separate job | [ENG-507](../../improvement-plan/03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job): IMP-030, AUD-20, TD-07 |

## 3. Existing Implementation

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| The settings page shows business settings only. | ENG-505; `application.yaml:70-100` | VERIFIED |
| `EventRepublisher` counts exhausted events in the metric `tms.events.exhausted`. | ENG-506; `EventRepublisher.java` | VERIFIED |
| `application-aws.yaml` gives Flyway the owner account; `render-env.sh:82` writes the password for the app container. | ENG-507; `application-aws.yaml:8-9`, `render-env.sh:82-83` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | An administrator cannot see that push or email is switched off. |
| BRQ2 | After ten attempts an event stays failed for ever. Only SQL can help. |
| BRQ3 | The running app holds the password of the database owner. |

## 5. Proposed Solution

A page with the state of integrations, a controlled replay of exhausted events, and an own step for migrations during deployment.

- **Needs these plans first:** EP-001 (EP-001-T04); EP-009 (EP-009-T02)
- **Why these tasks belong together:** Three tools for daily operation that are needed before go-live. They are technically independent.

## 6. Technical Design

### Architecture

- **EP-022-T01:** notification (owner of the endpoint), admin (corrected: EP-022-V01)
- **EP-022-T02:** shared or audit (web), admin optional
- **EP-022-T03:** infrastructure, configuration

### Database changes

- **EP-022-T03:** Same files, different place of execution.

### API changes

- **EP-022-T01:** `GET /api/v1/integrations`, permission `settings.manage`.
- **EP-022-T02:** `GET /api/v1/system/failed-events` and `POST /api/v1/system/failed-events/{id}/replay`, permission `settings.manage`.

### Compatibility

- **EP-022-T01:** Additive.
- **EP-022-T02:** Additive.
- **EP-022-T03:** Local development and CI keep running migrations in the app.

### Transactions, concurrency and failure

- **EP-022-T01:** Take the state from the configuration (`Environment`); `notification` reads times only from its own tables (corrected: EP-022-V01).
- **EP-022-T02:** The event fails again; replayed twice; class of the event no longer exists: clear error, other events go on.
- **EP-022-T03:** Failed migration: the old version keeps running. `R__` files and repeated start.

### Security

- **EP-022-T01:** No keys, addresses or error texts from providers.
- **EP-022-T02:** Event content can hold business data: never return it. Replay is audited.
- **EP-022-T03:** The owner password is in the file of the job only.

## 7. Implementation Tasks

### EP-022-T01 · Show the state of integrations to administrators

- Status: REVIEW_REQUIRED
- Source: [ENG-505](../../improvement-plan/03-engineering-backlog.md#eng-505--show-the-state-of-integrations-to-administrators) · Platform · size S · gate G3
- Priority: P2
- Depends on: EP-001-T04
- Files: `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `frontend/apps/admin/src/features/platform/vi.ts`, `infra/bin/smoke.sh`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `backend/src/main/java/vn/anlogistics/tms/notification/application`, `backend/src/main/java/vn/anlogistics/tms/notification/web`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Description: An administrator cannot see that push or email is switched off.
- Implementation: Read endpoint with name, state (`OFF`, `ON`) and time of the last success and last error, taken from existing counters or tables where they exist. Card on the settings page. Print the states in the smoke test. The endpoint belongs to `notification`; times for push and email from its tables, empty for the others (corrected: EP-022-V01).
- Tests: TC-505-U1, TC-505-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-022-T01-AC1: An administrator sees within the application that push is off

### EP-022-T02 · Replay events that used up their retries

- Status: REVIEW_REQUIRED
- Source: [ENG-506](../../improvement-plan/03-engineering-backlog.md#eng-506--replay-events-that-used-up-their-retries) · Platform · size M · gate G3
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java`, `backend/src/test/java/vn/anlogistics/tms/shared/EventOutboxIT.java`, `docs/runbooks/deploy.md`, `docs/04-api-su-kien.md`, `backend/src/main/java/vn/anlogistics/tms/shared/web`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`
- Description: After ten attempts an event stays failed for ever. Only SQL can help.
- Implementation: List operation: listener, event type, number of attempts, age; without content. Replay operation for one publication ID: puts it back into the retry path and writes an audit entry. Check in the library how a single failed publication is resubmitted (`FailedEventPublications` with a filter by ID). Set the batch size to at least the number of `FAILED` rows and filter by identifier without a limit of attempts (corrected: EP-022-V02). One replay is one attempt; use cases in `shared.application` (corrected: EP-022-V04).
- Tests: TC-506-U1, TC-506-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-022-T02-AC1: The runbook describes the whole procedure without a database console

### EP-022-T03 · Run migrations in a separate job

- Status: PENDING
- Source: [ENG-507](../../improvement-plan/03-engineering-backlog.md#eng-507--run-migrations-in-a-separate-job) · Infrastructure · size M · gate G3
- Priority: P2
- Depends on: EP-009-T02
- Files: `infra/compose.yaml`, `infra/bin/deploy.sh`, `infra/bin/render-env.sh`, `backend/src/main/resources/application-aws.yaml`, `infra/tests/deploy.test.sh`, `infra/tests/compose.test.sh`, `docs/runbooks/deploy.md`
- Description: The running app holds the password of the database owner.
- Implementation: Service `migrate` in the compose file: same image, own settings file, runs once and ends. `deploy.sh` runs it before the app starts and stops on failure. The app starts with Flyway off and compares the schema version, read-only.
- Tests: TC-507-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-022-T03-AC1: The environment of the app container has no owner password

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-505-U1` Mapping of configuration to state; no secret in the answer | unit | EP-022-T01 | here |
| `TC-505-I1` Permission matrix | integration | EP-022-T01 | CI |
| `TC-506-U1` Filter by ID and attempts | unit | EP-022-T02 | here |
| `TC-506-I1` Listener fails until the cause is removed, then the replay succeeds; replay twice has one effect; other roles get 403; the wanted event is the newest of more than 100 failed ones | integration | EP-022-T02 | CI |
| `TC-507-I1` Failed migration in the script test; the app refuses to start on a schema that is too old | integration | EP-022-T03 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |

## 10. Implementation Progress

- Branch: `feat/ENG-506-event-replay`
- Changed files: see `docs/engineering/reports/EP-022-implementation.md`
- Blockers: EP-022-T03 waits for the staging environment (EP-009-T02)
- Next action: When the CI of the pull request is green, run `/review-plan EP-022` for T01 and T02. T03 starts only after EP-009-T02

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-25 | EP-022-T02 | `it.sh` in WSL: `-Dit.test=EventOutboxIT,OpenApiExportIT failsafe:integration-test` | PASS | 11 tests, 0 failures; real PostGIS; the wanted event is the newest of 102 failed |
| 2026-12-25 | EP-022-T02 | `mvnw test -Dtest=FailedEventUseCasesTest,…` | PASS | rc 0 |
| 2026-12-25 | EP-022-T01 | `vitest run src/features/platform` | PASS | 4 tests |
| 2026-12-25 | EP-022-T01 | `bash infra/tests/smoke.test.sh` and shellcheck in WSL | PASS | all checks ok |
| 2026-12-25 | EP-022-T01 | `mvnw -o -B verify -DskipITs`, `pnpm verify` | PASS | 1176 unit tests; admin 132, driver 293 |
| 2026-12-25 | EP-022-T01 | `EndpointPermissionIT`, Playwright | CI_PENDING | permission matrix of the three endpoints |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-022-V01 | MAJOR | FIXED | T01: `settings` cannot reach the times of last success and error; the endpoint moves to `notification` |
| EP-022-V02 | MAJOR | FIXED | T02: a replay with only a filter by ID can miss the event, because the library reads one batch of the oldest first |
| EP-022-V03 | MAJOR | OPEN | T03 waits for the staging environment (EP-009-T02). Condition: not started before |
| EP-022-V04 | MINOR | CLOSED | T02: a replay gives one attempt, not ten new ones; place of the use cases and texts defined |
| EP-022-V05 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
