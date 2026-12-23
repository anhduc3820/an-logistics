# EP-004 - Verification

## Round 1 · 2026-12-23 · NEEDS_REVISION · commit b7704bb

Two CRITICAL findings, and two answers of the project owner are missing (V02, V09). The working tree with the uncommitted EP-003 was the basis for the driver app.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK; questions V02, V09 | Same wording as ENG-101 to ENG-104; BR-15, 16, 18, 19, 28, 30 and Đ-19 read |
| 2 Existing implementation | OK, extended | Section 3 of the plan, all rows now VERIFIED; one line reference moved by EP-003 |
| 3 Reuse | OK | No intake exists. Later entry is reused; `DataAnomalyDetected` does not fit (V05) |
| 4 Feasibility, architecture | Corrected (V05) | `execution` may call `dispatch`, not the reverse; the link back needs an event |
| 5 Database | Corrected (V04, V07) | Additive table; the previous version does not use it |
| 6 API | Corrected (V04, V05, V08) | Additive; `api/openapi.yaml` was missing |
| 7 Security, personal data | Corrected (V07) | Tab 7 keeps coordinates apart from events; permission tests are planned |
| 8 Transactions, failure | Corrected (V01, V03, V06, V10) | See findings |
| 9 Tests | Corrected | Nine tests added |
| 10 Criteria | T03-AC1 now reachable (V10); T02-AC1 depends on V09 | The source criteria are unchanged |
| 11 Tasks | Corrected (V08) | T04 follows T03, because TC-104-E1 needs the phone part |

### Findings

**EP-004-V01 · CRITICAL · FIXED** – T03 deletes every quarantined event right after the sync. (a) Since EP-003 an event with a lost photo waits in this state until the driver takes the photo again (`trips/photoRetake.ts`); the delete would remove this chance, and the proof of delivery is lost. (b) Pulled trips replace the local copy, and the effect of quarantined events is applied again from the queue (`driverDb.ts:45`, `localEffects.ts:217`, `tripStore.ts:38`). Without the event the finished stop looks open and the driver does the work twice. Correction: photo events are reported but stay; a small `handedOver` entry keeps the effect; TC-103-U3, TC-103-U4.

**EP-004-V02 · CRITICAL · OPEN** – `IncidentEventHandler` refuses an SOS without an open shift (`SHIFT_REQUIRED`). With this plan it is handed over and becomes a `DATA_ANOMALY` item of severity `NORMAL` (`WorkItemStore.openDataAnomaly`). Push and escalation react only to `SosRaised` and to items of type `SOS` (`TripNotificationListener`, `findWaitingSos`). An emergency would stand in the list like a wrong clock. EP-007-T01 removes this refusal, but EP-004 does not depend on it, and other causes remain. The specification says nothing about a refused SOS. **Question:** shall it open a work item `SOS` / `CRITICAL` with push and escalation as in Đ-19? Recommended: yes, with the time of the button press in the title, because it may be old.

**EP-004-V03 · MAJOR · FIXED** – An event can be applied after its handover (photo taken again, late answer). The plan covered only the opposite order. The office would enter it a second time, because `BackfillDialog` creates new event IDs (`backfillForm.ts`, `stableIds`). Correction: later entry uses the original ID, so BR-15 protects both ways, and storing the event resolves the row; TC-102-I4, TC-104-I2.

**EP-004-V04 · MAJOR · FIXED** – T02-AC2 demands every event that the batch refuses. The batch refuses items with missing type or time, unknown fields and wrong IDs (`DriverEventItemReader`), but the plan had no nullable columns and no lenient reading. A payload with U+0000 fails in `jsonb` and would fail here again. `reason_code` was a column, but the request had no such field, and the phone drops the server reason (`syncEngine.ts:600`). The mandatory columns `created_*` and `updated_*` were missing. Correction: section 6, TC-102-U2.

