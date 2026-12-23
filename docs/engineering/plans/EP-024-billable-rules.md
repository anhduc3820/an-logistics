# EP-024 - Billable rules and quantities

## Metadata

- ID: EP-024
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-414, ENG-415)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

The statement shows the raw quantity and the quantity to be billed under the rules of the contract.

Out of scope: prices and amounts.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Billable rules on the contract | [ENG-414](../../improvement-plan/03-engineering-backlog.md#eng-414--billable-rules-on-the-contract): IMP-040, GAP-12, AUD-09 |
| BRQ2 | Raw and billable quantities in the statement | [ENG-415](../../improvement-plan/03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement): IMP-040, GAP-12 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `masterdata.contracts` has period and template fields only. | ENG-414 | OBSERVED |
| Lines hold raw facts. | ENG-415 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Free waiting time and similar rules are applied by hand. |
| BRQ2 | The accountant calculates billable time from raw time by hand. |

## 5. Proposed Solution

Optional rule values on the contract, and a pure calculation that shows both numbers.

- **Needs these plans first:** EP-015 (EP-015-T05)
- **Why these tasks belong together:** The second task uses the rules of the first.

## 6. Technical Design

### Architecture

- **EP-024-T01:** masterdata, admin
- **EP-024-T02:** settlement, admin

### Database changes

- **EP-024-T01:** Nullable columns on `masterdata.contracts` with CHECK constraints. Additive.
- **EP-024-T02:** None; the data is JSON. New fields are optional, so old versions can still be read.

### API changes

- **EP-024-T01:** New optional fields on contract requests and responses.
- **EP-024-T02:** New optional response fields.

### Compatibility

- **EP-024-T01:** Empty means "no rule": the statement shows raw values as today.
- **EP-024-T02:** The checksum of old versions must not change: they are read as stored.

### Transactions, concurrency and failure

- **EP-024-T01:** Rule changed in the middle of a period: ENG-415 stores the rule with the line.
- **EP-024-T02:** Missing raw value gives an empty billable value, never 0.

### Security

- **EP-024-T01:** Permission `contract.write` unchanged.

## 7. Implementation Tasks

### EP-024-T01 · Billable rules on the contract

- Status: BLOCKED
- Source: [ENG-414](../../improvement-plan/03-engineering-backlog.md#eng-414--billable-rules-on-the-contract) · Master data · size M · gate G3
- Priority: P2
- Depends on: -
- Blocked by: DEC-13, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/masterdata/application/UpdateContractUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/masterdata/MasterdataApi.java`, `frontend/apps/admin/src/features/masterdata/ContractsPage.tsx`, `docs/02-nghiep-vu.md`, `docs/03-co-so-du-lieu.md`
- Description: Free waiting time and similar rules are applied by hand.
- Implementation: Optional values confirmed by the client, for example free waiting minutes per stop, rounding step, late-cancellation rule, and a fee code for vain journeys. Validation in the domain, form fields, audit.
- Tests: TC-414-U1, TC-414-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-024-T01-AC1: Every confirmed rule from DEC-13 can be stored without free text

### EP-024-T02 · Raw and billable quantities in the statement

- Status: BLOCKED
- Source: [ENG-415](../../improvement-plan/03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) · Settlement · size M · gate G3
- Priority: P2
- Depends on: EP-015-T05, EP-024-T01
- Blocked by: DEC-13, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineData.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/StatementLineAssemblerTest.java`
- Description: The accountant calculates billable time from raw time by hand.
- Implementation: Pure domain function from raw fact and rule to billable quantity. Store the raw value, the billable value and the rule in the line data, so that closed versions explain themselves. Show both in the page and exports.
- Tests: TC-415-U1, TC-415-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-024-T02-AC1: For one past period the client's own calculation gives the same quantities

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-414-U1` Limits and combinations; empty rule | unit | EP-024-T01 | here |
| `TC-414-I1` Save, read, permission matrix, version conflict | integration | EP-024-T01 | CI |
| `TC-415-U1` Waiting just below, at and above the limit; several stops; rounding step | unit | EP-024-T02 | here |
| `TC-415-I1` Contract change in an open period rebuilds the lines at the next event; closed ones stay | integration | EP-024-T02 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-024-T01 waits for DEC-13: Free waiting time, late cancellation, vain journeys, km shared between orders | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default. Until answered, statements show raw values | Client |
| EP-024-T02 waits for DEC-13: Free waiting time, late cancellation, vain journeys, km shared between orders | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default. Until answered, statements show raw values | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-024-T01 (DEC-13), EP-024-T02 (DEC-13)
- Next action: Run `/verify-plan EP-024`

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
