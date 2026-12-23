# EP-004 - Ownership and handover of undelivered driver events

## Metadata

- ID: EP-004
- Status: ACCEPTED
- Created: 2026-12-22
- Updated: 2026-12-23
- Source: import of docs/improvement-plan (ENG-101, ENG-102, ENG-103, ENG-104)
- Base commit: b7704bb
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 47ff9320b879
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

## 1. Objective

Every event on a phone belongs to one driver. An event that cannot be processed reaches the office instead of blocking the phone or disappearing.

Out of scope: resolving a conflict in favour of the driver.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Local queue version 2 with an owner per event | [ENG-101](../../improvement-plan/03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event): IMP-010, AUD-04, GAP-02, TD-09, T-09 |
| BRQ2 | Server intake for events that cannot be processed | [ENG-102](../../improvement-plan/03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed): IMP-010, AUD-04, GAP-02 |
| BRQ3 | Driver app: hand over failed events and unblock logout | [ENG-103](../../improvement-plan/03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout): IMP-010, AUD-04, GAP-02 |
| BRQ4 | Office screen for undelivered driver events | [ENG-104](../../improvement-plan/03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events): IMP-010, AUD-04, GAP-02 |

## 3. Existing Implementation

Checked against the code on 2026-12-23, including the uncommitted work of EP-003.

| Fact | Evidence | Label |
| --- | --- | --- |
| `OutboxEvent` in `frontend/apps/driver/src/db/driverDb.ts:47-61` has no user. `claimLocalTrips` removes trips of the previous user but keeps the queue. | ENG-101; `driverDb.ts`, `sessionCache.ts` | VERIFIED |
| `SubmitDriverClientLogsUseCase` writes a log line without the event content. Refused events are kept locally and block logout. | ENG-102; `SubmitDriverClientLogsUseCase.java`, `DriverHomeScreen.tsx:113-124` | VERIFIED |
| `hasPendingOutbox` counts refused events too, and nothing removes them. | ENG-103; `driverDb.ts:172` | VERIFIED |
| Work items show a title only. Later entry exists (`BackfillEventsUseCase`, `BackfillDialog.tsx`). | ENG-104; `WorkItemsPanel.tsx`, `WorkItemViews.java` | VERIFIED |
| Since EP-003 an event with a lost photo is `QUARANTINED` (`PHOTO_*`) and becomes `PENDING` again when the driver takes the photo again. Quarantined events keep their effect on the phone after a pull (`LOCAL_EFFECT_STATUSES`). | `trips/photoRetake.ts`, `driverDb.ts:45`, `localEffects.ts:217`, `tripStore.ts:38` | VERIFIED |
| Later entry accepts only nine event types and always needs a document photo. The client chooses the event ID. | `BackfillPolicy.java`, `BackfillController.java` | VERIFIED |
| A work item stores `source_ref_type` and `source_ref_id`, but `WorkItemView` does not return them. | `WorkItemStore.java`, `WorkItemViews.java` | VERIFIED |
| `driver_events` has no time limit and no cleaning job. `tms_app` may not delete business rows. | tab 3, "Khối lượng, phân vùng và thời hạn lưu", "Quyền cơ sở dữ liệu" | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Queued events have no author. If the session ends and a colleague logs in on the same phone, events are sent under the wrong name. |
| BRQ2 | A refused event exists only on the phone. The office cannot see it, and the server log does not contain its content. |
| BRQ3 | One refused event blocks logout for ever. |
| BRQ4 | The office needs the content of a failed event in order to enter it or dismiss it. |

## 5. Proposed Solution

A new version of the local database stores the owner. The server gets an intake for undeliverable events, the app uses it, and the office sees the result.

- **Needs these plans first:** EP-003 (EP-003-T02)
- **Why these tasks belong together:** One workflow from the phone to the office screen. The phone part is useless without the intake and the screen.

## 6. Technical Design

### Architecture

- **EP-004-T01:** driver app
- **EP-004-T02:** execution, dispatch, notification, shared.events (corrected: EP-004-V02)
- **EP-004-T03:** driver app
- **EP-004-T04:** execution, dispatch, shared.events, admin (corrected: EP-004-V05)

### Database changes

- **EP-004-T01:** IndexedDB only: `version(2).stores(...).upgrade(...)`. Keep the version 1 definition so that Dexie can upgrade. No server migration. (corrected: EP-004-V01) Version 2 also gets the store `handedOver` (`eventId, tripId, ownerUserId`), used by EP-004-T03, so that a third version is not needed.
- **EP-004-T02:** New table `execution.undelivered_events` with an index on `(company_id, resolution, received_at)`. Additive. (corrected: EP-004-V07) Kept as long as `driver_events`, which means no cleaning job and no `DELETE` right.
  - (corrected: EP-004-V04) Nullable: `driver_user_id`, `type`, `device_time`, `trip_id`, `stop_id`, `app_version`. More columns: `reported_by`, `stop_task_id`, and the usual `created_*`, `updated_*`. `resolution` is `text` with CHECK and default `OPEN`.
- **EP-004-T04:** None; uses the table of ENG-102.

### API changes

- **EP-004-T02:** `POST /api/v1/driver/events/undeliverable`, permission `driver.self`, body `{deviceId, events[≤50]}`, answer 200 with the list of accepted event IDs. Safe to repeat.
  - (corrected: EP-004-V04) Each item is read leniently: only `eventId` is needed. Besides the fields of the batch it has `reasonCode` (why the event was not processed). Answer: `{accepted: [string]}`, the IDs exactly as sent.
  - An ID that is not a UUID gets a stable UUID made from company and text, so that a repeat finds the same row. An old app version is not refused, because its events must also reach the office.
  - (corrected: EP-004-V25) This is a second exception to Đ-03, which lets every endpoint except `events:batch` answer 426 without processing. Here the answer is always 200, without a request to update. Tab 4 (error table) and the Đ-62 entry name the exception; tab 5 follows in EP-004-T03.
  - (corrected: EP-004-V16) Top-level fields that the server does not know are dropped, not stored, because they could contain coordinates.
  - Like the batch, it needs no `Idempotency-Key`: the event ID does the work.
- **EP-004-T04:** `GET /api/v1/undelivered-events/{id}` and `POST /api/v1/undelivered-events/{id}/resolve`, permission `trip.backfill`.
  - (corrected: EP-004-V05) `resolve` takes `{resolution, note, version}`. `WorkItemView` gets the additive fields `sourceRefType` and `sourceRefId`. (corrected: EP-004-V13) `POST /work-items/{id}/close` answers `INVALID_STATE_TRANSITION` for every item with `source_ref_type = 'UndeliveredEvent'`. `dispatch` may not ask `execution` for the state of the row; only `UndeliveredEventResolved` closes these items.
- `api/openapi.yaml` and `packages/api-client/src/generated/schema.d.ts` are part of T02 and T04. (corrected: EP-004-V08)

### Compatibility

