# EP-021 - Map pin for one-off addresses

## Metadata

- ID: EP-021
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-208, ENG-209)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

An address that is used once gets an exact position, so that navigation and arrival checks work.

Out of scope: changes of the address catalogue.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Extract the point editor of the order form | [ENG-208](../../improvement-plan/03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form): TD-02, IMP-041 |
| BRQ2 | Map pin for one-off addresses | [ENG-209](../../improvement-plan/03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses): IMP-041, GAP-07 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `OrderFormPage.tsx` contains the editing of points, goods and customer. | ENG-208 | OBSERVED |
| The order form offers catalogue locations or free text. The locations page has a map (`useMapLibre.ts`). | ENG-209 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The order form page has over 700 lines, which makes the map pin hard to add safely. |
| BRQ2 | An address without a saved location has no exact position, so navigation and arrival checks do not work. |

## 5. Proposed Solution

Extract the point editor from the large order form without changing its behaviour, then add search and pin.

- **Needs these plans first:** none
- **Why these tasks belong together:** The first task only prepares the second.

## 6. Technical Design

### Architecture

- **EP-021-T01:** admin
- **EP-021-T02:** admin

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-021-T01:** Same interface and same request body.
- **EP-021-T02:** Orders without a pin work as before.

### Transactions, concurrency and failure

- **EP-021-T01:** Focus and validation messages after adding or removing points.
- **EP-021-T02:** Map or search not available: the form still saves.

### Security

- **EP-021-T02:** Never use the public OpenStreetMap tile server. Do not log addresses or coordinates.

## 7. Implementation Tasks

### EP-021-T01 · Extract the point editor of the order form

- Status: PENDING
- Source: [ENG-208](../../improvement-plan/03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form) · Order · size S · gate G3
- Priority: P3
- Depends on: -
- Files: `frontend/apps/admin/src/features/orders/OrderFormPage.tsx`, `frontend/apps/admin/src/features/orders/orderForm.test.ts`
- Description: The order form page has over 700 lines, which makes the map pin hard to add safely.
- Implementation: Move the point editor into its own component with the same form fields. No change in behaviour.
- Tests: TC-208-U1, TC-208-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-021-T01-AC1: The PR moves code only, and the request body for the existing test cases is identical

### EP-021-T02 · Map pin for one-off addresses

- Status: BLOCKED
- Source: [ENG-209](../../improvement-plan/03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) · Order · size M · gate G3
- Priority: P2
- Depends on: EP-021-T01
- Blocked by: DEC-21, see section 9
- Files: `frontend/apps/admin/src/features/orders/OrderFormPage.tsx`, `frontend/apps/admin/src/features/masterdata/useMapLibre.ts`, `frontend/apps/admin/src/features/orders/orderForm.ts`, `frontend/apps/admin/src/features/orders/vi.ts`
- Description: An address without a saved location has no exact position, so navigation and arrival checks do not work.
- Implementation: "Set on map" in the point editor: search with `GET /api/v1/geocode`, move the pin, store the coordinates in the point fields `lat` and `lng`, which the form model (`orderForm.ts:22-23`) and `ordering.order_points.geo` already have.
- Tests: TC-209-U1, TC-209-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-021-T02-AC1: A dispatcher can set and correct a point for an address that is not in the catalogue

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-208-U1` Existing tests stay unchanged; one component test for add, remove and move | unit | EP-021-T01 | here |
| `TC-208-E1` The existing order flow passes unchanged | e2e or manual | EP-021-T01 | CI, staging or device |
| `TC-209-U1` Coordinates survive saving and editing; form without the map service | unit | EP-021-T02 | here |
| `TC-209-E1` Create an order with a pin; the driver's navigation button uses it | e2e or manual | EP-021-T02 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-021-T02 waits for DEC-21: Vietmap key and published map tiles | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Owner |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-021-T02 (DEC-21)
- Next action: Run `/verify-plan EP-021`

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
