# EP-019 - Verification

## Round 1 · 2026-12-25 · NEEDS_REVISION · commit c066c00

The need is real, but the central rule is missing: the case that the test describes is refused by the present state machine, and the specification has no transition for it.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | BR-16 leaves the decision to the dispatcher but says nothing about reopening (V01) | `docs/02-nghiep-vu.md`, BR-16 and BR-18 |
| 2 Existing implementation | True; the panel has more buttons since EP-004 | `WorkItemsPanel.tsx` |
| 3 Reuse | Later entry and the undelivered dialog are the right base | `BackfillEventsUseCase.java` |
| 4 Feasibility, architecture | Direction is right: the command starts in `execution`, `dispatch` listens (V02) | `SyncConflictListener.java` |
| 5 Database | One nullable column and one index; no UPDATE of old rows | `V2026*__execution*` |
| 6 API | Read endpoint defined (V06) | Section 6 |
| 7 Security | Permissions exist | `docs/07-bao-mat.md` |
| 8 Transactions, concurrency | Unique index added (V05) | Section 6 |
| 9 Tests | TC-305-I1 cannot pass without V01 | Section 8 |
| 10 Criteria | T01-AC1 depends on V01 | Section 7 |
| 11 Tasks | T02 follows T01 | Section 7 |

### Findings

**EP-019-V01 · BLOCKER · OPEN** – TC-305-I1 wants a delivery accepted after the office cancelled the stop. In that state `DriverStopActions` answers CONFLICT again (stop `CANCELLED` or `TRANSFERRED`, task not `PENDING`; lines 298-303), so the path of later entry cannot record it. "Can be put back" is not a transition in tab 2, and the order may be on another trip or cancelled by now. Question to the owner, with proposal: acceptance may reopen a cancelled task on its old trip only if (a) the order is not `CANCELLED`, (b) its point is on no other trip that is not cancelled, (c) no other result exists for the point, (d) the period is open. In all other cases 409 with the reason, and the dispatcher uses later entry. The answer goes into tab 2 (BR-16) and a new Đ entry before the code.

**EP-019-V02 · MAJOR · FIXED** – The plan says that `dispatch` closes the item "through the existing event". `UndeliveredEventResolved` closes only items with source `UndeliveredEvent`; conflict items carry `DriverEvent` and the event ID, and so do anomaly and issue items (`WorkItemStore.java:181-215`). Correction: event `shared.events.execution.SyncConflictResolved`; close by type and reference.

**EP-019-V03 · MAJOR · FIXED** – `BackfillPolicy.check` needs a reason of group `BACKFILL` and at least one document photo from the office (BR-18). For acceptance the driver's own event is the document. Correction: the dispatcher chooses a reason; the photos of the original event count; if it has none, a document photo is needed. This reading of BR-18 is part of the question in V01.

**EP-019-V04 · MAJOR · FIXED** – `BackfillPolicy.ALLOWED_TYPES` has nine types. Conflicts of `TRIP_ACCEPTED`, `CHANGE_ACKNOWLEDGED`, `STOPS_REORDERED` and others can only be closed. Correction: written into T01 and TC-305-U1.

**EP-019-V05 · MAJOR · FIXED** – The trip lock orders the two requests, but the second one must find the first. Correction: unique partial index on `driver_events.origin_event_id`; the second request gets 409. The new event copies the proof rows with the same storage key; the original row stays, so "one proof" in TC-305-I1 means one proof of the task that counts.

**EP-019-V06 · MINOR · CLOSED** – Accepting needs `trip.backfill`, closing needs `workitem.handle`. Correction: the button appears only with the permission. Read endpoint `GET /api/v1/driver-events/{id}`, same company, permission `trip.read`; `UndeliveredContent.tsx` is reused for the display.

**EP-019-V07 · MINOR · CLOSED** – Files needed by the tasks were not named. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.

## Decision after round 1 · 2026-12-25

The owner agreed with the proposal of V01, including the reading of BR-18 in V03 (photos of the driver's event count as document). It is written into T01, and V01 is FIXED. The result stays NEEDS_REVISION until a new round has checked it. That round should look at two points: how the order point returns from "waiting" to "planned" when a task is reopened, and that a cancelled trip is always refused.