- **EP-004-T01:** The upgrade must keep a full queue. A downgrade of the app is not possible after the upgrade, so test on staging first.
- **EP-004-T02:** New endpoint. Old apps do not call it.
- **EP-004-T03:** If the server answers 404 (older version), keep the present behaviour.
- **EP-004-T04:** Additive.

### Transactions, concurrency and failure

- **EP-004-T01:** Upgrade interrupted; second tab still on version 1 (handle `versionchange`); phone storage full.
- **EP-004-T02:** Event was applied in the meantime: answer accepted, open no work item. Unknown event type: store it as text.
  - (corrected: EP-004-V03) The event is applied after the handover (photo taken again, late answer): the transaction that stores it in `driver_events` also sets the open row to `ENTERED` and publishes `UndeliveredEventResolved`; `dispatch` then closes the work item.
  - (corrected: EP-004-V12) Listeners run in their own transactions and are repeated after an error, so `UndeliveredEventResolved` can arrive before `UndeliveredEventReceived`. Both listeners in `dispatch` first call `firstTime` with one shared listener name and the ID of the undelivered event (not of the message). Received: open the item only if it is first. Resolved: set the marker, so that a late "received" opens nothing, and then always call the existing `WorkItemStore.closeBySourceRef`, whether it was first or not. (corrected: EP-004-V19) The markers in `shared.processed_events` are deleted after 30 days, so "first" does not prove that no item is open. Closing without an open item changes nothing.
  - (corrected: EP-004-V16) The engine answers `DUPLICATE` before it stores anything, so the batch and the later entry must resolve an open row for this result too.
  - A batch and a handover of the same event at the same moment can miss each other and leave an open item. This is harmless: later entry uses the same event ID and gets `DUPLICATE`, which also resolves the row.
- **EP-004-T03:** Confirmation lost: sending again is harmless. Photo cannot be uploaded: hand over the event without it and say so. App closed between confirmation and local delete: the next run repeats the handover. Temporary errors (`TRANSIENT` and `UNAUTHORIZED` of `classifySyncError`) or a storage that does not work: keep everything and wait. (corrected: EP-004-V15) Any other error of the intake, except 404, also keeps the events, because only confirmed IDs may be deleted. (corrected: EP-004-V20) Such an error does not block logout: the events stay on the phone under their owner. (corrected: EP-004-V23)
- **EP-004-T04:** Two users resolve at the same time: the second gets 409 `VERSION_CONFLICT`. Work item and row change in two transactions, linked by an event; the listener is idempotent, see EP-004-T02. (corrected: EP-004-V05, EP-004-V12)

### Security

- **EP-004-T01:** Fixes wrong attribution. Do not show names of other users, only the number.
- **EP-004-T02:** The payload may contain a location: apply BR-28, drop the location without consent. Never log the payload. Limit size and rate as for the batch.
  - (corrected: EP-004-V07) The table has no place for coordinates, so the `location` of every event is dropped, with or without consent. Nobody needs it to enter the event.
  - `trip_id` goes into the event for `dispatch` only if the trip belongs to the company (`DispatchApi.tripCrew`). An unknown trip does not refuse the handover and is not reported to the phone (BR-19).
  - A payload over 64 KB is replaced by a note that it was too large. The character U+0000 is removed, because PostgreSQL `jsonb` refuses it.
  - Rate: the same limit per device as `client-logs`, with an own counter.
- **EP-004-T03:** Photos stay on the phone until the server has the event, then are removed.
- **EP-004-T04:** Same company only, otherwise 404. The answer contains no coordinates. Resolution goes to the audit log (BR-30).

## 7. Implementation Tasks

### EP-004-T01 · Local queue version 2 with an owner per event

