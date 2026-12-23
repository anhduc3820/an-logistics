# EP-029 - Data scope per branch

## Metadata

- ID: EP-029
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-701, ENG-702)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

If a second branch opens, users see only the data of their branch.

Out of scope: several companies in one system.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Branch scope for orders and trips | [ENG-701](../../improvement-plan/03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips): IMP-037, AUD-24, GAP-16, TD-16 |
| BRQ2 | Branch scope for board, map, reports and exports | [ENG-702](../../improvement-plan/03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports): IMP-037, AUD-24, GAP-16 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `AccessScope` exists, but the searches filter by company only (`SearchOrdersUseCase.java:46`). | ENG-701 | OBSERVED |
| The board, fleet map, reports, exports and SSE use the company only. | ENG-702 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Every office user sees all branches. |
| BRQ2 | A filter in lists only would leak through the board, live updates and exports. |

## 5. Proposed Solution

Use the existing `AccessScope` in SQL, first for orders and trips, then for all other ways to read the data.

- **Needs these plans first:** none
- **Why these tasks belong together:** A filter in only one place would leak data in the other.

## 6. Technical Design

### Architecture

- **EP-029-T01:** shared, order, dispatch
- **EP-029-T02:** dispatch, tracking, reporting, settlement

### Database changes

- **EP-029-T01:** Set a branch on rows without one before the filter is switched on (repair migration).

### API changes

None.

### Compatibility

- **EP-029-T01:** Users without a branch keep full access; define this in tab 7.
- **EP-029-T02:** As ENG-701.

### Transactions, concurrency and failure

- **EP-029-T01:** Trip with orders of two branches: needs a rule.
- **EP-029-T02:** Export requested, then branch rights removed.

### Security

- **EP-029-T01:** Main purpose of the task.
- **EP-029-T02:** Exports in the background must store the scope of the person who asked.

## 7. Implementation Tasks

### EP-029-T01 · Branch scope for orders and trips

- Status: BLOCKED
- Source: [ENG-701](../../improvement-plan/03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips) · Platform · size M · gate G4
- Priority: P3
- Depends on: -
- Blocked by: DEC-20, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/AccessScope.java`, `backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `docs/07-bao-mat.md`
- Description: Every office user sees all branches.
- Implementation: `BLOCKED` until a second branch is planned. Fill `AccessScope` with the branches of the user and filter in SQL for list, detail and all changes of orders and trips. Objects of another branch give 404.
- Tests: TC-701-U1, TC-701-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-029-T01-AC1: The permission test covers branch as well as role for orders and trips

### EP-029-T02 · Branch scope for board, map, reports and exports

- Status: BLOCKED
- Source: [ENG-702](../../improvement-plan/03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports) · Platform · size M · gate G4
- Priority: P3
- Depends on: EP-029-T01
- Blocked by: DEC-20, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchBoardUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/tracking/application`, `backend/src/main/java/vn/anlogistics/tms/reporting/application/ReportReader.java`, `backend/src/test/java/vn/anlogistics/tms/reporting/ReportApiIT.java`
- Description: A filter in lists only would leak through the board, live updates and exports.
- Implementation: `BLOCKED` with ENG-701. Same scope for these operations. SSE carries IDs only, so the following read decides.
- Tests: TC-702-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-029-T02-AC1: A user of branch A finds no data of branch B in any screen or file

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-701-U1` Scope of a user with none, one and two branches | unit | EP-029-T01 | here |
| `TC-701-I1` Each operation with an object of another branch gives 404 | integration | EP-029-T01 | CI |
| `TC-702-I1` Every operation of the list with a user of another branch | integration | EP-029-T02 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-029-T01 waits for DEC-20: Second branch, claims record, assignment suggestions: needed, and when? | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: Not needed now | Client |
| EP-029-T02 waits for DEC-20: Second branch, claims record, assignment suggestions: needed, and when? | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: Not needed now | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-029-T01 (DEC-20), EP-029-T02 (DEC-20)
- Next action: Run `/verify-plan EP-029`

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
