# EP-019 - Resolve sync conflicts in both directions

## Metadata

- ID: EP-019
- Status: NEEDS_REVISION
- Created: 2026-12-22
- Updated: 2026-12-25
- Source: import of docs/improvement-plan (ENG-305, ENG-306)
- Base commit: b7704bb
- Verification: NEEDS_REVISION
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

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `CloseWorkItemUseCase.java:36-51` closes with text. The event is stored with result `CONFLICT`. Later entry (`BackfillEventsUseCase`) can write results. | ENG-305; `CloseWorkItemUseCase.java:36`, `DriverEventBatchEngine.java:82` | VERIFIED |
| `WorkItemsPanel.tsx` shows title and a close button. | ENG-306; `WorkItemsPanel.tsx:119-159` | VERIFIED |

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

- **EP-019-T01:** Proposed: nullable column `execution.driver_events.origin_event_id`. The table is append-only, but adding a nullable column is allowed. Unique partial index on it, so that an event is accepted once (corrected: EP-019-V05).

### API changes

- **EP-019-T01:** `POST /api/v1/driver-events/{id}/accept` with permission `trip.backfill`; answers 409 when the office state does not allow it, with the reason.
- **EP-019-T02:** Uses the endpoints of ENG-305. Read endpoint `GET /api/v1/driver-events/{id}` with permission `trip.read` (corrected: EP-019-V06).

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
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/BackfillEventsUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/SyncConflictListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CloseWorkItemUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/execution/BackfillIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `backend/src/main/java/vn/anlogistics/tms/execution/domain/BackfillPolicy.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/execution`, `backend/src/main/resources/db/migration`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/03-co-so-du-lieu.md`, `docs/dinh-chinh-dac-ta.md`
- Description: If the driver delivered goods whose stop the office changed meanwhile, the office can only close the note. The delivery is not recorded unless someone types it again.
- Implementation: Two outcomes. `KEEP_OFFICE` closes the item as today. `ACCEPT_DRIVER` is allowed only if the task still exists on a trip or can be put back; it calls the later-entry path in `execution` with the original device time, proofs and `source=BACKFILL`, with a new event ID and a reference to the original event. Work in two PRs: the command in `execution`, then the closing of the work item in `dispatch`. Write a short design note first, because the event stays immutable and modules may not call back: the command starts in `execution` and `dispatch` closes the item through the existing event. New event `SyncConflictResolved`; `dispatch` closes the item by type and reference (corrected: EP-019-V02). The dispatcher chooses a reason of group `BACKFILL`; photos of the original event count as document (corrected: EP-019-V03). Only the types of `BackfillPolicy` can be accepted (corrected: EP-019-V04). A cancelled task may be reopened on its old trip only if all of this is true: the trip and the order are not `CANCELLED`; the point is on no other trip that is not cancelled; the point has no other result; the period is open. The check runs after locking the orders and the trip in the usual order, and writes the task `CANCELLED -> PENDING` and the result in one transaction. In every other case 409 with the reason, and the dispatcher uses later entry (owner, 2026-12-25; corrected: EP-019-V01). Write the transition into tab 2 (BR-16) and a new Đ entry before the code.
- Tests: TC-305-U1, TC-305-I1, TC-305-I2, TC-305-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-019-T01-AC1: A real delivery can be recorded from the conflict without typing it again
  - [ ] EP-019-T01-AC2: `driver_events` rows are never updated or deleted

### EP-019-T02 · Conflict dialog in the office

- Status: PENDING
- Source: [ENG-306](../../improvement-plan/03-engineering-backlog.md#eng-306--conflict-dialog-in-the-office) · Dispatch · size M · gate G3
- Priority: P2
- Depends on: EP-019-T01
- Files: `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx`, `frontend/apps/admin/src/features/dispatch/workItemText.ts`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `frontend/apps/admin/src/features/dispatch/dispatch.test.tsx`, `docs/huong-dan/dieu-phoi.md`, `frontend/apps/admin/src/features/dispatch/UndeliveredContent.tsx`
- Description: The dispatcher sees one line of text and cannot compare.
- Implementation: Dialog with "office plan" and "driver's record" side by side (time, stop, quantities, photos) and two buttons. If acceptance is not possible, show why and link to later entry. Reuse `UndeliveredContent.tsx`. Show the accept button only with `trip.backfill` (corrected: EP-019-V06).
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
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| A cancelled task is reopened only under the four conditions in T01 | VERIFIED | - | Owner, 2026-12-25 (EP-019-V01) |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-019`: check the rule of EP-019-V01 against the code (cancelling in `UpdateTripUseCase`, state of the order point in `order`)

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-019-V01 | BLOCKER | FIXED | T01 did not say what happens to a task that the office cancelled or moved; the owner decided the four conditions on 2026-12-25 |
| EP-019-V02 | MAJOR | FIXED | T01: no existing event closes a `SYNC_CONFLICT` item; new event `SyncConflictResolved` |
| EP-019-V03 | MAJOR | FIXED | T01: later entry demands a reason and an office document photo; rule for acceptance defined |
| EP-019-V04 | MAJOR | FIXED | T01: only nine event types can be entered later; the others cannot be accepted |
| EP-019-V05 | MAJOR | FIXED | T01: two acceptances at once need a unique index on `origin_event_id` |
| EP-019-V06 | MINOR | CLOSED | T02: the read endpoint and the permissions of closing and accepting were not defined |
| EP-019-V07 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
