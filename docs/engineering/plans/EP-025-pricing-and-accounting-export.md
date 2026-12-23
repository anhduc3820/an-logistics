# EP-025 - Pricing and export to accounting

## Metadata

- ID: EP-025
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-416, ENG-417, ENG-418, ENG-419)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Only if the client asks for it: calculate amounts in the system and hand them over to accounting.

Out of scope: payment. The system does not move money.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Price lists with validity dates (only if approved) | [ENG-416](../../improvement-plan/03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved): IMP-019, AUD-09, GAP-03 |
| BRQ2 | Calculate amounts when closing (only if approved) | [ENG-417](../../improvement-plan/03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved): IMP-019, GAP-03 |
| BRQ3 | Manual price adjustments with approval (only if approved) | [ENG-418](../../improvement-plan/03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved): IMP-019, GAP-03 |
| BRQ4 | Export for Misa AMIS | [ENG-419](../../improvement-plan/03-engineering-backlog.md#eng-419--export-for-misa-amis): IMP-039, GAP-04 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| Pricing was shelved by the owner on 2026-12-14. No price table exists. | ENG-416 | OBSERVED |
| The statement version holds quantities only. | ENG-417 | OBSERVED |
| Nothing exists. | ENG-418 | OBSERVED |
| Excel and PDF exports exist. | ENG-419 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Amounts are calculated outside the system. |
| BRQ2 | As ENG-416. |
| BRQ3 | Discounts and special cases need a record with a reason and a second person. |
| BRQ4 | Statements are typed again into the accounting product. |

## 5. Proposed Solution

Specification and ADR first. Then price lists, calculation at closing, adjustments with approval, and the export file.

- **Needs these plans first:** EP-014 (EP-014-T03); EP-024 (EP-024-T01, EP-024-T02)
- **Why these tasks belong together:** All need closed quantities, and all wait for the client. The export can also be done without prices.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-12 | Outside the first release. The system shows quantities only | Client still to confirm |

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-025-T04 | ENG-417 | EP-025-T02 |

## 6. Technical Design

### Architecture

- **EP-025-T01:** masterdata, admin
- **EP-025-T02:** settlement, masterdata
- **EP-025-T03:** settlement, admin
- **EP-025-T04:** settlement, admin

### Database changes

- **EP-025-T01:** New tables in `masterdata`; amounts as `numeric`, exclusion constraint against overlap.
- **EP-025-T02:** None for versions (JSON); possibly a total column for lists.
- **EP-025-T03:** New table `settlement.statement_adjustments`, never deleted.

### API changes

- **EP-025-T01:** New endpoints under `/api/v1/contracts/{id}/price-lists`.
- **EP-025-T02:** New optional fields for amounts.
- **EP-025-T03:** New endpoints below the period.
- **EP-025-T04:** New value for the `format` parameter.

### Compatibility

- **EP-025-T01:** Additive.
- **EP-025-T02:** Old versions show no amount, not 0.
- **EP-025-T03:** Additive.
- **EP-025-T04:** Additive.

### Transactions, concurrency and failure

- **EP-025-T01:** Gap between two lists; list changed after a closing.
- **EP-025-T02:** Rounding of lines against the total; negative supplement.
- **EP-025-T03:** Approval after closing is refused.
- **EP-025-T04:** Customer code missing in the accounting product.

### Security

- **EP-025-T01:** New permission for prices needed: the permission table, the matrix tests and the default roles change.
- **EP-025-T02:** Amounts visible only with the new permission.
- **EP-025-T03:** The requester cannot approve their own adjustment.
- **EP-025-T04:** Permission `statement.export`. Write names as text cells, so that a value starting with `=` is never read as a formula.

## 7. Implementation Tasks

### EP-025-T01 · Price lists with validity dates (only if approved)

- Status: BLOCKED
- Source: [ENG-416](../../improvement-plan/03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved) · Finance · size L · gate G4
- Priority: P2
- Depends on: EP-024-T01
- Blocked by: DEC-12, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/masterdata/application`, `backend/src/main/java/vn/anlogistics/tms/masterdata/domain`, `frontend/apps/admin/src/features/masterdata/ContractsPage.tsx`, `docs/02-nghiep-vu.md`, `docs/adr/README.md`
- Description: Amounts are calculated outside the system.
- Implementation: `BLOCKED`: outside the first release (DEC-12). Start only when the client asks for pricing in writing. Then write the spec and an ADR first (price types, currency, rounding), split this task into table and rules, API, and screen, and only then write code. Price lists belong to a contract, have validity dates without overlap, and cannot be changed after use, only replaced.
- Tests: TC-416-U1, TC-416-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-025-T01-AC1: The price lists of two real contracts can be entered completely

### EP-025-T02 · Calculate amounts when closing (only if approved)

- Status: BLOCKED
- Source: [ENG-417](../../improvement-plan/03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved) · Finance · size L · gate G4
- Priority: P2
- Depends on: EP-014-T03, EP-024-T02, EP-025-T01
- Blocked by: DEC-12, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/domain`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain`
- Description: As ENG-416.
- Implementation: `BLOCKED`: outside the first release (DEC-12). Pure calculation from line and price list to amount, with rule and price list ID stored in the version. Preview before closing. A missing price is a blocker in the readiness report. Split preview and closing into two PRs.
- Tests: TC-417-U1, TC-417-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-025-T02-AC1: One past period is reproduced to the exact amount

### EP-025-T03 · Manual price adjustments with approval (only if approved)

- Status: BLOCKED
- Source: [ENG-418](../../improvement-plan/03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved) · Finance · size M · gate G4
- Priority: P2
- Depends on: EP-025-T02
- Blocked by: DEC-12, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`
- Description: Discounts and special cases need a record with a reason and a second person.
- Implementation: `BLOCKED`: outside the first release (DEC-12). Adjustment lines with amount, reason code, requester and approver, following the pattern of corrections (BR-22) and reopening (BR-25).
- Tests: TC-418-U1, TC-418-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-025-T03-AC1: Every difference between calculated and final amount has a reason and two names

### EP-025-T04 · Export for Misa AMIS

- Status: BLOCKED
- Source: [ENG-419](../../improvement-plan/03-engineering-backlog.md#eng-419--export-for-misa-amis) · Finance · size M · gate G4
- Priority: P2
- Depends on: EP-014-T03
- Blocked by: DEC-17, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application/ExportStatementUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `frontend/apps/admin/src/features/settlement/ExportBar.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`
- Description: Statements are typed again into the accounting product.
- Implementation: `BLOCKED` until the client's import template is received. One more export format, created from a closed version only. Without ENG-417 it contains quantities; amounts follow later.
- Tests: TC-419-U1, TC-419-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-025-T04-AC1: The accounting product imports the file without manual changes

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-416-U1` Validity and overlap; rounding rule | unit | EP-025-T01 | here |
| `TC-416-I1` Constraint, permission matrix | integration | EP-025-T01 | CI |
| `TC-417-U1` Example calculations from real contracts; jqwik properties for totals and rounding | unit | EP-025-T02 | here |
| `TC-417-I1` A price change after closing does not alter the closed version | integration | EP-025-T02 | CI |
| `TC-418-U1` Policy table for requester, approver and state | unit | EP-025-T03 | here |
| `TC-418-I1` Two parallel approvals; closed period | integration | EP-025-T03 | CI |
| `TC-419-U1` Comparison with a reference file | unit | EP-025-T04 | here |
| `TC-419-E1` Trial import by the accountant | e2e or manual | EP-025-T04 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| Pricing stays outside the first release | VERIFIED | Do not start this plan before the client asks in writing | Project owner, 2026-12-22 (DEC-12) |
| EP-025-T01: Only if pricing is approved. Must be split after the specification exists | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |
| EP-025-T02: Only if pricing is approved | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |
| EP-025-T03: Only if pricing is approved | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |
| EP-025-T01 waits for DEC-12: Pricing inside or outside the first release | NEEDS_VERIFICATION | Decided for now: Outside the first release. The system shows quantities only | Client still to confirm |
| EP-025-T02 waits for DEC-12: Pricing inside or outside the first release | NEEDS_VERIFICATION | Decided for now: Outside the first release. The system shows quantities only | Client still to confirm |
| EP-025-T03 waits for DEC-12: Pricing inside or outside the first release | NEEDS_VERIFICATION | Decided for now: Outside the first release. The system shows quantities only | Client still to confirm |
| EP-025-T04 waits for DEC-17: Import template of Misa AMIS | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-025-T01 (DEC-12), EP-025-T02 (DEC-12), EP-025-T03 (DEC-12), EP-025-T04 (DEC-17)
- Next action: Run `/verify-plan EP-025`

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
