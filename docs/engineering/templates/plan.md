# EP-NNN - Title

## Metadata

- ID: EP-NNN
- Status: DRAFT
- Created: YYYY-MM-DD
- Updated: YYYY-MM-DD
- Source: user request | ENG-xxx
- Base commit: <short hash that the analysis was made on>
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

<Overview in 3 to 6 lines: the problem, the result, who benefits. Then what is out of scope.>

## 2. Business Requirements

| ID | Requirement | Source (BR, Đ, tab, user) |
| --- | --- | --- |
| BRQ1 | | |

## 3. Existing Implementation

| Fact | Evidence (`file:line`) | Label |
| --- | --- | --- |
| | | VERIFIED |

## 4. Gap Analysis

| Requirement | Exists | Missing |
| --- | --- | --- |
| BRQ1 | | |

## 5. Proposed Solution

<The solution in short. Which existing parts are reused. Alternatives that were refused, one line each.>

## 6. Technical Design

### Architecture

<Modules, allowed calls, events, permission markers.>

### Database changes

<None, or: migration, constraints, indexes, how the previous version keeps working.>

### API changes

<None, or: method, path, permission, fields, errors, compatibility.>

### Transactions, concurrency and failure

<Transaction limits, locks and their order, idempotency, behaviour on partial failure.>

### Security

<Permission, visibility of rows, personal data, input checks.>

## 7. Implementation Tasks

### EP-NNN-T01 · Title

- Status: PENDING
- Priority: P1
- Depends on: -
- Files: `path`
- Description: <what and why>
- Implementation: <how, precise enough to start without a new design>
- Tests: <test class or file, and the cases>
- Acceptance criteria:
  - [ ] EP-NNN-T01-AC1: <can be observed or measured>

## 8. Testing Strategy

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| | unit / integration / e2e / manual | EP-NNN-T01 | here / CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| | ASSUMED | | |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-NNN`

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
