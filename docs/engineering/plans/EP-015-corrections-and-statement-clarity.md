# EP-015 - Correction rules and clear statements

## Metadata

- ID: EP-015
- Status: IMPLEMENTED
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-409, ENG-410, ENG-411, ENG-412, ENG-116, ENG-413)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 8097219325d4
- Implementation: DONE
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

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `RequestCorrectionUseCase` compares with the present value only. | ENG-409; `RequestCorrectionUseCase.java:118` | VERIFIED |
| `CorrectionPolicy.java:180-182` gives every field except two a deviation of zero. | ENG-410; `CorrectionPolicy.java:146` | VERIFIED |
| The date filter in `TripStore` (line 171) uses `planned_start_at`, which can be empty. `CorrectionsPage.tsx:138-145` always sends a date. | ENG-411; `TripStore.java:169-173`, `CorrectionsPage.tsx:138-145` | VERIFIED |
| `StatementLineAssembler.java:162-172` copies the trip km to every line. | ENG-412; `StatementLineAssembler.java:134-164` | VERIFIED |
| `BillableFactsCalculator.java:142` uses `WAREHOUSE` as the default. | ENG-116; line read | VERIFIED |
| Settings have no start date; the audit log records the change. | ENG-413; `SettingKey.java` | VERIFIED |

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

- **EP-015-T01:** New response fields `baseValue` and `totalDeviationPct` of a correction (corrected: EP-015-V02).
- **EP-015-T03:** New optional query parameter `code` on `GET /api/v1/trips` (corrected: EP-015-V03).
- **EP-015-T04:** New response field with the number of orders in the trip summary of a line (corrected: EP-015-V05).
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

- Status: REVIEW_REQUIRED
- Source: [ENG-409](../../improvement-plan/03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value) · Dispatch, settlement · size S · gate G2
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RequestCorrectionUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `frontend/apps/admin/src/features/corrections/CorrectionDialog.tsx`, `docs/02-nghiep-vu.md`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ApproveCorrectionUseCase.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Description: Several small corrections can change km or waiting time by any amount without approval.
- Implementation: Base value: the value before the first correction of the same trip, stop and field since the last approved one. Take it from `dispatch.corrections`. Pass it to `CorrectionPolicy` as a separate argument, and show base and total deviation in the dialog. The base is per measure, not per field: driven km of the trip (`ODOMETER_START`, `ODOMETER_END`) and waiting time of the stop (`ARRIVED_AT`, `WORK_STARTED_AT`). Approved means `APPLIED` with `decided_by`; `PENDING` and `REJECTED` do not count. `ApproveCorrectionUseCase` uses the same method (corrected: EP-015-V01). The dialog reads `baseValue` and `totalDeviationPct` from the answer (corrected: EP-015-V02).
- Tests: TC-409-U1, TC-409-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T01-AC1: The unapproved total change of a field never exceeds `edit.approval_threshold_pct`

### EP-015-T02 · Approval when a corrected time changes the business date

- Status: REVIEW_REQUIRED
- Source: [ENG-410](../../improvement-plan/03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) · Dispatch, settlement · size S · gate G2
- Priority: P2
- Depends on: EP-015-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `docs/02-nghiep-vu.md`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RequestCorrectionUseCase.java`
- Description: One person can move an order into another period by changing its delivery time.
- Implementation: For `DONE_AT` and `ARRIVED_AT` compare the business date (cutoff `business_day.cutoff_time`, Vietnam time) before and after. A different date needs approval, whatever the percentage. Update BR-22 first. The use case passes the cutoff; use `BusinessTime.businessDate`. Without an old value approval is needed (corrected: EP-015-V09).
- Tests: TC-410-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T02-AC1: No order changes its period through a correction without a second person

### EP-015-T03 · Find every completed trip on the correction page

- Status: REVIEW_REQUIRED
- Source: [ENG-411](../../improvement-plan/03-engineering-backlog.md#eng-411--find-every-completed-trip-on-the-correction-page) · Settlement · size S · gate G2
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListTripsUseCase.java`, `frontend/apps/admin/src/features/corrections/CorrectionsPage.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/OutsourcedTripIT.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/web`, `frontend/apps/admin/src/features/corrections/vi.ts`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Description: Trips without a planned start, mostly outsourced ones, are missing on the correction page.
- Implementation: Filter by `coalesce(planned_start_at, started_at, created_at)`. Add a search by trip code to the page. Sort by the same expression. New optional parameter `code`; with it the date is not needed. Keep the overlap rule with `planned_end_at`, use one filter for list and count, and show the same expression in the date column (corrected: EP-015-V03).
- Tests: TC-411-U1, TC-411-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T03-AC1: Every completed trip of an open period can be found on the page