**EP-004-V05 · MAJOR · FIXED** – `WorkItemView` does not return its source reference, so the panel cannot find the event. Nothing closed the work item after `resolve`, and the general close would have left the event open for ever. `BackfillPolicy` allows nine types only, so "enter now" fails for the others. Correction: two additive fields, a `UndeliveredEventResolved` event, a guard on close, "dismiss" with note for all other types.

**EP-004-V06 · MAJOR · FIXED** – Only sending was filtered by owner. SOS, photos, lost photos, counters, local effects, overdue check and logout read the queue of all users (`App.tsx:259`, `driverDb.ts:172`). Colleague B could not log out because of events of A. A run that started for A goes on with the session of B, which breaks T01-AC1. Correction: owner in all queries, check before each request; TC-101-U4, TC-101-U5.

**EP-004-V07 · MAJOR · FIXED** – "Retention job of `driver_events`" does not exist: these rows have no limit, and `tms_app` has no `DELETE` right (tab 3). Coordinates in a table without time limit would break the 24 months of tab 7. Correction: no job; `location` is never stored.

**EP-004-V08 · MINOR · CLOSED** – Missing in the file lists: migration, `api/openapi.yaml`, generated client types, `WorkItemStore`, permission test of T04, `DriverHomeScreen.tsx`, tab 5, tab 7 and the errata.

**EP-004-V09 · MAJOR · OPEN** – `LOCATION_SAMPLES` can be refused or quarantined as well (`LocationSamplesEventHandler`). The content is only coordinates, which may not be stored here, and the office can do nothing with it. T02-AC1 still demands a work item. **Question:** may the phone delete refused location samples, with only a count in the log, as an exception to T02-AC1? Recommended: yes; vehicle positions from the tracker are not affected.

**EP-004-V10 · MAJOR · FIXED** – An SOS is never quarantined, and other events wait up to an hour when the server answers 500 (EP-003). They are `PENDING`, so logout stays blocked while online, against T03-AC1. Correction: logout starts one run without waiting times and hands over what the server answered but did not accept. Only 401, 429, 503 or no answer keeps the block; TC-103-U5.

### Not checked

- NEEDS_VERIFICATION: the upgrade of IndexedDB on real phones, and behaviour with full storage. Needs the device trials.
- NEEDS_VERIFICATION: photo access from the office. No screen shows proofs today; the plan names missing photos, and whether to display the stored ones is not part of the source.
- No test was run; the round read code and documents only.

### Answers after the round

2026-12-23, project owner in the chat: both recommendations are accepted. V02: a refused SOS opens `SOS` / `CRITICAL` with push and escalation. V09: refused location samples are deleted on the phone, only the count is logged; agreed exception to EP-004-T02-AC1. Both are written into the plan (T02, T03, TC-102-I5, TC-102-I6, TC-103-U6) and are now FIXED. Round 2 must confirm them.

## Round 2 · 2026-12-23 · NEEDS_REVISION · commit b7704bb

V01 to V07, V09 and V10 are confirmed and CLOSED; what they left open is a new finding. One of these is CRITICAL (V11), so a third round is needed, although every finding is corrected in the plan. No answer of the project owner is missing. The working tree with the uncommitted EP-003 was the basis.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | ENG-101 to ENG-104 compared again; the two decisions of 2026-12-23 are written into T02 and T03 |
| 2 Existing implementation | OK | `HEAD` is still b7704bb; the cited code of driver app, `execution`, `dispatch` and `notification` read again |
| 3 Reuse | Corrected (V12) | `WorkItemStore.closeBySourceRef` exists and is now named |
| 4 Feasibility, architecture | Corrected (V13) | `dispatch` may not call `execution` |
| 5 Database | OK | `work_items` allows `SOS`, `CRITICAL` and a free `source_ref_type`; no change of its table |
| 6 API | OK | Additive |
| 7 Security, personal data | Corrected (V16) | `DISPATCHER` has both `trip.backfill` and `workitem.handle`, so the same person can take and finish an item |
| 8 Transactions, failure | Corrected (V11, V12, V15, V17) | See findings |
| 9 Tests | Corrected | Five tests added |
| 10 Criteria | T03-AC1 now covers the whole queue (V15) | Source criteria unchanged |
| 11 Tasks | Corrected (V12, V16) | Closing listener moved to T02; T01 and T02 no longer share a file |

