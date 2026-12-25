# EP-014 - Readiness check before closing a period

## Metadata

- ID: EP-014
- Status: IMPLEMENTED
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-403, ENG-404, ENG-405, ENG-406, ENG-407)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: df94bbdc304c
- Implementation: DONE
- Review: NOT_REVIEWED

## 1. Objective

The accountant sees everything that is unfinished before closing and confirms it consciously. No gap is closed silently.

Out of scope: amounts, and work that is finished after closing.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Track pending corrections in settlement; allow rejection after closing | [ENG-403](../../improvement-plan/03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing): IMP-011, DR-08, AUD-05 |
| BRQ2 | Readiness report for a period | [ENG-404](../../improvement-plan/03-engineering-backlog.md#eng-404--readiness-report-for-a-period): IMP-011, AUD-05, GAP-08 |
| BRQ3 | Closing requires acknowledgement of the findings | [ENG-405](../../improvement-plan/03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings): IMP-011, AUD-05, GAP-08 |
| BRQ4 | Closing dialog in the office | [ENG-406](../../improvement-plan/03-engineering-backlog.md#eng-406--closing-dialog-in-the-office): IMP-011, GAP-08 |
| BRQ5 | Readiness: unfinished redeliveries and data anomalies | [ENG-407](../../improvement-plan/03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies): DR-03, DR-18, IMP-011 |

## 3. Existing Implementation

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `CorrectionRequested` and `CorrectionApplied` exist; no event tells about a rejection. `CorrectionPolicy.assertCanDecide` (`CorrectionPolicy.java:89-100`) blocks both decisions in a locked period. | ENG-403; `CorrectionPolicy.java:89`, `RejectCorrectionUseCase.java:81` | VERIFIED |
| `ClosePeriodUseCase` checks version and state only. | ENG-404; `ClosePeriodUseCase.java:66-69` | VERIFIED |
| `ClosePeriodBody` contains only `version`. | ENG-405; `SettlementController.java:56` | VERIFIED |
| `PeriodDrawer.tsx` asks for a simple confirmation (corrected: EP-014-V04). | ENG-406; `PeriodDrawer.tsx:94-105` | VERIFIED |
| Settlement does not follow the order status after `OrderCompleted`. `DataAnomalyDetected` goes to `dispatch` only. | ENG-407; `DataAnomalyListener.java:43` is the only listener | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Settlement does not know about pending corrections, and after closing they can neither be approved nor rejected. |
| BRQ2 | The accountant cannot see what is unfinished in a period. |
| BRQ3 | Closing succeeds silently although work is unfinished. |
| BRQ4 | The accountant needs the findings on the screen, with links. |
| BRQ5 | An order in this period can have a new delivery attempt under way, and some times come from a phone with a wrong clock. Both should be known before closing. |

## 5. Proposed Solution

Settlement learns about pending corrections. A readiness report lists blockers and warnings. Closing demands acknowledgement, and the office gets the dialog for it.

- **Needs these plans first:** EP-013 (EP-013-T04); EP-022 (EP-022-T02) before EP-014-T03 (corrected: EP-014-V01)
- **Why these tasks belong together:** One workflow of the accountant. The server rule and the dialog must be released together.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-04 | Only unprocessed events block closing. Every other kind of finding is acknowledged separately and written to the audit log | Accountant still to confirm |
| DEC-05 | Supplementary line in the next period. The closed period stays unchanged | Accountant still to confirm |

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-014-T03 | ENG-406 | EP-014-T04 |
| EP-014-T04 | ENG-405 | EP-014-T03 |

## 6. Technical Design

### Architecture

- **EP-014-T01:** dispatch, settlement, shared.events
- **EP-014-T02:** settlement, shared
- **EP-014-T03:** settlement
- **EP-014-T04:** admin
- **EP-014-T05:** settlement

### Database changes

- **EP-014-T01:** New table `settlement.pending_corrections`. No backfill from another module's table: before the pilot there is no data; afterwards publish the open ones once from `dispatch`.
- **EP-014-T05:** Two nullable columns on `settlement.order_snapshots`, and `anomaly_codes text[] not null default '{}'` on `settlement.trip_snapshots`. Additive.

### API changes

- **EP-014-T01:** `POST /api/v1/corrections/{id}/reject` succeeds in a closed period, where it answered 422 before.
- **EP-014-T02:** `GET /api/v1/settlement/periods/{id}/readiness`, permission `statement.read`.
- **EP-014-T03:** Optional field `acknowledgedWarnings` on `POST /api/v1/settlement/periods/{id}/close`; new answers 409 and 422.
- **EP-014-T04:** Uses ENG-404 and ENG-405.

### Compatibility

- **EP-014-T01:** Additive.
- **EP-014-T02:** Additive.
- **EP-014-T03:** Release together with ENG-406, otherwise the old screen shows an error it cannot resolve.
- **EP-014-T04:** Works with a server that has no readiness endpoint (404) as before.
- **EP-014-T05:** Rows from before the release have no status and give no finding.

### Transactions, concurrency and failure

- **EP-014-T01:** `CorrectionApplied` arrives before `CorrectionRequested`: a final state must not be overwritten.
- **EP-014-T02:** Events arrive all the time in a busy hour: count only publications older than 30 seconds or failed ones.
- **EP-014-T03:** A new finding appears between report and closing: 409 again with the new list.
- **EP-014-T04:** The list changes while the dialog is open.
- **EP-014-T05:** Events out of order; anomaly of a trip that is not known yet.

### Security

- **EP-014-T01:** The requester still cannot decide on their own correction.
- **EP-014-T02:** Company scope; codes and order codes only.
- **EP-014-T03:** Permission `period.close` unchanged.
- **EP-014-T05:** Store codes, never the detail text, because it may contain coordinates.

## 7. Implementation Tasks

### EP-014-T01 · Track pending corrections in settlement; allow rejection after closing

- Status: REVIEW_REQUIRED
- Source: [ENG-403](../../improvement-plan/03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing) · Settlement, dispatch · size M · gate G2
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/RejectCorrectionUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/dispatch`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/FactsListener.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicyTest.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/CorrectionIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `backend/src/main/resources/db/migration`, `api/openapi.yaml`, `docs/03-co-so-du-lieu.md`, `docs/dinh-chinh-dac-ta.md`
- Description: Settlement does not know about pending corrections, and after closing they can neither be approved nor rejected.
- Implementation: New event `CorrectionRejected`. Table `settlement.pending_corrections` (`correction_id` as key, `company_id`, `trip_id`, `field`, `requested_at`, `state`), maintained from the three events in any order. Split the policy: approval stays blocked in a closed period, rejection is allowed. `requested_at` may be empty, states are `PENDING`, `APPLIED`, `REJECTED`: a correction below the threshold sends only `CorrectionApplied` (corrected: EP-014-V05).
- Tests: TC-403-U1, TC-403-I1, TC-403-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-014-T01-AC1: No correction can stay pending for ever

### EP-014-T02 · Readiness report for a period

- Status: REVIEW_REQUIRED
- Source: [ENG-404](../../improvement-plan/03-engineering-backlog.md#eng-404--readiness-report-for-a-period) · Settlement · size M · gate G2
- Priority: P1
- Depends on: EP-013-T04, EP-014-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/domain/SettlementPeriodPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/domain/SettlementPeriodDomainTest.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`
- Description: The accountant cannot see what is unfinished in a period.
- Implementation: Domain class `PeriodReadiness` with a list of findings: code, severity (`BLOCKER`, `WARNING`), count, example orders. Findings in this task: settlement events not yet processed (blocker; count unfinished publications for settlement listeners through a small service in `shared`), pending corrections, open discrepancies, lines without a completed trip snapshot, missing paperwork, missing loading party, period end in the future. Read endpoint for the page. The missing loading party appears only after EP-015-T05 (corrected: EP-014-V03). Unprocessed events are counted over all companies, because `event_publication` has no company; return the count only.
- Tests: TC-404-U1, TC-404-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-014-T02-AC1: A clean period gives an empty list
  - [ ] EP-014-T02-AC2: Each finding names at least one order that the user can open

### EP-014-T03 · Closing requires acknowledgement of the findings

- Status: REVIEW_REQUIRED
- Source: [ENG-405](../../improvement-plan/03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings) · Settlement · size S · gate G2
- Priority: P1
- Depends on: EP-014-T02, EP-022-T02
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`, `docs/02-nghiep-vu.md`, `backend/src/main/java/vn/anlogistics/tms/shared/ErrorCode.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Description: Closing succeeds silently although work is unfinished.
- Implementation: Calculate the readiness inside the closing transaction, after `lockCompany`. Blockers give 422. Warnings that are not in `acknowledgedWarnings` give 409 `WARNINGS_NOT_ACKNOWLEDGED`, as in the assignment. Store the acknowledged codes and counts in the audit entry. The 422 uses the new code `PERIOD_NOT_READY` (corrected: EP-014-V06).
- Tests: TC-405-U1, TC-405-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-014-T03-AC1: No period with findings closes without a recorded acknowledgement

### EP-014-T04 · Closing dialog in the office

- Status: REVIEW_REQUIRED
- Source: [ENG-406](../../improvement-plan/03-engineering-backlog.md#eng-406--closing-dialog-in-the-office) · Settlement · size S · gate G2
- Priority: P1
- Depends on: EP-014-T02
- Files: `frontend/apps/admin/src/features/settlement/PeriodDialogs.tsx`, `frontend/apps/admin/src/features/settlement/settlement.test.tsx`, `frontend/apps/admin/src/features/settlement/vi.ts`, `docs/huong-dan/ke-toan.md`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `frontend/e2e/settlement.spec.ts`
- Description: The accountant needs the findings on the screen, with links.
- Implementation: Load the readiness when the dialog opens. Show blockers and warnings in two groups with links to the orders. One checkbox per warning. Send the acknowledged codes, and reload the list after a 409. The present confirmation is in `PeriodDrawer.tsx`: two clicks for a clean period (corrected: EP-014-V04).
- Tests: TC-406-U1, TC-406-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-014-T04-AC1: A clean period closes with the same number of clicks as today

### EP-014-T05 · Readiness: unfinished redeliveries and data anomalies

- Status: REVIEW_REQUIRED
- Source: [ENG-407](../../improvement-plan/03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies) · Settlement · size M · gate G2
- Priority: P2
- Depends on: EP-014-T02
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application/OrderLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/order/OrderStatusChanged.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/execution/DataAnomalyDetected.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/StatementLineIT.java`, `docs/04-api-su-kien.md`, `backend/src/main/resources/db/migration`, `docs/03-co-so-du-lieu.md`
- Description: An order in this period can have a new delivery attempt under way, and some times come from a phone with a wrong clock. Both should be known before closing.
- Implementation: Keep `current_status` and `current_status_at` per order from `OrderStatusChanged` (newer event wins), and anomaly codes per trip from `DataAnomalyDetected`. Two more findings: orders with a line in this period whose present status is not final; lines whose trip has anomalies. Final states are `DONE`, `DONE_WITH_ISSUES`, `FAILED`, `CANCELLED`. `DataAnomalyDetected.tripId` can be empty: ignore those.
- Tests: TC-407-U1, TC-407-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-014-T05-AC1: A period with a redelivery under way cannot be closed without acknowledgement

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-403-U1` Policy table: approve and reject, open and closed period, own and other request | unit | EP-014-T01 | here |
| `TC-403-I1` Any order of the three events ends in the right state | integration | EP-014-T01 | CI |
| `TC-403-I2` Reject after closing works; approve gives `PERIOD_CLOSED` | integration | EP-014-T01 | CI |
| `TC-404-U1` One test per finding, plus a clean period | unit | EP-014-T02 | here |
| `TC-404-I1` Report for a prepared period with each finding; permission matrix | integration | EP-014-T02 | CI |
| `TC-405-U1` Blocker, unacknowledged warning, acknowledged warning, new warning | unit | EP-014-T03 | here |
| `TC-405-I1` Closing with a pending correction gives 409 and lists it; with acknowledgement it succeeds and the audit log shows it | integration | EP-014-T03 | CI |
| `TC-406-U1` Clean period, warnings, blockers, 409 after sending | unit | EP-014-T04 | here |
| `TC-406-E1` Extend `frontend/e2e/settlement.spec.ts`: close with a warning and see the version | e2e or manual | EP-014-T04 | CI, staging or device |
| `TC-407-U1` Newer and older status events; final and other statuses | unit | EP-014-T05 | here |
| `TC-407-I1` Failed delivery, rescheduled, period not closed yet: the finding names the order | integration | EP-014-T05 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| EP-014-T02-AC2 does not apply to unprocessed events (count) and to the period end (date) | VERIFIED | - | Owner, 2026-12-25 (EP-014-V02) |
| ENG-405 and ENG-406 go out in the same release | ASSUMED | The old screen cannot confirm warnings, so nobody could close a period | Release order |

## 10. Implementation Progress

- Branch: `feat/EP-014-period-readiness`, on top of `feat/EP-015-corrections-clarity`
- Changed files: see the report
- Blockers: none; the accountant still has to confirm the rules (DEC-04, DEC-05)
- Next action: CI of the PR, then `/review-plan EP-014`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-014-T01 | `./mvnw verify -DskipITs` | PASS | `CorrectionPolicyTest` 15 (TC-403-U1) |
| 2026-12-26 | EP-014-T01 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `SettlementCloseReopenIT` 9 (TC-403-I1, TC-403-I2), `CorrectionIT` 3 |
| 2026-12-26 | EP-014-T02 | `./mvnw verify -DskipITs` | PASS | `PeriodReadinessTest` 22 (TC-404-U1) |
| 2026-12-26 | EP-014-T02 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | TC-404-I1: `BR24_everyKindOfUnfinishedWorkIsFoundInTheData`; `EndpointPermissionIT` |
| 2026-12-26 | EP-014-T03 | `./mvnw verify -DskipITs` | PASS | `PeriodReadinessTest` (TC-405-U1) |
| 2026-12-26 | EP-014-T03 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | TC-405-I1: `BR24_closingListsUnfinishedWorkAndRecordsTheAcknowledgement`, `BR24_unprocessedEventBlocksClosing` |
| 2026-12-26 | EP-014-T04 | `pnpm verify` | PASS | 5 tests of TC-406-U1 in `settlement.test.tsx` |
| 2026-12-26 | EP-014-T04 | Playwright (PR CI) | CI_PENDING | TC-406-E1 in `settlement.spec.ts` |
| 2026-12-26 | EP-014-T05 | `./mvnw verify -DskipITs` | PASS | `PeriodReadinessTest` (TC-407-U1) |
| 2026-12-26 | EP-014-T05 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | TC-407-I1 in `RedeliveryAfterClosingIT` |
| 2026-12-26 | EP-014-T01 | PR CI: full `./mvnw -B verify` | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-014-V01 | MAJOR | FIXED | An event that used up its retries would block closing of every period for ever; T03 now waits for the replay of EP-022-T02 |
| EP-014-V02 | MAJOR | FIXED | T02-AC2: the owner confirmed on 2026-12-25 that unprocessed events show a count and the period end shows a date; every other finding names an order |
| EP-014-V03 | MAJOR | FIXED | The finding "missing loading party" can never appear until EP-015-T05, because the calculator writes `WAREHOUSE` |
| EP-014-V04 | MINOR | CLOSED | The closing confirmation is in `PeriodDrawer.tsx`, not in `PeriodDialogs.tsx` |
| EP-014-V05 | MINOR | CLOSED | T01: `CorrectionApplied` also comes for corrections that never were pending; empty `requested_at` and the states defined |
| EP-014-V06 | MINOR | CLOSED | T03: the 422 answer had no error code |
| EP-014-V07 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
