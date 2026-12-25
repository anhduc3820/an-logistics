# EP-020 - Supplementary statement line for work after closing

## Metadata

- ID: EP-020
- Status: NEEDS_REVISION
- Created: 2026-12-22
- Updated: 2026-12-25
- Source: import of docs/improvement-plan (ENG-408)
- Base commit: b7704bb
- Verification: NEEDS_REVISION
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

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `unique (company_id, order_id)` on `settlement.statement_lines`. | ENG-408; `V202612111100__settlement_create_statement_tables.sql:48` | VERIFIED |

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

- **EP-020-T01:** Two steps. Release 1: add the columns with defaults, with `covered_trip_ids`, and the new unique index `(company_id, order_id, supplement_no)`; keep the old constraint. Release 2: remove the old constraint and also `(period_id, order_id)`, and allow supplements (corrected: EP-020-V03). One step is enough before the first production release (corrected: EP-020-V05). The old version must never run with supplements present.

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
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByOrderTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByStopTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/VersionDiff.java`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `docs/03-co-so-du-lieu.md`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/PeriodDiscrepancyRecorder.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `frontend/apps/admin/src/features/settlement/DiscrepanciesPanel.tsx`, `backend/src/main/resources/db/migration`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- Description: A later redelivery has to be billed somewhere. One order can have only one line today.
- Implementation: As decided in DEC-05: add `line_kind` (`MAIN`, `SUPPLEMENT`) and `supplement_no`; the accountant creates the supplement from a discrepancy, and it goes to the next open period with only the new work. Update both templates, exports and the comparison of versions. Compare and read lines by order and supplement number (corrected: EP-020-V04). A supplement is allowed only if the discrepancy has trips that the closed version does not have, otherwise 422 and the way is reopening. New column `covered_trip_ids uuid[]` on the supplement; the main line always leaves out covered trips, also after reopening; events of a covered trip update the supplement while its period is open (owner, 2026-12-25; corrected: EP-020-V01, EP-020-V02). Order status and completion time stay on the main line as closed, the supplement shows the final ones.
- Tests: TC-408-U1, TC-408-I1, TC-408-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-020-T01-AC1: No trip or waiting time appears in two closed statements

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-408-U1` Split of work between main line and supplement; two supplements; discrepancy without a new trip is refused | unit | EP-020-T01 | here |
| `TC-408-I1` `DR03` complete: closed, redelivered, supplement in the next period, both totals right; reopening the first period does not bring the covered trips back | integration | EP-020-T01 | CI |
| `TC-408-E1` The same flow in the office | e2e or manual | EP-020-T01 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| A supplement holds only trips that are not in the closed version, and the main line leaves them out | VERIFIED | - | Owner, 2026-12-25 (EP-020-V01, V02) |
| Goods quantities stand only on the main line, so that they are not counted twice | NEEDS_VERIFICATION | Weight is billed twice or missing on the supplement | Accountant, with DEC-05 |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-014-T05 is not built
- Next action: Ask the accountant about the goods quantities (section 9), then run `/verify-plan EP-020`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-020-V01 | CRITICAL | FIXED | After reopening, the first line would include the trips of the supplement; covered trips are now left out (owner, 2026-12-25) |
| EP-020-V02 | CRITICAL | FIXED | The split between main line and supplement was not defined; only new trips go to a supplement (owner, 2026-12-25) |
| EP-020-V03 | MAJOR | FIXED | A second unique constraint `(period_id, order_id)` also forbids supplements |
| EP-020-V04 | MAJOR | FIXED | `VersionDiff` and `findLineByOrder` expect one line per order |
| EP-020-V05 | MINOR | CLOSED | Two releases are not needed while nothing runs in production |
| EP-020-V06 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
