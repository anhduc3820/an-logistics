# EP-013 - Late changes after a closed period

## Metadata

- ID: EP-013
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-107, ENG-110, ENG-401, ENG-402)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

A change that arrives after closing is recorded, shown to the accountant and resolved. Parallel recalculation gives one correct result.

Out of scope: the check before closing, and the supplementary line in the next period.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Concurrency tests for closing, correction and duplicate batches | [ENG-107](../../improvement-plan/03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches): IMP-017, AUD-08, T-07, T-08, TD-06, TD-11 |
| BRQ2 | One component for recalculating billable facts, under a lock | [ENG-110](../../improvement-plan/03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock): DR-09, DR-21 |
| BRQ3 | Record data that arrives after a period was closed | [ENG-401](../../improvement-plan/03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed): IMP-012, AUD-05, DR-03, GAP-08, TD-11 |
| BRQ4 | List, notify and resolve discrepancies | [ENG-402](../../improvement-plan/03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies): IMP-012, AUD-05, GAP-08 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `ClosePeriodUseCase` locks per company; `driver_events.id` is the primary key against duplicates. | ENG-107 | OBSERVED |
| `TripDistanceListener.java:73-91` and `CorrectionAppliedListener.java:68-102` repeat the logic; the revision is `max + 1` without a lock. `saveBillableFactsIfNewer` accepts only a higher revision. | ENG-110 | OBSERVED |
| `SettlementLineMaterializer.java:71-83` returns early when the period is closed. | ENG-401 | OBSERVED |
| No screen shows them. `SettlementNotificationListener` informs about reopening requests only. | ENG-402 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The protections for closing and for duplicate events were only read, not proven. |
| BRQ2 | Two listeners recalculate the facts of a trip in parallel, take the same revision number, and settlement ignores the second result. Reproduced in SQL. |
| BRQ3 | Changes for a closed period are dropped with one log line. A redelivery finished after closing is lost for billing in this way. |
| BRQ4 | The accountant must see late changes and decide about them. |

## 5. Proposed Solution

Prove the races around closing, bring the calculation of billable facts into one place under a lock, then store and show discrepancies instead of dropping them.

- **Needs these plans first:** EP-006 (EP-006-T01)
- **Why these tasks belong together:** Same listeners, same tables and the same tests around closing.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-013-T01 | ENG-401 | EP-013-T03 |
| EP-013-T01 | ENG-403 | EP-014-T01 |

## 6. Technical Design

### Architecture

- **EP-013-T01:** tests only
- **EP-013-T02:** execution
- **EP-013-T03:** settlement
- **EP-013-T04:** settlement, notification, admin

### Database changes

- **EP-013-T03:** New table `settlement.period_discrepancies` with an index on `(company_id, status, detected_at)`. Additive.

### API changes

- **EP-013-T04:** `GET /api/v1/settlement/discrepancies?status=&periodId=` (`statement.read`) and `POST /api/v1/settlement/discrepancies/{id}/ignore` (`statement.manage`).

### Compatibility

- **EP-013-T01:** Test code only.
- **EP-013-T02:** `BillableFactsRecorded` is unchanged.
- **EP-013-T03:** The previous version simply does not write the table.
- **EP-013-T04:** Additive.

### Transactions, concurrency and failure

- **EP-013-T01:** Listeners run after commit: wait for the outbox with the existing helper, not with a pause.
- **EP-013-T02:** Distance arrives before completion; correction and distance together; event delivered twice.
- **EP-013-T03:** Listeners must pass the source event; a duplicate event creates no second row; an event without a real difference creates none.
- **EP-013-T04:** Period reopened while a user ignores a row: 409.

### Security

- **EP-013-T03:** Changed fields contain no contact data; `StatementLineData` has none, confirm in review.
- **EP-013-T04:** Company scope in SQL; audit entry for "ignore".

## 7. Implementation Tasks

### EP-013-T01 · Concurrency tests for closing, correction and duplicate batches

