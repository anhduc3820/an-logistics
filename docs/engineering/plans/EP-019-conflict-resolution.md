# EP-019 - Resolve sync conflicts in both directions

## Metadata

- ID: EP-019
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-305, ENG-306)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

If phone and office disagree, the dispatcher can accept what the driver really did, not only close the message.

Out of scope: automatic resolution.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Resolve a sync conflict in favour of the driver | [ENG-305](../../improvement-plan/03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver): DR-13 |
| BRQ2 | Conflict dialog in the office | [ENG-306](../../improvement-plan/03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office): DR-13 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `CloseWorkItemUseCase.java:36-51` closes with text. The event is stored with result `CONFLICT`. Later entry (`BackfillEventsUseCase`) can write results. | ENG-305 | OBSERVED |
| `WorkItemsPanel.tsx` shows title and a close button. | ENG-306 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | If the driver delivered goods whose stop the office changed meanwhile, the office can only close the note. The delivery is not recorded unless someone types it again. |
| BRQ2 | The dispatcher sees one line of text and cannot compare. |

## 5. Proposed Solution

A second outcome that uses the path of later entry with the original time of the device, and a dialog that shows both sides.

- **Needs these plans first:** EP-004 (EP-004-T04); EP-006 (EP-006-T03)
- **Why these tasks belong together:** Server rule and dialog of one decision.

## 6. Technical Design

### Architecture

- **EP-019-T01:** execution, dispatch
- **EP-019-T02:** admin

### Database changes

- **EP-019-T01:** Proposed: nullable column `execution.driver_events.origin_event_id`. The table is append-only, but adding a nullable column is allowed. The design note confirms it.

### API changes

- **EP-019-T01:** `POST /api/v1/driver-events/{id}/accept` with permission `trip.backfill`; answers 409 when the office state does not allow it, with the reason.
- **EP-019-T02:** Uses the endpoints of ENG-305. A read endpoint for the event content can be shared with ENG-104.

### Compatibility

- **EP-019-T01:** Additive. The present closing stays available.
- **EP-019-T02:** Interface only.

### Transactions, concurrency and failure

- **EP-019-T01:** The order is on another trip now; the period is closed (`PERIOD_CLOSED`); proofs were deleted; two users decide at once.
- **EP-019-T02:** Conflict resolved by another user while the dialog is open.

### Security

- **EP-019-T01:** Audit entry with both versions. Same company only.
- **EP-019-T02:** Photos through short-lived addresses as elsewhere.

## 7. Implementation Tasks

### EP-019-T01 · Resolve a sync conflict in favour of the driver

- Status: PENDING
- Source: [ENG-305](../../improvement-plan/03-engineering-backlog.md#eng-305--resolve-a-sync-conflict-in-favour-of-the-driver) · Dispatch, execution · size L · gate G3
- Priority: P2
- Depends on: EP-004-T04, EP-006-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/BackfillEventsUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/SyncConflictListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CloseWorkItemUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/execution/BackfillIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`
- Description: If the driver delivered goods whose stop the office changed meanwhile, the office can only close the note. The delivery is not recorded unless someone types it again.
- Implementation: Two outcomes. `KEEP_OFFICE` closes the item as today. `ACCEPT_DRIVER` is allowed only if the task still exists on a trip or can be put back; it calls the later-entry path in `execution` with the original device time, proofs and `source=BACKFILL`, with a new event ID and a reference to the original event. Work in two PRs: the command in `execution`, then the closing of the work item in `dispatch`. Write a short design note first, because the event stays immutable and modules may not call back: the command starts in `execution` and `dispatch` closes the item through the existing event.
- Tests: TC-305-U1, TC-305-I1, TC-305-I2, TC-305-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-019-T01-AC1: A real delivery can be recorded from the conflict without typing it again
  - [ ] EP-019-T01-AC2: `driver_events` rows are never updated or deleted

### EP-019-T02 · Conflict dialog in the office

- Status: PENDING
- Source: [ENG-306](../../improvement-plan/03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) · Dispatch · size M · gate G3
- Priority: P2
- Depends on: EP-019-T01
- Files: `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx`, `frontend/apps/admin/src/features/dispatch/workItemText.ts`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `frontend/apps/admin/src/features/dispatch/dispatch.test.tsx`, `docs/huong-dan/dieu-phoi.md`
- Description: The dispatcher sees one line of text and cannot compare.
- Implementation: Dialog with "office plan" and "driver's record" side by side (time, stop, quantities, photos) and two buttons. If acceptance is not possible, show why and link to later entry.
- Tests: TC-306-U1, TC-306-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-019-T02-AC1: The dispatcher resolves a conflict in the dialog without opening another page

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-305-U1` Which conflicts can be accepted, per event type and task state | unit | EP-019-T01 | here |
| `TC-305-I1` Office cancels a stop, driver delivers offline, office accepts: order completed, one statement line, one proof | integration | EP-019-T01 | CI |
| `TC-305-I2` Second acceptance, closed period and moved order are refused | integration | EP-019-T01 | CI |
| `TC-305-E1` Extend `frontend/e2e/cancel-while-offline.spec.ts` with acceptance | e2e or manual | EP-019-T01 | CI, staging or device |
| `TC-306-U1` Both outcomes, not acceptable, already resolved | unit | EP-019-T02 | here |
| `TC-306-E1` Covered by the flow of ENG-305, done through the dialog | e2e or manual | EP-019-T02 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-019`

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