### Findings

**EP-004-V11 · CRITICAL · FIXED** – An SOS that is refused by rule becomes `REJECTED` only if no `TRIP_STARTED` is on the phone (`settleRefusedSos`, `syncEngine.ts:319-325`). With a lost start photo, `TRIP_STARTED` stays there as `QUARANTINED` (V01), the shift is not open, and `IncidentEventHandler` refuses the SOS with `SHIFT_REQUIRED`. The plan hands over only `REJECTED` and `QUARANTINED` events, so this SOS would stay `PENDING` and unseen until the photo is taken again or the driver logs out. This is the main case of the decision on V02. Correction: report it at once and keep it; TC-103-U7.

**EP-004-V12 · MAJOR · FIXED** – `EventRepublisher` repeats a failed listener after a minute or more, so "resolved" can be processed before "received". Then nothing is closed, the item is opened afterwards, and the general close is refused. Correction: one shared marker per undelivered event decides who came first. The closing listener was planned in T04, but TC-102-I4 of T02 needs it. `closeBySourceRef` also writes the actor as assignee, which would be the driver; TC-102-I7.

**EP-004-V13 · MAJOR · FIXED** – The close should be refused "while the undelivered event is open". `CloseWorkItemUseCase` in `dispatch` cannot know this state, because only `execution` may call `dispatch`. Correction: refuse by `source_ref_type`; with V12 an open item always belongs to an open row, except for the harmless race named in section 6.

**EP-004-V14 · MAJOR · FIXED** – `BackfillPolicy` allows `TASK_ISSUE_REPORTED`, but `buildEvents` in `backfillForm.ts` creates only `TASK_COMPLETED` and `TASK_FAILED`. "Enter now" would have turned a delivery with missing goods into a complete one. Correction: send the original payload; `StopIssueEventHandler` accepts it in later entry and uses the document photos; TC-104-U3.

**EP-004-V15 · MAJOR · FIXED** – The correction of V10 covered only events that the server answered. The engine stops after `MAX_PROBES` (3) single errors and before the first event with a waiting photo (`syncEngine.ts`, `runLockedSync`), so all later events were never sent and still blocked logout. An error 500 on the address request of a photo does the same. The list "401, 429, 503" also differed from `classifySyncError` (408, 502, 504). Correction: rules for the rest of the queue; TC-103-U8.

**EP-004-V16 · MINOR · CLOSED** – `DriverEventBatchEngine.processSingle` returns `DUPLICATE` before it calls the store, so "resolve when storing" was not enough. Unknown top-level fields could have put coordinates into the table. `WorkItemStore` was missing in T04 and `CloseWorkItemUseCase` in T02. Tab 5 was in the file lists of T01 and T02, which may run in parallel.

**EP-004-V17 · MINOR · CLOSED** – `resolveSession` calls `claimLocalTrips` only after two requests. Until then a second tab would send events of A with the session of B. Correction: mark in `meta`; TC-101-U6.

### Not checked

- NEEDS_VERIFICATION, unchanged: the upgrade of IndexedDB on real phones and with full storage (device trials).
- No test was run; the round read code and documents only.

## Round 3 · 2026-12-23 · NEEDS_REVISION · commit b7704bb

