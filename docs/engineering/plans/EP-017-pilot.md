# EP-017 - Pilot beside the present process

## Metadata

- ID: EP-017
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-515)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

The system proves itself in real operation beside the present process, until the client accepts it.

Out of scope: new functions during the pilot.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Pilot beside the present process | [ENG-515](../../improvement-plan/03-engineering-backlog.md#eng-515--pilot-beside-the-present-process): IMP-045, AUD-02, AUD-09 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| The present process works with paper and spreadsheets. | ENG-515 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Only real use can show that the statements are right. |

## 5. Proposed Solution

Start with two trucks, then all. Weekly review, stop rules, and comparison of one full period line by line.

- **Needs these plans first:** EP-001 (EP-001-T03, EP-001-T04); EP-003 (EP-003-T03); EP-005 (EP-005-T01); EP-006 (EP-006-T05); EP-007 (EP-007-T02); EP-008 (EP-008-T02); EP-009 (EP-009-T02, EP-009-T03, EP-009-T04); EP-010 (EP-010-T01); EP-011 (EP-011-T02); EP-012 (EP-012-T03, EP-012-T02); EP-014 (EP-014-T03, EP-014-T04)
- **Why these tasks belong together:** A single long activity that needs the results of most earlier plans.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-12 | Outside the first release. The system shows quantities only | Client still to confirm |

## 6. Technical Design

### Architecture

- **EP-017-T01:** operations

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-017-T01:** The present process stays the valid one until acceptance.

### Transactions, concurrency and failure

- **EP-017-T01:** Stop rule: any lost delivery proof or lost SOS stops the pilot until the cause is fixed.

### Security

- **EP-017-T01:** Consent of the drivers is recorded in the app before location is used.

## 7. Implementation Tasks

### EP-017-T01 · Pilot beside the present process

- Status: PENDING
- Source: [ENG-515](../../improvement-plan/03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) · Business · size L · gate G3
- Priority: P1
- Depends on: EP-001-T03, EP-009-T02, EP-009-T03, EP-003-T03, EP-005-T01, EP-007-T02, EP-012-T03, EP-006-T05, EP-012-T02, EP-011-T02, EP-014-T03, EP-014-T04, EP-008-T02, EP-001-T04, EP-010-T01, EP-009-T04
- Files: `docs/runbooks/deploy.md`, `docs/huong-dan/README.md`
- Description: Only real use can show that the statements are right.
- Implementation: The pilot starts when gate G1 is passed. ENG-405 and ENG-406 are needed only before its first closing (gate G2). Start with two trucks for one week, then all. Keep the present statement for at least one full period. Once a week review refused events, conflicts, discrepancies and the five consistency counts. Compare both statements line by line.
- Tests: TC-515-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-017-T01-AC1: Every difference between the two statements is explained
  - [ ] EP-017-T01-AC2: No P0 or P1 defect is open, and the client accepts in writing

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-515-E1` One full period in real use | e2e or manual | EP-017-T01 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| The source lists ENG-405 and ENG-406 as dependencies, but the pilot may start before them; they are needed for its first closing | VERIFIED | The checker shows the pilot as not ready until both are done. An earlier start needs a decision that is written into this plan | Project owner |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-017`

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
