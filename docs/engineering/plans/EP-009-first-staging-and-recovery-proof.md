# EP-009 - First staging environment, recovery and load proof

## Metadata

- ID: EP-009
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-005, ENG-006, ENG-007, ENG-601)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

The system runs once on real infrastructure. Deployment, rollback, alarms, restore and expected load are proven with dates and numbers.

Out of scope: production, and corrections that follow from the measurements.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | First staging environment and deployment | [ENG-005](../../improvement-plan/03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment): IMP-003, AUD-02, GAP-13 |
| BRQ2 | Alarm delivery and rollback rehearsal | [ENG-006](../../improvement-plan/03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal): IMP-003, AUD-02, T-14 |
| BRQ3 | Restore drill on staging | [ENG-007](../../improvement-plan/03-engineering-backlog.md#eng-007--restore-drill-on-staging): IMP-004, AUD-02, T-11 |
| BRQ4 | Load test and query plans with one year of data | [ENG-601](../../improvement-plan/03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data): IMP-005, AUD-02, T-12 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| Terraform, scripts and `docs/runbooks/aws-first-apply.md` exist and are tested only with mock providers. | ENG-005 | OBSERVED |
| Alarms are defined in Terraform; `infra/bin/deploy.sh` keeps the previous version. | ENG-006 | OBSERVED |
| `ops/restore-check/restore-check.sh` and `docs/runbooks/restore.md` exist. | ENG-007 | OBSERVED |
| `ops/perf/k6/tms-load.js`, `ops/perf/explain.sql` and `ops/seed/seed-year.sql` exist but were never run on a real stack. | ENG-601 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Nothing has ever run on AWS. |
| BRQ2 | Alarms and rollback exist on paper only. |
| BRQ3 | Recovery has never been tried with a real backup. |
| BRQ4 | Capacity of the small server and slow queries are unknown. |

## 5. Proposed Solution

The owner prepares the AWS account and applies the infrastructure according to the runbook. Then come deployment, rehearsals and load test on this environment.

- **Needs these plans first:** EP-001 (EP-001-T01, EP-001-T02)
- **Why these tasks belong together:** All need the same environment and are drills with a written result.

## 6. Technical Design

### Architecture

- **EP-009-T01:** infrastructure
- **EP-009-T02:** operations
- **EP-009-T03:** operations
- **EP-009-T04:** operations

### Database changes

- **EP-009-T01:** All existing migrations run for the first time on the real server image.
- **EP-009-T02:** One additive test migration, or the next real additive one. Prove that the old version still starts on the new schema.

### API changes

None.

### Compatibility

- **EP-009-T01:** New environment.
- **EP-009-T02:** This task proves the rule that a migration must work with the previous version.
- **EP-009-T03:** Operates on a copy.
- **EP-009-T04:** Staging only; clean up with `seed-year-clean.sql`.

### Transactions, concurrency and failure

- **EP-009-T01:** Partial apply; certificate or DNS delay; image architecture mismatch (ARM).
- **EP-009-T02:** The old version refuses the newer schema (check the Flyway setting for unknown future migrations).
- **EP-009-T03:** Missing WAL segment, wrong encryption key, disk too small.
- **EP-009-T04:** Backup runs during the test; disk nearly full.

### Security

- **EP-009-T01:** Secrets only in the parameter store. Budget alarm active before the first apply.
- **EP-009-T02:** Alarm messages must not contain personal data.
- **EP-009-T03:** The restored copy holds personal data once production is live: same access rules, delete it after the drill.
- **EP-009-T04:** Synthetic data only.

## 7. Implementation Tasks

### EP-009-T01 · First staging environment and deployment

- Status: BLOCKED
- Source: [ENG-005](../../improvement-plan/03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) · Infrastructure · size L · gate G1
- Priority: P0
- Depends on: EP-001-T01, EP-001-T02
- Blocked by: DEC-01, see section 9
- Files: `infra/terraform/envs/staging`, `docs/runbooks/aws-first-apply.md`, `docs/runbooks/deploy.md`
- Description: Nothing has ever run on AWS.
- Implementation: The owner follows the runbook; the engineer corrects it wherever it differs from reality, in small PRs. Run the smoke test and the Playwright flows against staging with test data. Send one real email from staging. An agent must never run `terraform apply`.
- Tests: TC-005-I1, TC-005-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-009-T01-AC1: A release built by CI runs on staging and its version is visible
  - [ ] EP-009-T01-AC2: The runbook contains the date and the corrections found during the run

### EP-009-T02 · Alarm delivery and rollback rehearsal

- Status: PENDING
- Source: [ENG-006](../../improvement-plan/03-engineering-backlog.md#eng-006--alarm-delivery-and-rollback-rehearsal) · Operations · size S · gate G1
- Priority: P0
- Depends on: EP-009-T01
- Files: `docs/runbooks/deploy.md`, `infra/bin/deploy.sh`, `infra/tests/deploy.test.sh`
- Description: Alarms and rollback exist on paper only.
- Implementation: Trigger each alarm once and confirm that a person receives it. Deploy a version with a harmless additive migration, then go back to the previous version and run the smoke test.
- Tests: TC-006-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-009-T02-AC1: Every alarm has a recorded delivery time and recipient role
  - [ ] EP-009-T02-AC2: Rollback after a migration succeeds within the maintenance window

### EP-009-T03 · Restore drill on staging

- Status: PENDING
- Source: [ENG-007](../../improvement-plan/03-engineering-backlog.md#eng-007--restore-drill-on-staging) · Operations · size M · gate G1
- Priority: P0
- Depends on: EP-009-T01
- Files: `ops/restore-check/restore-check.sh`, `docs/runbooks/restore.md`, `infra/tests/restore-check.test.sh`
- Description: Recovery has never been tried with a real backup.
- Implementation: Restore a full backup plus WAL to an empty machine, compare row counts of the main tables and the newest transaction with the source, start the app on the copy, and open one order with its photo.
- Tests: TC-007-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-009-T03-AC1: The runbook has a line with date, database size, duration and data age
  - [ ] EP-009-T03-AC2: Data age is at most 15 minutes and duration at most 4 hours, or a task exists for the difference

### EP-009-T04 · Load test and query plans with one year of data

- Status: PENDING
- Source: [ENG-601](../../improvement-plan/03-engineering-backlog.md#eng-601--load-test-and-query-plans-with-one-year-of-data) · Operations · size M · gate G1
- Priority: P1
- Depends on: EP-009-T01
- Files: `ops/perf/k6/tms-load.js`, `ops/perf/explain.sql`, `ops/seed/seed-year.sql`, `docs/runbooks/kiem-thu-tai.md`, `docs/runbooks/hieu-nang-truy-van.md`
- Description: Capacity of the small server and slow queries are unknown.
- Implementation: Load one year of data on staging. Run expected use, then the peak in which all phones connect again at once with full queues. Record memory per container, connections, response times and plans. Open one task per query that misses the target.
- Tests: TC-601-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-009-T04-AC1: A dated report shows each NFR as met or not, with a task for each miss
  - [ ] EP-009-T04-AC2: No container reaches its memory limit during the peak

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-005-I1` Smoke test on staging, including ENG-003 when merged | integration | EP-009-T01 | CI |
| `TC-005-E1` All existing Playwright flows against staging | e2e or manual | EP-009-T01 | CI, staging or device |
| `TC-006-I1` Rollback on staging with a changed schema, followed by the smoke test | integration | EP-009-T02 | CI |
| `TC-007-I1` The drill itself; repeat with production settings before go-live | integration | EP-009-T03 | CI |
| `TC-601-I1` k6 scenario with limits taken from the NFR list in the spec | integration | EP-009-T04 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| Only the project owner applies infrastructure and sets secrets | VERIFIED | An agent prepares and checks, but never runs `terraform apply` | `CLAUDE.md`, `AGENTS.md` |
| EP-009-T01 waits for DEC-01: AWS account, domain, budget; permission to apply | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default. The owner acts, following `docs/runbooks/aws-first-apply.md` | Owner |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-009-T01 (DEC-01)
- Next action: Run `/verify-plan EP-009`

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