V11 to V15 are confirmed for the cases that they describe and are CLOSED. The code next to them showed four further gaps. One is CRITICAL (V18), so a fourth round is needed, although all are corrected in the plan. No answer of the project owner is missing. The working tree with the uncommitted EP-003 was the basis.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | ENG-101 to ENG-104 compared again; Đ-19, Đ-31, Đ-61 and tab 5 "SOS" read |
| 2 Existing implementation | OK | `HEAD` is still b7704bb; code cited by V11 to V15 read again |
| 3 Reuse | OK | Not repeated, except `closeBySourceRef` (closes only items that are not closed) |
| 4 Feasibility, architecture | OK | V13: the guard needs only `source_ref_type`, which `dispatch` owns |
| 5 Database | OK | Unchanged since round 2, not repeated |
| 6 API | OK | Unchanged since round 2, not repeated |
| 7 Security, personal data | OK | Only `DISPATCHER` has `workitem.handle` and `trip.backfill` (tab 7), so nobody can take an item without being able to finish it |
| 8 Transactions, failure | Corrected (V18, V19, V20) | See findings |
| 9 Tests | Corrected | TC-103-U9 and TC-103-U10 added; TC-102-I7 and TC-104-U3 extended |
| 10 Criteria | OK | Source criteria unchanged |
| 11 Tasks | OK | No new file, no new dependency |

### Findings

**EP-004-V18 · CRITICAL · FIXED** – V11 reports an SOS at once only if a rule refuses it while `TRIP_STARTED` is on the phone. `sendSos` returns `ERROR` for `REJECTED` with `INTERNAL_ERROR` and for every HTTP error (`syncEngine.ts:284-300`), and `settleRefusedSos` runs only for `RULE` (`:382`). The SOS then stays `PENDING` and is tried every 20 seconds (tab 5, "SOS"). Đ-61 gives `INTERNAL_ERROR` to errors that are not classified as temporary, so they can come back with every attempt. Any other event with this answer becomes `REJECTED` and is handed over at once; the SOS would have been the only one that waits until logout. The phone shows the duty number, but nobody in the office is alerted. Correction: report it for every answer that is not an acceptance, except temporary errors; TC-103-U9.

**EP-004-V19 · MAJOR · FIXED** – The correction of V12 lets "resolved" do nothing if its marker is new. `TechnicalTablesCleanupJob` deletes markers after 30 days (`:29`, `:53`; Đ-31). If the office resolves an event later than that, "resolved" counts as first, the item stays open, and the general close is refused (V13): nobody could ever close it, against T04-AC1. Correction: always close; TC-102-I7.

**EP-004-V20 · MAJOR · FIXED** – V15 hands over the whole rest "if the run ends without a temporary error". Three ends of a run do not mean that the server refused the rest. (a) `withLock` returns `null` when another run or tab holds the lock, and `syncNow` returns an empty summary (`syncEngine.ts:179-198`); the queue would be handed over and its local photos deleted although nothing was tried. (b) `upgradeRequired` ends the run after one batch (`:448-452`). (c) The first 500 for a batch ends the run, because isolation starts only at the third attempt (`syncRetry.ts`, `shouldIsolate`); one bad event would take up to 49 good ones along. An error of the intake itself was not covered either. Correction: defined ends of the run; TC-103-U10.

**EP-004-V21 · MINOR · CLOSED** – `BackfillPolicy.NEEDS_HANDLED_BY` contains `TASK_ISSUE_REPORTED`, but `stopsMissingHandledBy` in `backfillForm.ts` checks only results `DONE`. The later entry added by V14 would have been refused with `HANDLED_BY_REQUIRED` without a hint in the form. Correction: extend the check; TC-104-U3.

### Not checked

- NEEDS_VERIFICATION, unchanged: the upgrade of IndexedDB on real phones and with full storage (device trials).
- No test was run; the round read code and documents only.

## Round 4 · 2026-12-23 · NEEDS_REVISION · commit b7704bb

