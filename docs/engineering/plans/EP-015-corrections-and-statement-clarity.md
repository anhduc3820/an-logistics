# EP-015 - Correction rules and clear statements

## Metadata

- ID: EP-015
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-409, ENG-410, ENG-411, ENG-412, ENG-116, ENG-413)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Corrections cannot avoid the approval of a second person, every completed trip can be found for correction, and the statement does not suggest something that is not true.

Out of scope: charging rules and amounts.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Measure corrections from the original value | [ENG-409](../../improvement-plan/03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value): IMP-026, AUD-16, GAP-22 |
| BRQ2 | Approval when a corrected time changes the business date | [ENG-410](../../improvement-plan/03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date): DR-10 |
| BRQ3 | Find every completed trip on the correction page | [ENG-411](../../improvement-plan/03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page): IMP-032, AUD-22, GAP-22 |
| BRQ4 | Say that trip km is shared between orders | [ENG-412](../../improvement-plan/03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders): DR-17 |
| BRQ5 | Keep a missing loading party empty | [ENG-116](../../improvement-plan/03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty): DR-16 |
| BRQ6 | Warn when a billing setting changes in an open period | [ENG-413](../../improvement-plan/03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period): DR-22 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `RequestCorrectionUseCase` compares with the present value only. | ENG-409 | OBSERVED |
| `CorrectionPolicy.java:180-182` gives every field except two a deviation of zero. | ENG-410 | OBSERVED |
| The date filter in `TripStore` (line 171) uses `planned_start_at`, which can be empty. `CorrectionsPage.tsx:138-145` always sends a date. | ENG-411 | OBSERVED |
| `StatementLineAssembler.java:162-172` copies the trip km to every line. | ENG-412 | OBSERVED |
| `BillableFactsCalculator.java:142` uses `WAREHOUSE` as the default. | ENG-116 | OBSERVED |
| Settings have no start date; the audit log records the change. | ENG-413 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Several small corrections can change km or waiting time by any amount without approval. |
| BRQ2 | One person can move an order into another period by changing its delivery time. |
| BRQ3 | Trips without a planned start, mostly outsourced ones, are missing on the correction page. |
| BRQ4 | Each order line shows the km of the whole trip. A reader may add them up. |
| BRQ5 | If the driver gives no answer, the statement claims that the warehouse loaded the goods. |
| BRQ6 | A change of the cutoff or of a threshold affects open periods without anyone noticing. |

## 5. Proposed Solution

Small, separate changes of the correction rule, the search and the columns of the statement.

- **Needs these plans first:** none
- **Why these tasks belong together:** All serve the accountant's check before closing and touch the correction rule or the statement lines.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-06 | Changes add up from the original value, or from the last approved one. A new time that moves the order to another business date always needs approval | Accountant still to confirm |

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-015-T03 | ENG-601 | EP-009-T04 |

## 6. Technical Design

### Architecture

- **EP-015-T01:** dispatch, admin
- **EP-015-T02:** dispatch
- **EP-015-T03:** dispatch, admin
- **EP-015-T04:** settlement, admin
- **EP-015-T05:** execution, settlement, admin
- **EP-015-T06:** settings, admin

### Database changes

- **EP-015-T01:** None; the index `ix_corrections_trip` covers the query.
- **EP-015-T03:** Only if the query plan of ENG-601 asks for it: an index on the expression.

### API changes

- **EP-015-T06:** New response field `affectsBilling` in the settings list.

### Compatibility

- **EP-015-T01:** Stricter rule from the release on.
- **EP-015-T02:** Stricter rule from the release on.
- **EP-015-T03:** The same endpoint returns more rows for a date. Check the other users of the filter (board, trip list).
- **EP-015-T04:** Closed versions keep their data; only the heading of new exports changes.
- **EP-015-T05:** Closed versions do not change. Open lines change at their next recalculation.
- **EP-015-T06:** Additive.

### Transactions, concurrency and failure

- **EP-015-T01:** Two corrections in parallel: the trip lock already orders them; prove it. Base value empty.
- **EP-015-T02:** 03:59 and 04:00; change of the cutoff setting between two edits.
- **EP-015-T03:** Trip over midnight.
- **EP-015-T04:** Customer template with fixed headings: confirm with the accountant.
- **EP-015-T05:** An old line has the default: it can be corrected with the existing `HANDLED_BY` correction.

### Security

- **EP-015-T01:** Closes a way around the approval.
- **EP-015-T02:** Separation of duties is improved.

## 7. Implementation Tasks

### EP-015-T01 · Measure corrections from the original value

