# EP-023 - Backup copy outside the account

## Metadata

- ID: EP-023
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-508)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

The loss of the AWS account does not mean the loss of all backups.

Out of scope: changes of the normal backup.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Backup copy outside the account | [ENG-508](../../improvement-plan/03-engineering-backlog.md#eng-508--backup-copy-outside-the-account): IMP-031, AUD-21 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| Backups are in one bucket in the same account. | ENG-508 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | One stolen or closed account loses the data and all backups. |

## 5. Proposed Solution

Open: a second account, or a locked bucket in the same account. The owner wants to see the cost first.

- **Needs these plans first:** EP-009 (EP-009-T03)
- **Why these tasks belong together:** Separate, because it waits for a decision and would hold back other finished work.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-023-T01 | ENG-512 | EP-010-T01 |

## 6. Technical Design

### Architecture

- **EP-023-T01:** infrastructure

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-023-T01:** Additive.

### Transactions, concurrency and failure

- **EP-023-T01:** Replication stops silently: alarm on its age.

### Security

- **EP-023-T01:** Encryption key must be usable from the copy; location according to ENG-512.

## 7. Implementation Tasks

### EP-023-T01 · Backup copy outside the account

- Status: BLOCKED
- Source: [ENG-508](../../improvement-plan/03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) · Infrastructure · size M · gate G3
- Priority: P2
- Depends on: EP-009-T03
- Blocked by: DEC-15, see section 9
- Files: `infra/terraform/modules/tms-env/s3.tf`, `infra/tests/terraform-check.sh`, `docs/runbooks/restore.md`
- Description: One stolen or closed account loses the data and all backups.
- Implementation: After the cost decision, replicate the backup bucket to a second account, or use object lock in a bucket that the server role cannot change. Repeat the restore drill from the copy.
- Tests: TC-508-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-023-T01-AC1: A person with full rights on the server cannot delete the copy

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-508-I1` Terraform test with mock providers; restore from the copy | integration | EP-023-T01 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-023-T01 waits for DEC-15: Cost of a backup copy outside the account | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: Second bucket with object lock, if a second account is too expensive | Owner |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-023-T01 (DEC-15)
- Next action: Run `/verify-plan EP-023`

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