V18, V19 and V20 are confirmed for the cases that they describe and are CLOSED. The rule for the SOS still had two holes (V22, CRITICAL, corrected), so a fifth round is needed. One answer of the project owner is missing (V23). The working tree with the uncommitted EP-003 was the basis.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Question V23 | ENG-101 to ENG-103 compared again; Đ-03, Đ-19 and tab 5 "SOS" read |
| 2 Existing implementation | OK | `HEAD` is still b7704bb; `syncEngine.ts`, `syncRetry.ts`, `App.tsx`, `WorkItemStore.java`, `EventRepublisher.java` read |
| 3 Reuse | OK | Not repeated |
| 4 Feasibility, architecture | OK | Not repeated |
| 5 Database | OK | Not repeated |
| 6 API | Corrected (V25) | Tab 4, error table, line of 426 |
| 7 Security, personal data | OK | Not repeated |
| 8 Transactions, failure | V19 confirmed; corrected (V22, V24); V23 open | See findings |
| 9 Tests | Corrected | TC-103-U11 added; TC-102-U2 and TC-103-U10 extended |
| 10 Criteria | T03-AC1 not reachable in one state (V23) | Source criteria unchanged |
| 11 Tasks | OK | No new file, no new dependency |

### Confirmed

- **V18:** `sendSos` returns `ERROR` for the listed answers and keeps the SOS `PENDING` (`syncEngine.ts:284-300`); the plan now reports it. `classifySyncError` has exactly the four kinds that the plan names (`syncRetry.ts:5-22`).
- **V19:** `closeBySourceRef` changes only items that are not closed (`WorkItemStore.java:396-415`), so closing always is harmless. Listeners that run at the same time are safe: the second insert into `processed_events` waits for the first transaction (`ProcessedEvents.java:25-29`), and its update then sees the committed item. Automatic repeats end after ten attempts, one per minute (`EventRepublisher.java`), long before the marker is deleted.
- **V20:** The three ends exist as described (`syncEngine.ts:186-198`, `:408-411`, `:448-452`). If isolation starts at the first error 500, the existing halving finds the bad event, also when it is the first or the only one.

### Findings

**EP-004-V22 · CRITICAL · FIXED** – V11 covers a refusal by rule only if `TRIP_STARTED` is on the phone, V18 only refusals that are not by rule. (a) Refused by rule without `TRIP_STARTED`, for example because the server closed the idle shift: `settleRefusedSos` runs only when the SOS is first in `inOrder` (`syncEngine.ts:362-384`), and `inOrder` ends before the first event whose photo waits. With a storage error, or an earlier batch that answers 500 or 503, the SOS stays `PENDING`, is neither `REJECTED` nor reported, and nobody in the office is alerted. (b) With `upgradeRequired`, `sendSos` returns `null` before the refusal is settled (`:302-306`); `sendSosFirst` stops, so a second SOS is not even sent. `App.tsx` shows `UpdateRequiredScreen`, which has no duty number, and stops the engine, because the screen is no longer `home`. Correction: one rule for every answer that is not an acceptance; TC-103-U11.

**EP-004-V23 · MAJOR · OPEN** – The correction of V20 keeps the events after any error of the intake except 404, because only confirmed IDs may be deleted. T03-AC1 says that while the phone is online there is no state in which logout stays blocked for more than one run. If the intake answers 500, logout stays blocked as long as the fault lasts. Both rules come from ENG-103, so the plan cannot decide. **Question:** may the driver log out in this case, while the events stay on the phone under their owner and are handed over when that driver logs in again? Recommended: yes, with a notice. EP-004-T01 makes this safe: events of others are neither sent nor deleted, and tab 5 already keeps the queue when a session ends. The office learns of these events later. The other choice is to keep the block and to accept an exception to T03-AC1.

**EP-004-V24 · MINOR · CLOSED** – A batch answer 200 without any result ends the run (`syncEngine.ts:430-433`). V20 did not name this end, so it was unclear whether the rest is handed over or logout stays blocked. Correction: treat it like an error 500; TC-103-U10.

**EP-004-V25 · MINOR · CLOSED** – Đ-03 says that all endpoints except `events:batch` answer 426 without processing, and tab 4 repeats it. The plan accepts old apps in the intake, which is right for the purpose, but did not name the contradiction. Correction: named exception in tab 4, tab 5 and Đ-62; TC-102-U2.

### Not checked