- Status: PENDING
- Source: [ENG-409](../../improvement-plan/03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) · Dispatch, settlement · size S · gate G2
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RequestCorrectionUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `frontend/apps/admin/src/features/corrections/CorrectionDialog.tsx`, `docs/02-nghiep-vu.md`
- Description: Several small corrections can change km or waiting time by any amount without approval.
- Implementation: Base value: the value before the first correction of the same trip, stop and field since the last approved one. Take it from `dispatch.corrections`. Pass it to `CorrectionPolicy` as a separate argument, and show base and total deviation in the dialog.
- Tests: TC-409-U1, TC-409-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T01-AC1: The unapproved total change of a field never exceeds `edit.approval_threshold_pct`

### EP-015-T02 · Approval when a corrected time changes the business date

- Status: PENDING
- Source: [ENG-410](../../improvement-plan/03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) · Dispatch, settlement · size S · gate G2
- Priority: P2
- Depends on: EP-015-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `docs/02-nghiep-vu.md`
- Description: One person can move an order into another period by changing its delivery time.
- Implementation: For `DONE_AT` and `ARRIVED_AT` compare the business date (cutoff `business_day.cutoff_time`, Vietnam time) before and after. A different date needs approval, whatever the percentage. Update BR-22 first.
- Tests: TC-410-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T02-AC1: No order changes its period through a correction without a second person

### EP-015-T03 · Find every completed trip on the correction page

- Status: PENDING
- Source: [ENG-411](../../improvement-plan/03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) · Settlement · size S · gate G2
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`, `frontend/apps/admin/src/features/corrections/CorrectionsPage.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/OutsourcedTripIT.java`
- Description: Trips without a planned start, mostly outsourced ones, are missing on the correction page.
- Implementation: Filter by `coalesce(planned_start_at, started_at, created_at)`. Add a search by trip code to the page. Sort by the same expression.
- Tests: TC-411-U1, TC-411-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T03-AC1: Every completed trip of an open period can be found on the page

### EP-015-T04 · Say that trip km is shared between orders

- Status: PENDING
- Source: [ENG-412](../../improvement-plan/03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) · Settlement · size S · gate G2
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementCells.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementPdfWriter.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/StatementTemplateTest.java`
- Description: Each order line shows the km of the whole trip. A reader may add them up.
- Implementation: Rename the column to "Km chuyến (chung)" in the page, Excel and PDF, and add the number of orders on the trip. Do not divide km until DEC-13 gives a rule.
- Tests: TC-412-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T04-AC1: No total row adds shared km

### EP-015-T05 · Keep a missing loading party empty

- Status: PENDING
- Source: [ENG-116](../../improvement-plan/03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) · Execution, settlement · size S · gate G2
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculator.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculatorTest.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementCells.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`
- Description: If the driver gives no answer, the statement claims that the warehouse loaded the goods.
- Implementation: Produce no `HANDLED_BY` fact when the value is missing, and set the flag that marks a missing fact. Show "not recorded" in the statement and its exports. Check how `ByOrderTemplate` and `ByStopTemplate` print an empty value.
- Tests: TC-116-U1, TC-116-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T05-AC1: No statement shows a loading party that nobody entered

### EP-015-T06 · Warn when a billing setting changes in an open period

- Status: PENDING
- Source: [ENG-413](../../improvement-plan/03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) · Settings, settlement · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `frontend/apps/admin/src/features/platform/settingsAudit.test.tsx`, `docs/02-nghiep-vu.md`
- Description: A change of the cutoff or of a threshold affects open periods without anyone noticing.
- Implementation: Mark the keys that affect billing in `SettingKey` (`business_day.cutoff_time`, period defaults, approval threshold, odometer deviation). The settings page shows "affects all open periods" and asks for a confirmation. No start dates in this phase.
- Tests: TC-413-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T06-AC1: Every key used by `settlement` or by the billable facts is marked

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-409-U1` `BR22`: two edits of 9% each, the second needs approval; after an approval the base is new; change back to the base needs none | unit | EP-015-T01 | here |
| `TC-409-I1` Two parallel edits; the second one sees the first | integration | EP-015-T01 | CI |
| `TC-410-U1` `BR22`: same date applies at once; 1 December to 30 November needs approval; both sides of the cutoff | unit | EP-015-T02 | here |
| `TC-411-U1` Component test for the search | unit | EP-015-T03 | here |
| `TC-411-I1` Outsourced trip without a planned start appears on the day it started | integration | EP-015-T03 | CI |
| `TC-412-U1` Two orders on one trip: same km, number of orders 2 | unit | EP-015-T04 | here |
| `TC-116-U1` Missing value gives no fact; each given value gives its fact | unit | EP-015-T05 | here |
| `TC-116-U2` Both templates print the text for a missing value | unit | EP-015-T05 | here |
| `TC-413-U1` The warning appears for marked keys only | unit | EP-015-T06 | here |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-015`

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