### EP-015-T04 · Say that trip km is shared between orders

- Status: REVIEW_REQUIRED
- Source: [ENG-412](../../improvement-plan/03-engineering-backlog.md#eng-412--say-that-trip-km-is-shared-between-orders) · Settlement · size S · gate G2
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementCells.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementExcelWriter.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/StatementPdfWriter.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/StatementTemplateTest.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineData.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/VersionDiff.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByOrderTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`
- Description: Each order line shows the km of the whole trip. A reader may add them up.
- Implementation: Rename the column to "Km chuyến (chung)" in the page, Excel and PDF, and add the number of orders on the trip. Do not divide km until DEC-13 gives a rule. The number of orders belongs to the trip summary (corrected: EP-015-V05). In `VersionDiff` a value missing in the closed version counts as equal (corrected: EP-015-V04).
- Tests: TC-412-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T04-AC1: No total row adds shared km

### EP-015-T05 · Keep a missing loading party empty

- Status: REVIEW_REQUIRED
- Source: [ENG-116](../../improvement-plan/03-engineering-backlog.md#eng-116--keep-a-missing-loading-party-empty) · Execution, settlement · size S · gate G2
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculator.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculatorTest.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementCells.java`, `frontend/apps/admin/src/features/settlement/LinesTable.tsx`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByOrderTemplate.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/domain/ByStopTemplate.java`, `docs/dinh-chinh-dac-ta.md`
- Description: If the driver gives no answer, the statement claims that the warehouse loaded the goods.
- Implementation: Produce no `HANDLED_BY` fact when the value is missing. Set the flag that marks a missing fact only for a stop with a task `DONE` or `DONE_WITH_ISSUES`; a stop with only failed or skipped tasks gets neither fact nor flag (owner, 2026-12-25; corrected: EP-015-V06). Change Đ-48 item 3 with a new Đ entry in the same PR. Show "not recorded" in the statement and its exports. Check how `ByOrderTemplate` and `ByStopTemplate` print an empty value. Use a new flag `handled_by_missing` (corrected: EP-015-V07).
- Tests: TC-116-U1, TC-116-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T05-AC1: No statement shows a loading party that nobody entered

### EP-015-T06 · Warn when a billing setting changes in an open period

- Status: REVIEW_REQUIRED
- Source: [ENG-413](../../improvement-plan/03-engineering-backlog.md#eng-413--warn-when-a-billing-setting-changes-in-an-open-period) · Settings, settlement · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `frontend/apps/admin/src/features/platform/settingsAudit.test.tsx`, `docs/02-nghiep-vu.md`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Description: A change of the cutoff or of a threshold affects open periods without anyone noticing.
- Implementation: Mark the keys that affect billing in `SettingKey` (`business_day.cutoff_time`, period defaults, approval threshold, odometer deviation). The settings page shows "affects all open periods" and asks for a confirmation. No start dates in this phase. Not marked: `statement.photo_link_days`, which changes no amount (corrected: EP-015-V08).
- Tests: TC-413-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-015-T06-AC1: Every key used by `settlement` or by the billable facts is marked

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-409-U1` `BR22`: two edits of 9% each, the second needs approval, also when they are on odometer start and end or on arrival and work start; after an approval the base is new; change back to the base needs none | unit | EP-015-T01 | here |
| `TC-409-I1` Two parallel edits; the second one sees the first | integration | EP-015-T01 | CI |
| `TC-410-U1` `BR22`: same date applies at once; 1 December to 30 November needs approval; both sides of the cutoff | unit | EP-015-T02 | here |
| `TC-411-U1` Component test for the search | unit | EP-015-T03 | here |
| `TC-411-I1` Outsourced trip without a planned start appears on the day it started | integration | EP-015-T03 | CI |
| `TC-412-U1` Two orders on one trip: same km, number of orders 2; a line closed before the release gives no discrepancy | unit | EP-015-T04 | here |
| `TC-116-U1` Missing value gives no fact, with the flag only where goods were handled; each given value gives its fact | unit | EP-015-T05 | here |
| `TC-116-U2` Both templates print the text for a missing value | unit | EP-015-T05 | here |
| `TC-413-U1` The warning appears for marked keys only | unit | EP-015-T06 | here |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| A stop with only failed or skipped tasks has no loading party and no warning | VERIFIED | - | Owner, 2026-12-25 (EP-015-V06) |
| The customer template accepts the heading "Km chuyến (chung)" | ASSUMED | Heading must change back | Accountant |

## 10. Implementation Progress

- Branch: `feat/EP-015-corrections-clarity`, on top of `feat/ENG-506-event-replay`
- Changed files: see the report
- Blockers: none; the accountant still has to confirm the rule of T01 and T02 (Đ-60)
- Next action: CI of the PR, then `/review-plan EP-015`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-015-T01 | `./mvnw verify -DskipITs` | PASS | 1191 tests, 0 failures; `CorrectionPolicyTest` 14 (BR22_) |
| 2026-12-26 | EP-015-T01 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `CorrectionIT` 3 tests, with BR22_parallelEditsAddUp |
| 2026-12-26 | EP-015-T02 | `./mvnw verify -DskipITs` | PASS | `CorrectionPolicyTest`: same date, other date, both sides of the cutoff |
| 2026-12-26 | EP-015-T03 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `OutsourcedTripIT` 5 tests, with TC-411-I1 |
| 2026-12-26 | EP-015-T03 | `pnpm verify` | PASS | admin 137 tests, with TC-411-U1 |
| 2026-12-26 | EP-015-T04 | `./mvnw verify -DskipITs` | PASS | `StatementTemplateTest` 10, `StatementLineAssemblerTest` 5, `LateChangesTest` 17 (TC-412-U1) |
| 2026-12-26 | EP-015-T04 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `StatementLineIT` 2, `PeriodDiscrepancyIT` 2 |
| 2026-12-26 | EP-015-T05 | `./mvnw verify -DskipITs` | PASS | `BillableFactsCalculatorTest` 10 (TC-116-U1), `StatementTemplateTest` (TC-116-U2) |
| 2026-12-26 | EP-015-T06 | `./mvnw verify -DskipITs` | PASS | `BillingSettingsTest` 2: scans which keys `settlement` and `BillableFactsRecorder` read |
| 2026-12-26 | EP-015-T06 | `pnpm verify` | PASS | TC-413-U1 in `settingsAudit.test.tsx` |
| 2026-12-26 | EP-015-T01 | PR CI: full `./mvnw -B verify`, Playwright | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-015-V01 | MAJOR | FIXED | T01: a base per field leaves a gap, because two fields change the same km or waiting time; the base is now per measure |
| EP-015-V02 | MAJOR | FIXED | T01: base and total deviation have no source in the API; response fields added |
| EP-015-V03 | MAJOR | FIXED | T03: search by trip code needs a query parameter that does not exist |
| EP-015-V04 | MAJOR | FIXED | T04: a new field in `StatementLineData` would show false discrepancies for lines closed before the release |
| EP-015-V05 | MINOR | CLOSED | T04: "orders on the trip" is unclear when an order has several trips; it belongs to the trip, not to the line |
| EP-015-V06 | MAJOR | FIXED | T05 contradicted Đ-48 item 3; the owner decided on 2026-12-25: such stops keep the loading party empty |
| EP-015-V07 | MINOR | CLOSED | T05: no existing flag fits; reusing `distance_unavailable` would print a wrong text |
| EP-015-V08 | MINOR | CLOSED | T06: `statement.photo_link_days` is used by settlement but changes no amount; exception written down |
| EP-015-V09 | MINOR | CLOSED | T02: the rule needs the cutoff setting, so `RequestCorrectionUseCase` changes too; empty old value defined |
| EP-015-V10 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