- NEEDS_VERIFICATION, unchanged: the upgrade of IndexedDB on real phones and with full storage (device trials).
- INFO: if EP-022 adds a manual replay of failed events, a "received" that is replayed after 30 days could open an item for a row that is already resolved. EP-022 must cover this; EP-004 needs no change.
- No test was run; the round read code and documents only.

### Answers after the round

2026-12-23, project owner in the chat: V23, logout is allowed when the intake itself fails; the events stay on the phone under their owner. Written into the plan (sections 6, 7 and 9, TC-103-U12) and now FIXED. Round 5 must confirm it.

## Round 5 · 2026-12-23 · NEEDS_REVISION · commit b7704bb

V22 and V23 are confirmed for the cases that they describe and are CLOSED. The state "update required", which V22 touched, has two more gaps. One is CRITICAL (V26), so a sixth round is needed, although both are corrected in the plan. No answer of the project owner is missing. The working tree with the uncommitted EP-003 was the basis.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | ENG-101 to ENG-103 compared again; Đ-03, Đ-19 and tab 5 "SOS" read. The answer on V23 is written into sections 6, 7 and 9 |
| 2 Existing implementation | OK | `HEAD` is still b7704bb; engine, retry rules, `App.tsx`, `resolveSession.ts`, `sessionCache.ts`, `tripStore.ts` read |
| 3 to 7 | Not repeated | No change since round 4 |
| 8 Transactions, failure | V22, V23 confirmed; corrected (V26, V27) | See below |
| 9 Tests | Corrected | TC-103-U13 and TC-103-U14 added |
| 10 Criteria | OK | T03-AC1 is reachable with the answer on V23; source criteria unchanged |
| 11 Tasks | Corrected | Two files added to T03; T03 follows T01, so no parallel task shares them |

### Confirmed

- **V22:** Every answer to an SOS passes through `sendSos` (`syncEngine.ts:279-308`), both at the start of a run and at its place in the queue (`:378`). One report there covers every refusal, before photos (`:346`) and without regard to `TRIP_STARTED`. The early return on `upgradeRequired` (`:302-306`) is the place that must first try the other SOS.
- **V23:** `forgetSession` clears session and trips but not the queue or the photos (`sessionCache.ts`, `tripStore.ts`, `clearLocalTrips`). With the owner filter of T01, driver B neither sends nor deletes them, and the unchanged status lets the next run of driver A process them as before. `classifySyncError` separates the errors as the plan says, except for 426 (V27).

### Findings

**EP-004-V26 · CRITICAL · FIXED** – V22 tries each SOS once before the update screen appears. (a) `resolveSession` opens this screen also when `bootstrap` answers 426 (`resolveSession.ts:26-28`, `GetDriverBootstrapUseCase.execute`). The engine runs only on the screen `home` (`App.tsx:150-160`), so an SOS that was pressed without a network, before the app was opened again, is never sent. (b) If the one try ends with a temporary error or an unconfirmed report, the engine is stopped and nothing repeats it. The screen shows no duty number (`UpdateRequiredScreen.tsx`). Example: SOS in a dead spot, the app is closed, the minimum version was raised, the app is opened with a network. The phone is online, but nobody in the office is alerted. Also, `claimLocalTrips` runs after `bootstrap`, so with 426 the mark of V17 would never be removed. Correction: keep sending SOS on the update screen, show the duty number, claim the trips before `bootstrap`; TC-103-U13.

**EP-004-V27 · MAJOR · FIXED** – `CreateDriverUploadUseCase` answers 426 to an old app, and `classifySyncError` makes this a `SERVER_ERROR` (`syncRetry.ts:11-22`). By V15 the logout run would then ask the driver to give up the photo and hand over the event without it, although only an update is needed. If the first waiting event has a photo, no batch is sent, so the run does not learn of `upgradeRequired` either. A good proof of delivery would be lost, against V20 ("hand over nothing and keep the queue"). Correction: 426 of any request counts as `upgradeRequired`; TC-103-U14.

### Not checked