- Status: PENDING
- Source: [ENG-107](../../improvement-plan/03-engineering-backlog.md#eng-107--concurrency-tests-for-closing-correction-and-duplicate-batches) · Settlement, execution · size M · gate G2
- Priority: P1
- Depends on: EP-006-T01
- Files: `backend/src/test/java/vn/anlogistics/tms/settlement/SettlementCloseReopenIT.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/CorrectionIT.java`, `backend/src/test/java/vn/anlogistics/tms/execution/DriverEventsBatchIT.java`
- Description: The protections for closing and for duplicate events were only read, not proven.
- Implementation: Write `T-07` (approve a correction while the period closes, both orders) and `T-08` (the same batch twice in parallel). Correct behaviour that already exists becomes a permanent test; a defect becomes a note in the task that fixes it (ENG-401, ENG-403).
- Tests: TC-107-I1, TC-107-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-013-T01-AC1: Each test fails when the related lock or unique key is removed (shown once in the PR)

### EP-013-T02 · One component for recalculating billable facts, under a lock

- Status: PENDING
- Source: [ENG-110](../../improvement-plan/03-engineering-backlog.md#eng-110--one-component-for-recalculating-billable-facts-under-a-lock) · Execution, settlement · size M · gate G2
- Priority: P2
- Depends on: EP-006-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/TripDistanceListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/TripEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/BillableFactStore.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListenerTest.java`
- Description: Two listeners recalculate the facts of a trip in parallel, take the same revision number, and settlement ignores the second result. Reproduced in SQL.
- Implementation: Extract `BillableFactsRecorder.record(companyId, tripId, sourceEventId, facts)`. It takes a transaction advisory lock for the trip first, then reads, calculates the revision, writes and publishes. Use it for completion, distance and correction. Keep the revision check in settlement.
- Tests: TC-110-U1, TC-110-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-013-T02-AC1: The logic for revision numbers exists in one class only
  - [ ] EP-013-T02-AC2: Km in the open statement equals km in `execution` after every test

### EP-013-T03 · Record data that arrives after a period was closed

- Status: PENDING
- Source: [ENG-401](../../improvement-plan/03-engineering-backlog.md#eng-401--record-data-that-arrives-after-a-period-was-closed) · Settlement · size M · gate G2
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/OrderLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/TripLineListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/FactsListener.java`, `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java`, `backend/src/test/java/vn/anlogistics/tms/settlement/StatementLineIT.java`, `docs/03-co-so-du-lieu.md`, `docs/02-nghiep-vu.md`
- Description: Changes for a closed period are dropped with one log line. A redelivery finished after closing is lost for billing in this way.
- Implementation: At that place, build the new line in memory, compare it with the stored one, and if it differs insert one row into `settlement.period_discrepancies`: period, order, source event ID and type, changed fields (old, new), `detected_at`, `status` (`OPEN`, `RESOLVED`, `IGNORED`), `resolved_by`, `resolved_at`, `note`, `version`. Unique on `(period_id, order_id, source_event_id)`. The line itself stays unchanged (Đ-43g).
- Tests: TC-401-U1, TC-401-I1, TC-401-I2 (section 8)
- Acceptance criteria:
  - [ ] EP-013-T03-AC1: No event for a closed period disappears without a row or a proof that nothing changed
  - [ ] EP-013-T03-AC2: Closed versions keep their checksum in all tests

### EP-013-T04 · List, notify and resolve discrepancies

- Status: PENDING
- Source: [ENG-402](../../improvement-plan/03-engineering-backlog.md#eng-402--list-notify-and-resolve-discrepancies) · Settlement · size M · gate G2
- Priority: P1
- Depends on: EP-013-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/settlement/application`, `backend/src/main/java/vn/anlogistics/tms/settlement/web`, `backend/src/main/java/vn/anlogistics/tms/shared/events/settlement`, `backend/src/main/java/vn/anlogistics/tms/notification/application/SettlementNotificationListener.java`, `frontend/apps/admin/src/features/settlement/SettlementPage.tsx`, `frontend/apps/admin/src/features/settlement/PeriodDrawer.tsx`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `docs/04-api-su-kien.md`
- Description: The accountant must see late changes and decide about them.
- Implementation: List and resolve operations. Publish `PeriodDiscrepancyDetected`; notify users with `period.close` once per period and day. Reopening a period sets its open rows to `RESOLVED` when the line is rebuilt. "Ignore" needs a note. Show a count on the settlement page.
- Tests: TC-402-U1, TC-402-I1, TC-402-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-013-T04-AC1: The accountant sees a late change at the latest one minute after it happened

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-107-I1` `T-07` in both orders: statement version and trip data agree, or a discrepancy exists once ENG-401 is merged | integration | EP-013-T01 | CI |
| `TC-107-I2` `T-08`: every event has one row and one effect | integration | EP-013-T01 | CI |
| `TC-110-U1` The recorder produces increasing revisions and the same facts as before for the existing examples | unit | EP-013-T02 | here |
| `TC-110-I1` `DR09`: distance and correction in parallel; settlement holds both changes | integration | EP-013-T02 | CI |
| `TC-401-U1` Difference calculation: km, times, quantity, new trip | unit | EP-013-T03 | here |
| `TC-401-I1` Correction applied right after closing gives exactly one row, also when delivered twice | integration | EP-013-T03 | CI |
| `TC-401-I2` `DR03`: failed delivery, closing, redelivery done: one row that names the new trip | integration | EP-013-T03 | CI |
| `TC-402-U1` Component test for list, empty list and ignore | unit | EP-013-T04 | here |
| `TC-402-I1` Notification once per day; reopening resolves; permission matrix | integration | EP-013-T04 | CI |
| `TC-402-E1` Extend `frontend/e2e/settlement.spec.ts`: close, correct, see the discrepancy, reopen | e2e or manual | EP-013-T04 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| ENG-107 may find defects that belong to ENG-401 or ENG-403 | ASSUMED | Note them in the plan that holds the task; ENG-403 is in another plan | Test result |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-013`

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
