# EP-020 - Supplementary statement line for work after closing

## Metadata

- ID: EP-020
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-408)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Work that is finished after closing is billed in the next period, without changing the closed statement and without counting anything twice.

Out of scope: amounts.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Supplementary line for work finished after closing | [ENG-408](../../improvement-plan/03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing): DR-03, IMP-012 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `unique (company_id, order_id)` on `settlement.statement_lines`. | ENG-408 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | A later redelivery has to be billed somewhere. One order can have only one line today. |

## 5. Proposed Solution

A second kind of statement line, created by the accountant from a discrepancy.

- **Needs these plans first:** EP-013 (EP-013-T04); EP-014 (EP-014-T05)
- **Why these tasks belong together:** One large change of the statement table that takes two releases.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-05 | Supplementary line in the next period. The closed period stays unchanged | Accountant still to confirm |

## 6. Technical Design

### Architecture

- **EP-020-T01:** settlement, admin

### Database changes

- **EP-020-T01:** Two steps. Release 1: add the columns with defaults and the new unique index `(company_id, order_id, supplement_no)`; keep the old constraint. Release 2: remove the old constraint and allow supplements. The old version must never run with supplements present.

### API changes

- **EP-020-T01:** `POST /api/v1/settlement/discrepancies/{id}/supplement` (`statement.manage`); new response fields `lineKind` and `supplementNo`.

### Compatibility

- **EP-020-T01:** `upsertLine` uses `on conflict (company_id, order_id)`: change it in release 1.

### Transactions, concurrency and failure

- **EP-020-T01:** Paid twice: the supplement must contain only trips that are not in the closed version. Reopening the first period afterwards must not include the supplement again.

### Security

- **EP-020-T01:** Audit entry; the main line stays unchanged.

## 7. Implementation Tasks

### EP-020-T01 · Supplementary line for work finished after closing

- Status: PENDING
- Source: [ENG-408](../../improvement-plan/03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) · Settlement · size L · gate G3
- Priority: P2
- Depends on: EP-013-T04, EP-014-T05
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByOrderTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByStopTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/VersionDiff.java`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `docs/03-co-so-du-lieu.md`
- Description: A later redelivery has to be billed somewhere. One order can have only one line today.
- Implementation: As decided in DEC-05: add `line_kind` (`MAIN`, `SUPPLEMENT`) and `supplement_no`; the accountant creates the supplement from a discrepancy, and it goes to the next open period with only the new work. Update both templates, exports and the comparison of versions.
- Tests: TC-408-U1, TC-408-I1, TC-408-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-020-T01-AC1: No trip or waiting time appears in two closed statements

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-408-U1` Split of work between main line and supplement; two supplements | unit | EP-020-T01 | here |
| `TC-408-I1` `DR03` complete: closed, redelivered, supplement in the next period, both totals right | integration | EP-020-T01 | CI |
| `TC-408-E1` The same flow in the office | e2e or manual | EP-020-T01 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-020`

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