- NEEDS_VERIFICATION, unchanged: the upgrade of IndexedDB on real phones and with full storage (device trials).
- INFO, outside EP-004: the button of the update screen only calls `window.location.reload()`. A new service worker waits for `SKIP_WAITING` (`sw.ts`, `registerSw.ts`), which only the banner on the home screen sends. By the code, a reload therefore starts the old version again, and the driver stays on this screen until the app is closed completely. Not tried in a browser. It makes the state of V26 last longer, but needs its own correction.
- No test was run; the round read code and documents only.

## Round 6 · 2026-12-23 · APPROVED_WITH_CONDITIONS · commit b7704bb

V26 and V27 are confirmed and CLOSED. No BLOCKER or CRITICAL finding is left, and no answer of the project owner is missing. The duty number on the update screen had one more gap (V28, MAJOR, corrected). The working tree with the uncommitted EP-003 was the basis.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | Đ-03, Đ-19 and tab 5 "SOS" read again for V26 and V27 |
| 2 Existing implementation | OK | `HEAD` is still b7704bb; the lines cited in round 5 are unchanged |
| 3 to 7 | Not repeated | No change since round 4 |
| 8 Transactions, failure | V26, V27 confirmed; corrected (V28) | See below |
| 9 Tests | Corrected | TC-103-U13 extended |
| 10 Criteria | OK | Source criteria unchanged |
| 11 Tasks | Corrected (V29) | Three files added to T03; no parallel task of this plan shares them |

### Confirmed

- **V26:** Only four use cases answer 426: bootstrap, upload address, `client-logs` and the batch. `/me` does not, so `claimLocalTrips` can run between `/me` and `bootstrap` (`resolveSession.ts:18-24`), and the mark of V17 is removed. The batch processes the SOS of an old app and returns its result with 426 (`ProcessDriverEventsBatchUseCase.java:145-184`, `driverApi.ts:204`). If the session ends on the update screen, `sendSos` reports 401, and after the next login the same state starts again with the SOS still in the queue.
- **V27:** Today 426 is a `SERVER_ERROR` (`syncRetry.ts:11-22`). `uploadBlobToS3` passes it on unchanged (`photoUpload.ts:49`), so the photo stays `PENDING` and nothing is lost before the update. The existing test for 426 (`photoLoss.test.ts:351`) stays true. The other errors 426 in a run, from `client-logs` or a batch without `results`, are covered by "any request".

### Findings

**EP-004-V28 · MAJOR · FIXED** – Đ-19 and tab 5 demand the number of the duty person until the driver confirms. (a) The number exists only inside the saved session (`App.tsx:341`, `sessionCache.ts`), although tab 5 names an own value in `meta`. `forgetSession` deletes the session, and it is saved again only on the home screen (`App.tsx:117-121`). After the end of a session and a login with 426, a waiting SOS is sent, but no number is there. (b) "Sent, not confirmed" is only state of the component (`EmergencyBar.tsx`, `sent`). If the batch accepts the SOS of an old app, the same answer opens the update screen, and the number disappears at once; the plan covered only the handover. The office is alerted in both cases, so this is not CRITICAL. Correction: both values in `meta`. **Condition:** TC-103-U13 passes in EP-004-T03.

**EP-004-V29 · MINOR · CLOSED** – V27 changes `syncRetry.ts`, V28 `sessionCache.ts` and `EmergencyBar.tsx`; they were not in the file list of T03.

**EP-004-V30 · MINOR · OPEN** – NEEDS_VERIFICATION, known since round 1 and now in the register: the upgrade of IndexedDB on real phones and with full storage cannot be checked here. **Condition:** tried in EP-004-T01 with TC-101-E1 on a device, before the release to phones.

### Not checked

- INFO: EP-007-T02 changes `App.tsx` and `EmergencyBar.tsx` too. Do not work on it at the same time as EP-004-T03.
- INFO, unchanged and outside EP-004: the reload button of the update screen does not activate a new service worker (round 5).
- No test was run; the round read code and documents only.