- Status: ACCEPTED
- Source: [ENG-101](../../improvement-plan/03-engineering-backlog.md#eng-101--local-queue-version-2-with-an-owner-per-event) · Driver, offline sync · size M · gate G1
- Priority: P1
- Depends on: EP-003-T02
- Files: `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/session/sessionCache.ts`, `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/trips` (`localEffects.ts`, `tripStore.ts`, `tripActions.ts`, `photoRetake.ts`), `frontend/apps/driver/src/vi.ts`, `frontend/e2e/driver-offline-sync.spec.ts`, `docs/05-ung-dung-tai-xe.md`
- Description: Queued events have no author. If the session ends and a colleague logs in on the same phone, events are sent under the wrong name.
- Implementation: Add IndexedDB version 2 with the indexed field `ownerUserId`. `recordDriverAction` fills it from the current session. The upgrade fills it from the `tripsOwner` value in `meta`; if there is none, mark the event `QUARANTINED` with reason `OWNER_UNKNOWN`. The engine sends only events of the logged-in user, and the sync bar tells how many events of other users wait on the phone.
  - (corrected: EP-004-V06) `recordDriverAction` reads the owner from `meta.tripsOwner` inside its own transaction, so it also works offline and callers need no new parameter. Without an owner it refuses the action.
  - The owner filter applies to every query on the queue: sending, SOS, photos, lost photos, overdue check, counters, local effects and logout. Events of other users never block logout and are never deleted by it. Photos follow the owner of their event.
  - The engine fixes the owner at the start of a run, checks it before each request, and stops the run when the session ends or changes. Waiting times and isolation state in `meta` are removed when the owner changes.
  - (corrected: EP-004-V17) Between the login of B and `claimLocalTrips` a second tab still sees A as owner, but already sends with the session of B. `forgetSession` therefore sets a mark "no session" in `meta`, and only `claimLocalTrips` removes it. The engine sends nothing while the mark is set.
  - An event with `OWNER_UNKNOWN` belongs to nobody. EP-004-T03 hands it over without a driver name.
- Tests: TC-101-U1, TC-101-U2, TC-101-U3, TC-101-U4, TC-101-U5, TC-101-U6, TC-101-E1 (section 8)
- Acceptance criteria:
  - [x] EP-004-T01-AC1: No event is sent in a session of another user
  - [x] EP-004-T01-AC2: No event is lost during the upgrade in the tests above

### EP-004-T02 · Server intake for events that cannot be processed

- Status: ACCEPTED
- Source: [ENG-102](../../improvement-plan/03-engineering-backlog.md#eng-102--server-intake-for-events-that-cannot-be-processed) · Driver, event intake · size M · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application`, `backend/src/main/java/vn/anlogistics/tms/notification/application/TripNotificationListener.java`, `backend/src/main/java/vn/anlogistics/tms/execution/web/DriverEventsController.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/execution`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DataAnomalyListener.java`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `docs/03-co-so-du-lieu.md`, `docs/04-api-su-kien.md`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CloseWorkItemUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/resources/db/migration` (new file), `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/07-bao-mat.md`, `docs/dinh-chinh-dac-ta.md`
- Description: A refused event exists only on the phone. The office cannot see it, and the server log does not contain its content.
- Implementation: New endpoint that stores the original event once, by event ID, and publishes `UndeliveredEventReceived`; `dispatch` opens a `DATA_ANOMALY` work item that refers to it. New table `execution.undelivered_events`: `id` (the event ID), `company_id`, `driver_user_id`, `device_id`, `trip_id`, `stop_id`, `type`, `payload jsonb`, `device_time`, `app_version`, `reason_code`, `received_at`, `resolution` (`OPEN`, `ENTERED`, `DISMISSED`), `resolved_by`, `resolved_at`, `resolution_note`, `version`.
  - (corrected: EP-004-V04) Columns, lenient reading and answer: see section 6. The use case has the marker `@RequiresPermission(Permission.DRIVER_SELF)`. Each item has its own transaction, so one bad item does not refuse the others.
  - `reported_by` is the logged-in user. `driver_user_id` is the same user, but empty for reason `OWNER_UNKNOWN`.
  - (corrected: EP-004-V05) The work item has `source_ref_type = 'UndeliveredEvent'` and the event ID as `source_ref_id`. `UndeliveredEventReceived` and `UndeliveredEventResolved` are new records in `shared.events.execution`; `DataAnomalyDetected` is not reused, because its items refer to a stored `DriverEvent`.
  - (corrected: EP-004-V03) `ProcessDriverEventsBatchUseCase` and `BackfillEventsUseCase` resolve the open row when they store the same event ID.
  - (corrected: EP-004-V12) Both listeners in `dispatch` (open and close) and the guard in `CloseWorkItemUseCase` belong to this task, because TC-102-I4 needs them. If the event was resolved by the batch, the actor is the driver: do not write the driver into `assignee_user_id`.
  - (corrected: EP-004-V16) Tab 5 is changed by EP-004-T01 and EP-004-T03 only, so that this task can run next to EP-004-T01.
  - Counter `tms.driver_events.undelivered` by reason, without event content.
  - (corrected: EP-004-V02; project owner, 2026-12-23) A handed-over `SOS_RAISED` opens a work item `SOS` / `CRITICAL` instead of `DATA_ANOMALY`, with the source reference of this task. The title contains the time of the button press (Vietnam time), or "time unknown". `SosEscalationJob` finds the item by its type without a change.
  - `notification` listens to `UndeliveredEventReceived` and, only for `SOS_RAISED`, notifies the same people as for `SosRaised` (`sosRecipients`, Đ-19) with priority `CRITICAL`. `SosRaised` is not reused, because it needs an incident. The item is finished with "dismiss" and a note, like other types that cannot be entered later.
  - (corrected: EP-004-V09; project owner, 2026-12-23) `LOCATION_SAMPLES`: the server confirms the ID, stores nothing, publishes nothing and only counts it.
  - New entry Đ-62 (or the next free number) in the errata for table, endpoint and events, and for the two decisions of 2026-12-23 (refused SOS, refused location samples).
- Tests: TC-102-U1, TC-102-U2, TC-102-I1, TC-102-I2, TC-102-I3, TC-102-I4, TC-102-I5, TC-102-I6, TC-102-I7 (section 8)
- Acceptance criteria:
  - [x] EP-004-T02-AC1: Every accepted event is visible as a work item within one minute
    - Exception agreed by the project owner on 2026-12-23 (EP-004-V09): `LOCATION_SAMPLES`
  - [x] EP-004-T02-AC2: The endpoint accepts any event the batch endpoint refuses, except invalid JSON

### EP-004-T03 · Driver app: hand over failed events and unblock logout

- Status: ACCEPTED
- Source: [ENG-103](../../improvement-plan/03-engineering-backlog.md#eng-103--driver-app-hand-over-failed-events-and-unblock-logout) · Driver, offline sync · size S · gate G1
- Priority: P1
- Depends on: EP-004-T01, EP-004-T02
- Files: `frontend/apps/driver/src/sync/syncEngine.ts`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/Logout.test.tsx`, `frontend/apps/driver/src/vi.ts`, `frontend/apps/driver/src/db/driverDb.ts`, `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/screens/SyncStatusBar.tsx`, `frontend/apps/driver/src/screens/UpdateRequiredScreen.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.tsx`, `frontend/apps/driver/src/sync/syncRetry.ts`, `frontend/apps/driver/src/session/sessionCache.ts`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/trips` (`localEffects.ts`, `tripStore.ts`, `tripActions.ts`, `photoRetake.ts`), `frontend/e2e/driver-offline-sync.spec.ts`, `docs/05-ung-dung-tai-xe.md`
- Description: One refused event blocks logout for ever.
- Implementation: After each sync, send `REJECTED` and `QUARANTINED` events of the current user to the new endpoint. Delete the local copy and its photos only for IDs that the server confirmed. Upload photos first, if possible. Tell the driver "sent to the office for checking". Logout is blocked only while events wait for the network.
  - (corrected: EP-004-V01) An event with a recoverable photo (`PHOTO_*`) is reported to the office at once, but stays on the phone, so that the driver can still take the photo again. It is marked as reported and not sent twice. It is deleted at logout, after the driver confirmed that the photo is given up, or when the batch accepts it.
  - (corrected: EP-004-V01) Deleting a `QUARANTINED` event writes a small entry into `handedOver` in the same transaction (type, trip, stop, task, time, payload needed for the display). `localEffects.ts`, `tripStore.ts` and `tripActions.ts` read it together with the queue, so finished work does not look open again. The entry goes away with its trip and at logout. A `REJECTED` event has no effect on the phone today and needs no entry.
  - (corrected: EP-004-V10) Pressing logout starts one run without waiting times. Events of the user that the server answered but did not accept, including SOS, are then handed over with reason `NOT_ACCEPTED`. A temporary error, 401 or no answer means "waiting for the network": logout stays blocked and the text says why. The check exists twice, in `App.tsx` and `DriverHomeScreen.tsx`; both use the same function.
  - (corrected: EP-004-V15) The run stops after three single events with an error, and behind an event whose photo waits. The events after that point were never sent. If the run ends without a temporary error, the whole rest of the queue is therefore handed over as `NOT_ACCEPTED`.
  - (corrected: EP-004-V20) The run must tell how it ended; an empty `SyncRunSummary` is not enough. The rest is handed over only after a run that really worked through the queue:
    - Another run or tab holds the lock: today `syncNow` returns at once without doing anything. The logout run waits for the lock instead. The handover happens inside the same lock.
    - The server asks for an update (`upgradeRequired`): hand over nothing and keep the queue; the update screen appears as today.
    - The first error 500 for a batch: the logout run isolates single events at once and does not wait for the third attempt, so that one bad event does not send up to 49 good ones to the office.
    - More than 50 events: several requests to the intake; each deletes only its confirmed IDs.
    - (corrected: EP-004-V23; project owner, 2026-12-23) The intake answers with an error of the kinds `REFUSED` or `SERVER_ERROR` (except 404), or does not confirm every ID: logout is allowed. Unconfirmed events and their photos stay on the phone with their owner and status, and are handed over after the next login of this driver. Before logout the app says how many events stay on the phone; if one is an SOS, it also shows the duty number. Temporary errors and no answer still block logout; 401 ends the session as today.
    - (corrected: EP-004-V24) The batch answers without a result for any of its events: today the run ends there. The logout run treats this like an error 500 and isolates single events.
  - (corrected: EP-004-V15) If the address request for a photo gets `SERVER_ERROR`, the driver is asked to give up the photo, as for `PHOTO_*`; after that the event is handed over without it. Errors of the storage itself are temporary and keep the block. Location samples that are still in the queue at logout after such a run are deleted and counted.
  - The server reason of a `REJECTED` event is stored on the event and sent as `reasonCode`; today it is dropped (`syncEngine.ts:600`).
  - `handleEndShift` reads the refusal of `SHIFT_ENDED` from the queue after the sync (`App.tsx:187`). The engine must return the refused events of a run, because the handover may already have removed them.
  - (corrected: EP-004-V09; project owner, 2026-12-23) Refused or quarantined `LOCATION_SAMPLES` are not handed over. The phone deletes them and sends only their number and the reason to `client-logs`, without coordinates. Samples that still wait for the network, or that are kept for another attempt because they overtook the queue, are not affected.
  - After the handover of a refused SOS the message with the duty number stays visible (Đ-19).
  - (corrected: EP-004-V11) The engine keeps an SOS as `PENDING` when the server refuses it by rule and a `TRIP_STARTED` is still on the phone, for example because its photo is lost. Such an SOS is reported to the intake at once, directly after the refusal and before photos are uploaded. It is marked as reported, stays on the phone and is still tried in the batch. If the batch accepts it later, the first work item is closed and the normal SOS item is opened. A second alarm is accepted; a missing one is not.
  - (corrected: EP-004-V18) The same applies to every other answer of the server that is not an acceptance: `REJECTED` with `INTERNAL_ERROR`, an HTTP error of the kinds `REFUSED` and `SERVER_ERROR`, or an answer without a result for the SOS. The engine keeps such an SOS as `PENDING` whether or not a `TRIP_STARTED` is on the phone, so without this rule the office would hear of it only at logout. `reasonCode` is the server reason or `HTTP_<status>`. Only `TRANSIENT`, `UNAUTHORIZED` and no answer are not reported. If the intake does not confirm, the SOS is not marked and is reported again with its next attempt.
  - (corrected: EP-004-V22) One rule replaces the conditions of the two points above: every SOS that the server answered but did not accept is reported directly after that answer, before photos and before any other event. The reason does not matter, nor whether a `TRIP_STARTED` or another event is on the phone. Two cases were missing:
    - The SOS is refused by rule, no `TRIP_STARTED` is on the phone, but an earlier event blocks the queue (photo waits, batch answers 500 or 503). The engine settles the refusal only when the SOS is at its place in the queue, so it stays `PENDING` and would not be reported.
    - The answer has `upgradeRequired`. The engine stops and the update screen, which shows no duty number, replaces everything. Before that, every waiting SOS is tried once and reported if it was not accepted. The rule "hand over nothing" of EP-004-V20 is only for the other events.
    - If the SOS becomes `REJECTED` later, the normal handover sends it again with the same ID, which adds nothing, and deletes it after the confirmation. `reasonCode` is `NO_RESULT` if the answer has no result for the SOS.
  - (corrected: EP-004-V26) The update screen does not end the work on an SOS. It also appears without any run of the engine, when `bootstrap` answers 426 at the start of the app, and a try before the screen can fail.
    - While the update screen is shown and an SOS of the logged-in driver is on the phone, the app keeps sending it every 20 seconds and reports it by the rule of EP-004-V22, until the batch accepts it or the intake confirms it. The batch endpoint also processes events of an old app (Đ-03). Nothing else is sent or handed over in this state.
    - `resolveSession` calls `claimLocalTrips` directly after `/me`, before `bootstrap`. Otherwise the owner is not set when `bootstrap` answers 426, and the mark of EP-004-V17 would stop the SOS.
    - The screen shows the duty number while such an SOS is on the phone, and after its handover until the driver confirms (Đ-19).
    - (corrected: EP-004-V28) The same applies after the batch accepted the SOS: the answer of an old app has `upgradeRequired`, so the update screen replaces the message on the home screen at once. "SOS sent, not yet confirmed by the driver" is therefore kept in `meta`, not only in the state of `EmergencyBar`. The duty number gets its own entry in `meta` (tab 5, "SOS"), which `forgetSession` does not delete. The saved session is not enough: it is gone after the end of a session, and with 426 no new one is saved.
  - (corrected: EP-004-V27) An error 426 of any request in a run, for example the address request for a photo, counts as `upgradeRequired`, not as `SERVER_ERROR`. Events that can be sent are still sent in this run. Then the update screen appears; the driver is not asked to give up a photo, and nothing except an SOS is handed over.
- Tests: TC-103-U1, TC-103-U2, TC-103-U3, TC-103-U4, TC-103-U5, TC-103-U6, TC-103-U7, TC-103-U8, TC-103-U9, TC-103-U10, TC-103-U11, TC-103-U12, TC-103-U13, TC-103-U14, TC-103-E1 (section 8)
- Acceptance criteria:
  - [x] EP-004-T03-AC1: While the phone is online there is no state in which logout stays blocked for more than one sync run

### EP-004-T04 · Office screen for undelivered driver events

- Status: ACCEPTED
- Source: [ENG-104](../../improvement-plan/03-engineering-backlog.md#eng-104--office-screen-for-undelivered-driver-events) · Dispatch · size M · gate G1
- Priority: P1
- Depends on: EP-004-T02, EP-004-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application`, `backend/src/main/java/vn/anlogistics/tms/execution/web`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application` (`WorkItemViews.java`), `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `frontend/apps/admin/src/features/dispatch/backfillForm.ts`, `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx`, `frontend/apps/admin/src/features/dispatch/BackfillDialog.tsx`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `docs/04-api-su-kien.md`
- Description: The office needs the content of a failed event in order to enter it or dismiss it.
- Implementation: Read endpoint for one undelivered event, and an action to resolve it as `ENTERED` or `DISMISSED` with a note. In the work item panel show action name, time, stop and reason, with "enter now", which opens the existing later-entry dialog filled in, and "dismiss".
  - (corrected: EP-004-V03) The dialog sends the original event ID. The driver's copy can then never be counted a second time (BR-15), and the server resolves the row in the same transaction as the later entry. `resolve` with `ENTERED` is accepted only if `driver_events` holds this ID.
  - (corrected: EP-004-V05) "Enter now" is offered only for the types of `BackfillPolicy` with a known trip. All other events (for example `SHIFT_ENDED`, `TRIP_ACCEPTED`, `INCIDENT_REPORTED`, unknown types, no trip) show their content and are finished with "dismiss" and a required note.
  - (corrected: EP-004-V14) `BackfillPolicy` allows `TASK_ISSUE_REPORTED`, but the dialog cannot build it: it has no fields for issue type and quantities. For this type the dialog shows issue type, reason and quantities read-only and sends the original payload. The handler replaces the photos with the document photos. If the server refuses it again, "dismiss" remains.
  - (corrected: EP-004-V21) `BackfillPolicy` also demands who loaded or unloaded (`handledBy`) for `TASK_ISSUE_REPORTED`, but `stopsMissingHandledBy` checks only tasks with the result `DONE`. The check must include this type. The recipient name stays editable, because a missing name can be the reason of the refusal. The original `deviceTime` is sent with its seconds, unless the user changes the time.
  - The dialog keeps reason and document photo as required (BR-18). Photos of the driver that reached S3 are offered as document photos (JPEG only, no signatures); photos that are missing are named (EP-003-T04-AC2). The server checks this with `FileStorage.headObject`.
  - A resolution publishes `UndeliveredEventResolved`; the listener of EP-004-T02 closes the work item. The general "close" button is hidden for these items.
- Tests: TC-104-U1, TC-104-U2, TC-104-U3, TC-104-I1, TC-104-I2, TC-104-E1 (section 8)
- Acceptance criteria:
  - [x] EP-004-T04-AC1: The office can finish every undelivered event without a developer

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-101-U1` Upgrade from version 1 with 200 events, photos and a known owner keeps everything | unit | EP-004-T01 | here |
| `TC-101-U2` Upgrade without an owner quarantines, never sends | unit | EP-004-T01 | here |
| `TC-101-U3` `T-09`: driver B logs in; events of A are not sent; A logs in again and they are sent in order | unit | EP-004-T01 | here |
| `TC-101-U4` The session changes during a run: no further request is sent; counters, SOS, photos and local effects of B ignore events of A | unit | EP-004-T01 | here |
| `TC-101-U5` B can log out while events of A wait; the events of A stay | unit | EP-004-T01 | here |
| `TC-101-U6` After `forgetSession` and before `claimLocalTrips` nothing is sent, also not by a second engine on the same database | unit | EP-004-T01 | here |
| `TC-101-E1` Two drivers on one phone, offline events of the first (extend `driver-offline-sync.spec.ts`) | e2e or manual | EP-004-T01 | CI, staging or device |
| `TC-102-U1` Mapping, size limit and location removal | unit | EP-004-T02 | here |
| `TC-102-U2` Items without type or time, with unknown fields, with a wrong ID, with U+0000 and from an old app are accepted with 200, not 426; `location` is never stored | unit | EP-004-T02 | here |
| `TC-102-I1` Sent twice: one row, one work item | integration | EP-004-T02 | CI |
| `TC-102-I2` An event that already exists in `driver_events` creates no work item | integration | EP-004-T02 | CI |
| `TC-102-I3` Permission matrix for the new endpoint | integration | EP-004-T02 | CI |
| `TC-102-I4` The batch accepts an event after its handover: the row is `ENTERED` and the work item is closed | integration | EP-004-T02 | CI |
| `TC-102-I5` A refused SOS opens one `SOS` / `CRITICAL` item, notifies handlers and the duty list, and escalates once when nobody takes it; a repeat adds nothing | integration | EP-004-T02 | CI |
| `TC-102-I6` `LOCATION_SAMPLES` is confirmed, but creates no row and no work item | integration | EP-004-T02 | CI |
| `TC-102-I7` "Resolved" is processed before "received": no open work item is left; the general close is refused for an open one. "Resolved" also closes the item when the marker of "received" was already deleted | integration | EP-004-T02 | CI |
| `TC-103-U1` Confirmed IDs are deleted, others stay | unit | EP-004-T03 | here |
| `TC-103-U2` Logout is possible right after the handover, and refused while offline | unit | EP-004-T03 | here |
| `TC-103-U3` An event with a lost photo is reported once, stays on the phone, and is sent normally after the photo was taken again | unit | EP-004-T03 | here |
| `TC-103-U4` After the handover of a quarantined event and a pull of trips the finished stop still looks finished | unit | EP-004-T03 | here |
| `TC-103-U5` Logout with an SOS or event that the server answers with 500 is possible after one run; with 503 it stays blocked; a refused end of shift is still shown | unit | EP-004-T03 | here |
| `TC-103-U6` Refused location samples are deleted, not handed over, and the log line has no coordinates; waiting samples stay | unit | EP-004-T03 | here |
| `TC-103-U7` The photo of `TRIP_STARTED` is lost and an SOS is refused with `SHIFT_REQUIRED`: the SOS is reported once at once, stays on the phone and is sent after the photo was taken again | unit | EP-004-T03 | here |
| `TC-103-U8` Logout with ten events while the batch answers 500, and with a photo whose address request answers 500: possible after one run; with a storage error it stays blocked | unit | EP-004-T03 | here |
| `TC-103-U9` No `TRIP_STARTED` on the phone, and the server answers an SOS with `INTERNAL_ERROR`, 500 or 400: it is reported once in the same run and stays `PENDING`; after 503 or no answer it is not reported; an unconfirmed report is repeated | unit | EP-004-T03 | here |
| `TC-103-U10` Logout while another run holds the lock waits for it; with `upgradeRequired` nothing is handed over; one event with 500, or without a result, among ten: only this one is handed over; 60 events need two requests | unit | EP-004-T03 | here |
| `TC-103-U11` No `TRIP_STARTED` on the phone, the photo of an earlier event cannot be uploaded, and an SOS is refused with `SHIFT_REQUIRED`: it is reported once, before the photo is tried. With `upgradeRequired` two waiting SOS are both tried and the refused ones reported before the update screen appears | unit | EP-004-T03 | here |
| `TC-103-U12` The intake answers 500 or confirms only some IDs: logout is possible after one run with a notice, unconfirmed events and photos stay, driver B does not send them, and they are handed over after the next login of A; with 503 logout stays blocked | unit | EP-004-T03 | here |
| `TC-103-U13` The app starts, `bootstrap` answers 426 and an SOS waits: the update screen shows the duty number, the SOS is sent and, if refused, reported once; after 503 it is tried again after 20 seconds; other events, and an SOS of another driver, are not sent. The number is also shown when the session had ended before, and after the batch accepted the SOS, until the driver confirms | unit | EP-004-T03 | here |
| `TC-103-U14` Logout from an old app while the address request for a photo answers 426: the update screen appears, the driver is not asked to give up the photo, event and photo stay, nothing is handed over | unit | EP-004-T03 | here |
| `TC-103-E1` A refused event, then logout, in `frontend/e2e/driver-offline-sync.spec.ts` | e2e or manual | EP-004-T03 | CI, staging or device |
| `TC-104-U1` Component test for both actions and for an event without a stop | unit | EP-004-T04 | here |
| `TC-104-U2` The dialog sends the original event ID and names missing photos | unit | EP-004-T04 | here |
| `TC-104-U3` For `TASK_ISSUE_REPORTED` the dialog sends the original issue type, quantities and time, and asks for `handledBy` if the stop has none | unit | EP-004-T04 | here |
| `TC-104-I1` Resolve, resolve twice, other company, permission matrix | integration | EP-004-T04 | CI |
| `TC-104-I2` Later entry with the original ID resolves the row and closes the work item; the driver's copy then gets `DUPLICATE`; the general close is refused | integration | EP-004-T04 | CI |
| `TC-104-E1` From a refused event on the phone to a completed stop in the office | e2e or manual | EP-004-T04 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED | The design may not fit | Done in rounds 1 to 6 |
| An old SOS (phone was offline for hours) also alerts everybody; the title shows the time of the button press | ASSUMED | Unneeded alarm | Decided by the project owner on 2026-12-23 (EP-004-V02) |
| At the upgrade, `tripsOwner` is the author of all queued events | ASSUMED | Old events of a colleague get the wrong name. No phone is in productive use yet | Release before the pilot |
| Events of a driver who never logs in on that phone again stay there; only their number is visible | ASSUMED | The office does not learn of them. EP-004-T01-AC1 forbids sending them | Project owner, if the pilot shows the case |
| ENG-102 is on the server before ENG-103 is on phones | ASSUMED | The app would call an endpoint that does not exist | Release order |
| If the intake itself fails, the driver may log out and the events wait on the phone until the next login of this driver | ASSUMED | The office learns of them later, or not at all if the driver never uses this phone again | Decided by the project owner on 2026-12-23 (EP-004-V23) |

## 10. Implementation Progress

- Branch: `feat/DRV-09-ENG-101-event-handover`, created from the local commits of EP-001 to EP-003 (dc6be67)
- Changed files, committed locally in 42b32aa, 722d216 and 2256d35:
  - T01: `frontend/apps/driver/src` (`db`, `session`, `sync`, `trips`, `screens`, `App.tsx`, `vi.ts`), `frontend/e2e/driver-offline-sync.spec.ts`, `docs/05-ung-dung-tai-xe.md`
  - T02: `backend/src` (`execution`, `dispatch`, `notification`, `shared/events/execution`, migration `V202612231000`), `api/openapi.yaml`, `schema.d.ts`, tabs 3, 4, 7, Đ-62
  - T03: `frontend/apps/driver/src` (`sync/handover.ts`, `sync/syncEngine.ts`, `trips/sosNotice.ts`, `db`, `session`, `screens`, `App.tsx`, `vi.ts`, tests), e2e spec, tab 5
  - T04: `execution/application/{Get,Resolve}UndeliveredEventUseCase.java`, `execution/web/UndeliveredEventController.java`, `UndeliveredEventStore.java`, `BackfillPolicy.java`, `WorkItemViews.java`, `api/openapi.yaml`, `schema.d.ts`, `frontend/apps/admin/src/features/dispatch`, e2e spec, tab 4, Đ-62
- Blockers: -
- Correction of EP-004-R01, R02, R03 and R08: commit 3e5e543, pushed. Pull request: https://github.com/anhduc3820/an-logistics/pull/115 (EP-001 to EP-004)
- Next action: None in this plan. After pull request 115 is merged, set ENG-101 to ENG-104 in the backlog from `IN_REVIEW` to `DONE`, when the dependency ENG-009 is `DONE` too. EP-004-V30 (upgrade on real phones) stays a condition for the release to phones

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-23 | EP-004-T01 | `npx vitest run --coverage` in `frontend/apps/driver` | PASS | 187 passed, thresholds met; includes TC-101-U1 to U6 (`db/queueOwner.test.ts`, `App.test.tsx`) |
| 2026-12-23 | EP-004-T01 | `npx tsc --noEmit -p .` and `npx eslint src` in `frontend/apps/driver` | PASS | No output |
| 2026-12-23 | EP-004-T01 | Playwright `driver-offline-sync.spec.ts`, TC-101-E1 | CI_PENDING | Test is listed by Playwright, not executed here |
| 2026-12-23 | EP-004-T02 | `./mvnw test -Dtest='UndeliveredEvent*Test,ReportUndelivered*Test,CloseWorkItemUseCaseTest,TripNotificationListenerTest,ProcessDriverEventsBatchUseCaseTest,DriverEventItemReaderTest,ArchitectureRulesTest,ModularityTests,UseCaseRulesTest'` | PASS | 104 passed; TC-102-U1, U2 |
| 2026-12-23 | EP-004-T02 | `./mvnw test -Dtest=DriverEventItemReaderTest` | PASS | 14 passed, with the contract test of the new request |
| 2026-12-23 | EP-004-T02 | All migrations, insert, repeat and close statements in a throwaway `postgis/postgis:18-3.6` | PASS | One row after a repeat, no `DELETE` right for `tms_app` |
| 2026-12-23 | EP-004-T02 | `UndeliveredEventsIT` (TC-102-I1, I2, I4 to I7), `EndpointPermissionIT` (TC-102-I3), `OpenApiExportIT` | CI_PENDING | `api/openapi.yaml` was written by hand; CI compares it with the export |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/sync/handover.test.ts` before the change | FAIL | 34 failed, as expected before the code existed |
| 2026-12-23 | EP-004-T03 | `npx vitest run --coverage` in `frontend/apps/driver` | PASS | 27 files, 231 passed, thresholds met; TC-103-U1 to U14, with TC-103-U13 for EP-004-V28 |
| 2026-12-23 | EP-004-T03 | `npx tsc --noEmit -p .` and `npx eslint src` in `frontend/apps/driver` | PASS | No findings |
| 2026-12-23 | EP-004-T03 | Playwright `driver-offline-sync.spec.ts`, TC-103-E1 | CI_PENDING | Extends the test of TC-009-E1 |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/sync/handover.test.ts` before the change | PASS | Same command after the change: 35 passed |
| 2026-12-23 | EP-004-T04 | `./mvnw test -Dtest='OfficeUndeliveredEventUseCasesTest,...'` with the architecture rules | PASS | 94 passed; the new class did not compile before the code existed |
| 2026-12-23 | EP-004-T04 | `npx vitest run --coverage` in `frontend/apps/admin` | PASS | 24 files, 108 passed; TC-104-U1 to U3 in `undelivered.test.tsx` |
| 2026-12-23 | EP-004-T04 | Read and resolve statements in a throwaway `postgis/postgis:18-3.6` | PASS | Other company, stale version and second resolution change nothing |
| 2026-12-23 | EP-004-T04 | `./mvnw -B verify -DskipITs` in `backend` | PASS | 1000 tests, 0 failures |
| 2026-12-23 | EP-004-T04 | `pnpm verify` in `frontend` | PASS | admin 108, driver 231 passed; both apps built |
| 2026-12-23 | EP-004-T04 | `UndeliveredEventsIT` (TC-104-I1, I2), `EndpointPermissionIT`, `OpenApiExportIT` | CI_PENDING | `api/openapi.yaml` was written by hand |
| 2026-12-23 | EP-004-T04 | Playwright `driver-offline-sync.spec.ts`, TC-104-E1 | CI_PENDING | Listed by Playwright, not executed here |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/sync/handover.test.ts` (EP-004-R02, then R01), before the correction | FAIL | 2 failed, then 3 failed, for the expected reason |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/sync/handover.test.ts` (EP-004-R02, then R01), before the correction | PASS | Same tests after the correction: 42 passed |
| 2026-12-23 | EP-004-T03 | `npx vitest run --coverage` in `frontend/apps/driver` | PASS | 238 passed, thresholds met |
| 2026-12-23 | EP-004-T02 | `./mvnw test -Dtest=ReportUndeliveredEventsUseCaseTest` | PASS | 14 passed; did not compile before the correction |
| 2026-12-23 | EP-004-T02 | `replaceOpenContent` statement in a throwaway `postgis/postgis:18-3.6` | PASS | Changes the row only for new content, the same reporter and company, and `OPEN` |
| 2026-12-23 | EP-004-T02 | `UndeliveredEventsIT.changedContentReplacesTheOpenRowOnlyForTheSameDriver` | CI_PENDING | New for EP-004-R02 |
| 2026-12-23 | EP-004-T04 | `npx vitest run` in `frontend/apps/admin` | PASS | 109 passed, with a new test for EP-004-R03 |
| 2026-12-23 | EP-004-T04 | `./mvnw -B verify -DskipITs` in `backend` | PASS | 1003 tests, 0 failures, after the corrections |
| 2026-12-23 | EP-004-T04 | `pnpm -r typecheck`, `pnpm -r lint`, `pnpm -r build` in `frontend` | PASS | One known lint warning; the parts of `pnpm verify` run separately |
| 2026-12-23 | EP-004-T03 | `npx vitest run` in `frontend/apps/driver`, twice (review round 2) | PASS | 238 passed each time |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/App.handover.test.tsx` | FAIL | TC-103-U13 failed in 4 of 6 runs of this file alone (EP-004-R08); a test defect, see the review |
| 2026-12-23 | EP-004-T02 | `./mvnw test -Dtest='ReportUndeliveredEventsUseCaseTest,OfficeUndeliveredEventUseCasesTest,ArchitectureRulesTest,ModularityTests,UseCaseRulesTest'` | PASS | 66 passed (review round 2) |
| 2026-12-23 | EP-004-T04 | `npx vitest run src/features/dispatch/undelivered.test.tsx` in `frontend/apps/admin` | PASS | 17 passed (review round 2) |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/App.handover.test.tsx` | PASS | 15 of 15 runs with 5 passed after the correction of EP-004-R08; directly before it 9 of 12 runs failed |
| 2026-12-23 | EP-004-T03 | `pnpm verify` in `frontend` | PASS | admin 109, driver 238 passed; both apps built; one known lint warning |
| 2026-12-23 | EP-004-T04 | `./mvnw -B verify -DskipITs` in `backend` | PASS | 1003 tests, 0 failures, BUILD SUCCESS |
| 2026-12-23 | EP-004-T03 | `npx vitest run src/App.handover.test.tsx` | PASS | 10 of 10 runs in review round 3 |
| 2026-12-23 | EP-004-T02 | `UndeliveredEventsIT.changedContentReplacesTheOpenRowOnlyForTheSameDriver` | PASS | [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906697) on 3e5e543 |
| 2026-12-23 | EP-004-T04 | `UndeliveredEventsIT` (TC-104-I1, I2), `EndpointPermissionIT`, `OpenApiExportIT` | FAIL | TC-104-I1 and the permission matrix passed; TC-104-I2 gets 400 (EP-004-R10, [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906697)); order in `api/openapi.yaml` (EP-004-R11, [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906720)); 3e5e543 |
| 2026-12-23 | EP-004-T02 | `UndeliveredEventsIT` (TC-102-I1, I2, I4 to I7), `EndpointPermissionIT` (TC-102-I3), `OpenApiExportIT` | PASS | All TC-102 tests passed in [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906697) and [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906720) on 3e5e543; both jobs are red only for EP-004-T04 |
| 2026-12-23 | EP-004-T04 | `./mvnw spotless:check test -Dtest='DriverEventItemReaderTest,OfficeUndeliveredEventUseCasesTest,ArchitectureRulesTest'` | PASS | After the correction of EP-004-R10; `UndeliveredEventsIT` compiles |
| 2026-12-23 | EP-004-T04 | `pnpm -r typecheck` in `frontend` | PASS | With the regenerated `schema.d.ts` (EP-004-R11) |
| 2026-12-23 | EP-004-T04 | `UndeliveredEventsIT` (TC-104-I1, I2), `EndpointPermissionIT`, `OpenApiExportIT` | CI_PENDING | After the corrections of EP-004-R10 and R11, pull request 115 |
| 2026-12-23 | EP-004-T01 | Playwright `driver-offline-sync.spec.ts`, TC-101-E1 | FAIL | EP-004-R12, [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477812) on 3330144 |
| 2026-12-23 | EP-004-T01 | Playwright `driver-offline-sync.spec.ts`, TC-101-E1 | CI_PENDING | After the correction of EP-004-R12 |
| 2026-12-23 | EP-004-T03 | Playwright `driver-offline-sync.spec.ts`, TC-103-E1 | FAIL | EP-004-R12, [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477812) on 3330144 |
| 2026-12-23 | EP-004-T03 | Playwright `driver-offline-sync.spec.ts`, TC-103-E1 | CI_PENDING | After the correction of EP-004-R12 |
| 2026-12-23 | EP-004-T04 | Playwright `driver-offline-sync.spec.ts`, TC-104-E1 | FAIL | EP-004-R12, [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477812) on 3330144 |
| 2026-12-23 | EP-004-T04 | Playwright `driver-offline-sync.spec.ts`, TC-104-E1 | CI_PENDING | After the correction of EP-004-R12 |
| 2026-12-23 | EP-004-T01 | `npx vitest run` in `apps/driver` | PASS | 27 files, 238 tests; with the field name of the contract in the mock data 6 of them failed before the correction |
| 2026-12-23 | EP-004-T01 | Built app in Chrome against a mock API with the real answer of `/me` | PASS | Before: no request for trips after login or "Đồng bộ ngay". After: both ask for the trips |
| 2026-12-23 | EP-004-T04 | `UndeliveredEventsIT` (TC-104-I1, I2), `EndpointPermissionIT`, `OpenApiExportIT` | PASS | 12 of 12, 936 and 1, contract file equal, oasdiff passed: [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477957), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477870) on 3330144; no backend change since |
| 2026-12-23 | EP-004-T01 | Playwright `driver-offline-sync.spec.ts`, TC-101-E1 | PASS | 20 of 20 at the first attempt, [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) on ebb76f0 |
| 2026-12-23 | EP-004-T03 | Playwright `driver-offline-sync.spec.ts`, TC-103-E1 | PASS | 20 of 20 at the first attempt, [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) on ebb76f0 |
| 2026-12-23 | EP-004-T04 | Playwright `driver-offline-sync.spec.ts`, TC-104-E1 | PASS | 20 of 20 at the first attempt, [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) on ebb76f0 |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-004-V01 | CRITICAL | CLOSED | Handover with delete destroyed the photo recovery of EP-003 and made finished work look open |
| EP-004-V02 | CRITICAL | CLOSED | A refused SOS would have reached the office only as a `NORMAL` anomaly. Owner, 2026-12-23: `SOS` / `CRITICAL` with push and escalation |
| EP-004-V03 | MAJOR | CLOSED | An event handed over and later applied or entered could be counted twice or leave an open item |
| EP-004-V04 | MAJOR | CLOSED | Table and request could not hold every refused event; `reason_code` had no source |
| EP-004-V05 | MAJOR | CLOSED | Nothing connected work item and undelivered event; many types cannot be entered later |
| EP-004-V06 | MAJOR | CLOSED | Owner filter was planned only for sending; session change during a run and logout were not covered |
| EP-004-V07 | MAJOR | CLOSED | The named retention does not exist; handling of coordinates was unclear |
| EP-004-V08 | MINOR | CLOSED | File lists lacked migration, contract, permission test, screens and specification |
| EP-004-V09 | MAJOR | CLOSED | Refused location samples would have opened useless work items. Owner, 2026-12-23: the phone deletes them and logs only the count |
| EP-004-V10 | MAJOR | CLOSED | EP-004-T03-AC1 was not reachable while the server answers 500 |
| EP-004-V11 | CRITICAL | CLOSED | An SOS refused while `TRIP_STARTED` is stuck on the phone would not have reached the office |
| EP-004-V12 | MAJOR | CLOSED | "Resolved" before "received" would have left a work item open for ever |
| EP-004-V13 | MAJOR | CLOSED | The guard on close needed data that `dispatch` may not read |
| EP-004-V14 | MAJOR | CLOSED | The later-entry dialog cannot build `TASK_ISSUE_REPORTED` |
| EP-004-V15 | MAJOR | CLOSED | Logout stayed blocked for events behind a failed event or a waiting photo |
| EP-004-V16 | MINOR | CLOSED | Row not resolved on `DUPLICATE`; unknown fields could hold coordinates; file lists; tab 5 in two parallel tasks |
| EP-004-V17 | MINOR | CLOSED | A second tab could send during the login of another driver |
| EP-004-V18 | CRITICAL | CLOSED | An SOS that the server answers with an internal or HTTP error would reach the office only at logout |
| EP-004-V19 | MAJOR | CLOSED | After 30 days the marker is gone, and "resolved" would no longer close the work item |
| EP-004-V20 | MAJOR | CLOSED | The logout run did not define its end: busy lock, required update or one error 500 would hand over a healthy queue |
| EP-004-V21 | MINOR | CLOSED | The dialog did not ask for `handledBy` for `TASK_ISSUE_REPORTED` |
| EP-004-V22 | CRITICAL | CLOSED | An SOS refused by rule would stay unseen while an earlier event blocks the queue, or when the server asks for an update |
| EP-004-V23 | MAJOR | CLOSED | Logout stayed blocked while the intake itself fails, against EP-004-T03-AC1. Owner, 2026-12-23: logout allowed, events stay on the phone |
| EP-004-V24 | MINOR | CLOSED | A batch answer without results was not defined for the logout run |
| EP-004-V25 | MINOR | CLOSED | The intake accepts old apps, but Đ-03 lets only the batch do so; the exception was not named |
| EP-004-V26 | CRITICAL | CLOSED | On the update screen a waiting SOS is never sent, and the duty number is not visible |
| EP-004-V27 | MAJOR | CLOSED | In an old app, logout would ask the driver to give up a good photo, because 426 on the photo address counts as a server error |
| EP-004-V28 | MAJOR | CLOSED | On the update screen the duty number could be missing or disappear before the driver confirms. Condition: TC-103-U13 passes in EP-004-T03 |
| EP-004-V29 | MINOR | CLOSED | File list of EP-004-T03 lacked `syncRetry.ts`, `sessionCache.ts` and `EmergencyBar.tsx` |
| EP-004-V30 | MINOR | OPEN | NEEDS_VERIFICATION: upgrade of IndexedDB on real phones and with full storage. Condition: tried in EP-004-T01 with TC-101-E1 on a device, before the release to phones |
| EP-004-R01 | MAJOR | CLOSED | An event with `OWNER_UNKNOWN` is never handed over; it stays on the phone unseen |
| EP-004-R02 | MAJOR | CLOSED | A photo taken again after the report is lost if the event is refused afterwards |
| EP-004-R03 | MINOR | CLOSED | While the photo storage is down, the office can neither read nor dismiss an undelivered event |
| EP-004-R04 | MINOR | ACCEPTED_RISK | A dismissed event that is reported again with new content disappears. Project owner, 2026-12-23: accepted, because it is rare and opening the item again would change the approved design |
| EP-004-R05 | INFO | OPEN | "Enter now" is offered for a payload that was too large |
| EP-004-R06 | INFO | OPEN | The push message of a handed-over SOS has no time of the button press |
| EP-004-R07 | INFO | OPEN | Helper files outside the file lists; commits too large for one pull request |
| EP-004-R08 | MINOR | CLOSED | The first test TC-103-U13 fails at random when its file runs alone; the app itself is correct |
| EP-004-R09 | INFO | OPEN | An event without an owner whose photo is refused for good stays on the phone; the office already has it |
| EP-004-R10 | MINOR | CLOSED | TC-104-I2 sends `appVersion` and `tripId` to the later entry and gets 400; a test defect, but the flow is unproven on a real database |
| EP-004-R11 | MINOR | CLOSED | `api/openapi.yaml` was edited by hand: `UndeliveredPhoto` stands in another place than in the generated file; same content |
| EP-004-R12 | CRITICAL | CLOSED | The app read `userId` from `/api/v1/me`, the server sends `id`: no owner of the session was known, so the real app never synchronised after login. Unit tests had the same wrong name in their mock data |
| EP-004-R13 | INFO | OPEN | The answers of bootstrap and batch still have hand-written types; they match the contract today |
| EP-004-R14 | MINOR | ACCEPTED_RISK | Exception to EP-004-T03-AC1: logout stays blocked while the photo storage fails, on 429, or with an old server without the intake. Project owner, 2026-12-23: accepted, so that no photo or event is lost |

## 13. Final Acceptance

- [x] All tasks are ACCEPTED or dropped with agreement
- [x] Every acceptance criterion is VERIFIED
- [x] CI is green: https://github.com/anhduc3820/an-logistics/actions/runs/51355696489
- [x] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: project owner, 2026-12-23
