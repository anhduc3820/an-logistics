# EP-011 - Import of the initial master data

## Metadata

- ID: EP-011
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-210, ENG-211)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Customers, locations, trucks, drivers and recurring orders of the client are in the system before the pilot.

Out of scope: a permanent import function in the user interface.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Import tool for customers, parties and locations | [ENG-210](../../improvement-plan/03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations): IMP-044, GAP-25 |
| BRQ2 | Import of trucks, drivers and recurring orders | [ENG-211](../../improvement-plan/03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders): IMP-044, GAP-25 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| Only synthetic seed data exists in `ops/seed/`. | ENG-210 | OBSERVED |
| Endpoints exist for vehicles, drivers, documents, accounts and recurring orders. | ENG-211 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The client's lists must be entered before the pilot, and typing them causes errors. |
| BRQ2 | As ENG-210, for the fleet and the fixed routes. |

## 5. Proposed Solution

A repeatable command-line import with a dry run, first for customers and locations, then for the data that refers to them.

- **Needs these plans first:** none
- **Why these tasks belong together:** The second part uses the tool and the data of the first.

## 6. Technical Design

### Architecture

- **EP-011-T01:** operations
- **EP-011-T02:** operations

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-011-T01:** Uses existing endpoints. No direct SQL.
- **EP-011-T02:** Uses existing endpoints.

### Transactions, concurrency and failure

- **EP-011-T01:** Duplicate lines, missing coordinates, wrong encoding, interruption in the middle.
- **EP-011-T02:** Driver without a phone number; plate already exists; recurring order for an unknown location.

### Security

- **EP-011-T01:** Files contain personal data: keep them out of the repository and delete them after the import. The password comes from the environment.
- **EP-011-T02:** Temporary passwords are shown once and never written to the report. Licence numbers are personal data.

## 7. Implementation Tasks

### EP-011-T01 · Import tool for customers, parties and locations

- Status: BLOCKED
- Source: [ENG-210](../../improvement-plan/03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations) · Master data · size M · gate G1
- Priority: P1
- Depends on: -
- Blocked by: DEC-18, see section 9
- Files: `ops/seed/README.md`, `ops/seed/run.sh`, `docs/runbooks`
- Description: The client's lists must be entered before the pilot, and typing them causes errors.
- Implementation: Command-line tool in a new folder `import` below `ops/` that reads the agreed CSV files and calls the public API with an office account. Trial mode first; report per line (created, exists, error). Stable matching by code, so that a repeated run creates nothing twice. Send an `Idempotency-Key` derived from file and line.
- Tests: TC-210-U1, TC-210-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-011-T01-AC1: The client checked and approved the imported lists in writing
  - [ ] EP-011-T01-AC2: Each line of the input appears in the report with a result

### EP-011-T02 · Import of trucks, drivers and recurring orders

- Status: BLOCKED
- Source: [ENG-211](../../improvement-plan/03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) · Fleet, order · size M · gate G1
- Priority: P1
- Depends on: EP-011-T01
- Blocked by: DEC-18, see section 9
- Files: `ops/seed/README.md`, `docs/runbooks`
- Description: As ENG-210, for the fleet and the fixed routes.
- Implementation: Extend the tool with three more file types. Drivers get an account with a temporary password that is printed once. Document expiry dates are required.
- Tests: TC-211-U1, TC-211-I1, TC-211-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-011-T02-AC1: 7 trucks and all drivers are ready for dispatch without manual entry

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-210-U1` Parsing and matching rules | unit | EP-011-T01 | here |
| `TC-210-I1` Import twice into a test database: the second run creates nothing | integration | EP-011-T01 | CI |
| `TC-211-U1` Parsing and matching rules | unit | EP-011-T02 | here |
| `TC-211-I1` All three file types, repeated run, wrong references | integration | EP-011-T02 | CI |
| `TC-211-E1` After the import, one trip can be planned, dispatched and accepted | e2e or manual | EP-011-T02 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| Format and quality of the client's files are unknown | NEEDS_VERIFICATION | Mapping and effort can change | Client (DEC-18) |
| EP-011-T01 waits for DEC-18: Files with customers, locations, trucks, drivers and routes | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Client |
| EP-011-T02 waits for DEC-18: Files with customers, locations, trucks, drivers and routes | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-011-T01 (DEC-18), EP-011-T02 (DEC-18)
- Next action: Run `/verify-plan EP-011`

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
