# EP-021 - Map pin for one-off addresses

## Metadata

- ID: EP-021
- Status: IMPLEMENTED
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-208, ENG-209)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: dba7258c6502
- Implementation: IMPLEMENTED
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

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `OrderFormPage.tsx` contains the editing of points, goods and customer. | ENG-208; 713 lines, `useFieldArray` at 189-190 | VERIFIED |
| The order form offers catalogue locations or free text. The locations page has a map (`useMapLibre.ts`). | ENG-209; `useMapLibre.ts` | VERIFIED |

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

- Status: REVIEW_REQUIRED
- Source: [ENG-208](../../improvement-plan/03-engineering-backlog.md#eng-208--extract-the-point-editor-of-the-order-form) · Order · size S · gate G3
- Priority: P3
- Depends on: -
- Files: `frontend/apps/admin/src/features/orders/OrderFormPage.tsx`, `frontend/apps/admin/src/features/orders/orderForm.test.ts`, `frontend/apps/admin/vite.config.ts`
- Description: The order form page has over 700 lines, which makes the map pin hard to add safely.
- Implementation: Move the point editor into its own component with the same form fields. No change in behaviour. Add the new file to the coverage list (corrected: EP-021-V03).
- Tests: TC-208-U1, TC-208-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-021-T01-AC1: The PR moves code only, and the request body for the existing test cases is identical

### EP-021-T02 · Map pin for one-off addresses

- Status: REVIEW_REQUIRED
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
| `TC-208-U1` Existing tests stay unchanged; one component test for add and remove (corrected: EP-021-V02) | unit | EP-021-T01 | here |
| `TC-208-E1` The existing order flow passes unchanged | e2e or manual | EP-021-T01 | CI, staging or device |
| `TC-209-U1` Coordinates survive saving and editing; form without the map service | unit | EP-021-T02 | here |
| `TC-209-E1` Create an order with a pin; the driver's navigation button uses it | e2e or manual | EP-021-T02 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| EP-021-T02 waits for DEC-21: Vietmap key and published map tiles | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Owner |

## 10. Implementation Progress

- Branch: `feat/EP-021-map-pin`, from `master` `0b77cd3` (T01 was merged with PR 128)
- Changed files: see the report
- Blockers: none. The owner decided on 2026-12-26 to build T02 with the fake search and the local grid; the trial with the Vietmap key and the published tiles stays open under DEC-21 (Đ-75)
- Next action: CI of the PR, then `/review-plan EP-021`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-021-T01 | `npx vitest run src/features/orders` before the split | PASS | 18 tests; `orderPoints.test.tsx` 2 on the old form, which recorded the request body |
| 2026-12-26 | EP-021-T01 | `pnpm verify` | PASS | after the split, the test file unchanged: admin 147, driver 295 (TC-208-U1) |
| 2026-12-26 | EP-021-T01 | PR CI: Playwright, existing order flow (TC-208-E1) | CI_PENDING | the PR of this branch |
| 2026-12-26 | EP-021-T01 | PR CI: Playwright, existing order flow (TC-208-E1) | PASS | [PR 128](https://github.com/anhduc3820/an-logistics/pull/128), all checks |
| 2026-12-26 | EP-021-T02 | `pnpm verify` | PASS | admin 164, driver 295; `pointPin.test.tsx` 7 (TC-209-U1) |
| 2026-12-26 | EP-021-T02 | Dialog of the built admin app in Chromium with the real map, API answers simulated | PASS | search, click on the map, correction by hand; no page error |
| 2026-12-26 | EP-021-T02 | PR CI: Playwright `orders.spec.ts`, pin to driver stop (TC-209-E1) | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-021-V01 | MAJOR | ACCEPTED_RISK | T02 waited for DEC-21 (map key and tiles). Owner, 2026-12-26: build it with the fake now, try it on real data when key and tiles exist |
| EP-021-V02 | MINOR | CLOSED | TC-208-U1 asks for a "move" of points, which the form does not have |
| EP-021-V03 | MINOR | CLOSED | T01: the new component must join the coverage list in `vite.config.ts` |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
