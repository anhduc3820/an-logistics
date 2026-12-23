# EP-030 - Options after the pilot

## Metadata

- ID: EP-030
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-703, ENG-704)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Keep two possible extensions on record: suggestions for truck and driver, and a record of damage claims.

Out of scope: automatic assignment.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Ranked suggestions for truck and driver | [ENG-703](../../improvement-plan/03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver): IMP-042, GAP-14 |
| BRQ2 | Record of damage claims | [ENG-704](../../improvement-plan/03-engineering-backlog.md#eng-704--record-of-damage-claims): IMP-043, GAP-15 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `ListEligibleVehiclesUseCase` returns an unsorted list with reasons. | ENG-703 | OBSERVED |
| `execution.stop_issues` and proofs hold the facts. No claim object exists. | ENG-704 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | With more trucks, choosing by hand becomes slow. With 7 trucks and one dispatcher this is not a problem today. |
| BRQ2 | Damage is recorded as an exception, but the claim and its result are not. |

## 5. Proposed Solution

None yet. Each needs a real demand and a specification first.

- **Needs these plans first:** EP-017 (EP-017-T01)
- **Why these tasks belong together:** Both wait for the same decision after the pilot. They are otherwise independent and may be split when one of them is wanted.

## 6. Technical Design

### Architecture

- **EP-030-T01:** dispatch, admin
- **EP-030-T02:** to be decided in the spec

### Database changes

- **EP-030-T02:** One new table; decided in the spec.

### API changes

- **EP-030-T01:** New optional response fields `rank` and `rankReasons`.
- **EP-030-T02:** New endpoints; decided in the spec.

### Compatibility

- **EP-030-T01:** Additive.
- **EP-030-T02:** Additive.

### Transactions, concurrency and failure

- **EP-030-T01:** Missing position: rank without distance and say so.
- **EP-030-T02:** Proof deleted by retention while a claim is open: keep it.

### Security

- **EP-030-T01:** Driver positions follow the consent rules.
- **EP-030-T02:** Claims contain amounts: a permission of their own.

## 7. Implementation Tasks

### EP-030-T01 · Ranked suggestions for truck and driver

- Status: BLOCKED
- Source: [ENG-703](../../improvement-plan/03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver) · Dispatch · size M · gate G4
- Priority: P3
- Depends on: EP-017-T01
- Blocked by: DEC-20, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleVehiclesUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleDriversUseCase.java`, `frontend/apps/admin/src/features/dispatch/AssignDialog.tsx`
- Description: With more trucks, choosing by hand becomes slow. With 7 trucks and one dispatcher this is not a problem today.
- Implementation: `BLOCKED` until the fleet grows to about 20 trucks and several months of data exist. Then sort the list by free capacity, distance and hours worked, and show why. No solver, no automatic assignment.
- Tests: TC-703-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-030-T01-AC1: On past trips the first three suggestions contain the chosen truck in the share agreed with the dispatcher

### EP-030-T02 · Record of damage claims

- Status: BLOCKED
- Source: [ENG-704](../../improvement-plan/03-engineering-backlog.md#eng-704--record-of-damage-claims) · Customer · size M · gate G4
- Priority: P3
- Depends on: EP-017-T01
- Blocked by: DEC-20, see section 9
- Files: `docs/02-nghiep-vu.md`, `docs/10-ke-hoach-dot.md`
- Description: Damage is recorded as an exception, but the claim and its result are not.
- Implementation: `BLOCKED` until the client asks for it. Then write the spec first (module, states, permission), with a small record: order, cause, amount claimed, status, linked proof.
- Tests: TC-704-U1, TC-704-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-030-T02-AC1: All open claims of a customer can be listed with their evidence

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-703-U1` Examples agreed with the dispatcher | unit | EP-030-T01 | here |
| `TC-704-U1` State changes | unit | EP-030-T02 | here |
| `TC-704-I1` Permission matrix; proofs of open claims survive the retention job | integration | EP-030-T02 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-030-T01: Only with about 20 trucks and several months of data | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |
| EP-030-T02: Module, states and permission are not specified | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |
| EP-030-T01 waits for DEC-20: Second branch, claims record, assignment suggestions: needed, and when? | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: Not needed now | Client |
| EP-030-T02 waits for DEC-20: Second branch, claims record, assignment suggestions: needed, and when? | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: Not needed now | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-030-T01 (DEC-20), EP-030-T02 (DEC-20)
- Next action: Run `/verify-plan EP-030`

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
