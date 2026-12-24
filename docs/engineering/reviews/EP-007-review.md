# EP-007 - Review

## Round 1 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commits 104fed4, 3da6dff

Reviewed: `git diff 6da4320 3da6dff`. The review ran in the session that wrote the code, so it is not independent.

Not part of the review, changes of others in the working tree: the plans EP-002, EP-003, EP-004, EP-006, `docs/engineering/reviews/EP-006-review.md`, `docs/improvement-plan/03-engineering-backlog.md` and `05-acceptance-criteria.md`.

### Findings

**EP-007-R01 · MINOR · OPEN** – The user guides do not describe the new behaviour (T01, T02, T03).
- Place: `docs/huong-dan/truc-dem.md:11-13`, `docs/huong-dan/tai-xe.md:21-22`, `docs/huong-dan/dieu-phoi.md:16`.
- Scenario: an SOS outside a shift reaches the person on night duty. Step 1 tells them to look at driver, trip and last position in the notification. The notification says only "Tài xế bấm SOS", and outside a shift there is usually no trip and never a position. Name and phone are in the work item list, which the guide does not say. The driver guide does not say that SOS also works outside a shift, nor what "Chưa gửi được" asks of the driver.
- Business impact: the person on duty loses time in an emergency.
- Technical impact: none.
- Correction: update the three guides: call the driver from the work item list; explain "hệ thống không có ca đang mở" (the driver may still be working); explain the three messages to the driver.

**EP-007-R02 · MINOR · OPEN** – After a bootstrap without a shift the phone can still count as "in shift" (T02-AC3).
- Place: `frontend/apps/driver/src/trips/useInShift.ts:7-13`, `session/resolveSession.ts` (`dropClosedShift`).
- Reproduce: store a trip `IN_PROGRESS` or `TRANSFERRED` and the shift mark, run `resolveSession` with `openShift: null`, then read `useInShift(db, false)`. The mark is gone, but the result is `true`. Done with a temporary test, which was removed; with a `COMPLETED` trip the result is `false`.
- When: the server does not close a shift while such a trip exists (`TripStore.hasTripInProgress`). So this needs an outdated copy on the phone, for example a trip that the office completed while the app was closed. It lasts from the start of the app to the first successful download of the trips.
- Business impact: small. In this window an SOS makes the phone read its position, and the incident form is shown. The server drops the position (BR-28).
- Technical impact: T02-AC3 allows only the exception of a waiting `TRIP_STARTED`, so the criterion is not met strictly.
- Correction: do not count local trips as a shift until the trips were downloaded after a bootstrap without a shift. Keep the present behaviour while an own `TRIP_STARTED` waits, and offline. Add the case to `resolveSession.test.ts`.

**EP-007-R03 · MINOR · OPEN** – The home page of the office shows an SOS without the driver (T03).
- Place: `frontend/apps/admin/src/features/home/HomePage.tsx:153-163`.
- Scenario: the home page lists the eight most urgent work items, so an SOS is on top. It shows title and time only, although the answer already contains `driverName` and `driverPhone`. The user must open the dispatch page to find the number.
- Business impact: one more step in an emergency. T03-AC1 speaks of the work item list and is met.
- Correction: use the same driver line as `WorkItemsPanel`.

**EP-007-R04 · INFO · OPEN** – SOS items that were opened before the migration show "Không rõ tài xế nào bấm", also when their trip names the driver. This affects only items that are open during the deployment.

**EP-007-R05 · INFO · OPEN** – NEEDS_VERIFICATION: `TC-103-U5` failed once under load and passed in all later runs. A timeout of `findByText` (1000 ms) is likely, but not proven. Watch it in CI.

**EP-007-R06 · INFO · OPEN** – The same SOS sent twice at the same moment can still raise two alerts, because the handler publishes before the row is inserted. This is older than the plan and out of its scope (DR-14, ENG-114). It now also applies outside a shift.

**EP-007-R07 · INFO · OPEN** – The code commit adds about 1000 lines, more than the 400 of the conventions. More than half is tests and documents.

### Checked without a finding

- An SOS is refused only by general rules (invalid format, internal error). The phone then keeps it and reports it to the office.
- `INCIDENT_REPORTED` still needs a shift, in the handler and in the model of the property test.
- No position is stored outside a shift: `StopIssuesIT` sends one with active consent and finds none in `incidents` and `event_locations`.
- The app writes the SOS and its notice in one transaction, so "received" cannot appear before the SOS is in the outbox.
- `retryCount` rises only after a failed attempt, so "sending" does not turn into "not sent" by itself before 30 seconds.
- Synchronisation starts only after the session is resolved. `TRIP_STARTED` cannot leave the outbox between the bootstrap and the check of `dropClosedShift`.
- `AssignWorkItemUseCase` and `CloseWorkItemUseCase` write views without name and phone to the audit log. The changed classes log nothing.
- The migration adds one nullable column. The previous version names its columns and is not affected. The API change is additive.
- `dispatch -> fleet -> identity` are allowed calls; `ModularityTests` and `ArchitectureRulesTest` passed.
- One lookup per driver and list, at most 200 items. Enough for 7 to 30 trucks.

### Findings of the verification

- V13 CLOSED: `TC-007-I1` passed on a real database.
- V16 CLOSED: `TC-013-U3` uses the serializer of the application. The limit for a rollback is written in Đ-66, point 5.
- V10 stays OPEN (MAJOR): without a hotline the driver sees no number. EP-012-T03 must solve it. It stops the final acceptance, not the merge, and no change in this plan can solve it.

### Not proven

- There is no pull request, so no CI run exists. The full `*IT` suite and the Playwright flow TC-014-E1 stay `CI_PENDING`.
- T03: nobody saw the backend tests fail before the change. By reading, both would fail without it.
- Button and texts on a real phone, and the alert during a night shift (ENG-015).

## Round 2 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commits 3faf709, 15ae8f7, e351687

Reviewed: `git diff 3da6dff e351687` in full, and again the code of `git diff 6da4320 e351687`. CI: [run 51613512674](https://github.com/anhduc3820/an-logistics/actions/runs/51613512674) on e351687, all jobs green (`postgres-image` and `terraform` skipped, nothing of theirs changed).

Not part of the review, changes of others in the working tree: the same seven files as in round 1.

### Findings of round 1

- **R01 CLOSED:** the three guides describe SOS outside a shift, the messages to the driver, and where name and phone are. The advice for an SOS without a known driver (call the drivers of the running trips one by one) still needs the consent of the project owner.
- **R02 CLOSED:** an outdated local trip no longer counts after a bootstrap without a shift. `resolveSession.test.ts` covers `IN_PROGRESS`, `TRANSFERRED`, no connection, a new download and a new start. The server keeps the shift open for both states (`DispatchApi.hasTripInProgress`), so counting them again after the download is right. A different way to the same effect remains: R09.
- **R03 CLOSED:** the home page uses the same `DriverContact` as the work item list; tested with the `tel:` link.
- **R08 CLOSED:** the bar uses the latest `captureLocation` when it sends; the test fails with the old behaviour (implementation report, batch 2).
- **R04, R06, R07** stay OPEN as INFO, unchanged.
- **R05** stays OPEN as INFO: `TC-103-U5` passed in both CI runs; the cause of the one local failure is still not proven.

### New findings

**EP-007-R09 · MINOR · OPEN** – A `TRIP_STARTED` that was handed over puts the phone back "in shift" (T02-AC3).
- Place: `frontend/apps/driver/src/session/resolveSession.ts:23-28` checks only the outbox (`eventsOf`). `trips/localEffects.ts:256-262` (`replayPendingEffects`) also replays events from `handedOver`, and `localEffects.ts:164-165` then sets `LOCAL_SHIFT_KEY` and removes `TRIPS_OUTDATED_KEY`.
- Reproduce: record `TRIP_STARTED`, quarantine it, settle it with `settleHandedOver`, run `resolveSession` with `openShift: null`, then `applyTripsPage` with that trip. `useInShift(db, false)` is `false` before the download and `true` after it, also when the server reports the trip as `COMPLETED`. Without the handed-over event it stays `false`. Done with a temporary test, which was removed.
- When: the server could not take the start of the trip and the office holds it. The trip is downloaded again when it changes, or completely after a new login; an expired session keeps `handedOver`. A finished trip stays on the phone for the history period, so this can last for days.
- Business impact: small. The phone reads its position for an SOS and shows the incident form, which the server then refuses with `SHIFT_REQUIRED`. The server stores no position (BR-28).
- Technical impact: T02-AC3 allows only a `TRIP_STARTED` that still waits. The replay of old events also overrules the correction of R02.
- Correction: a replay must not set the mark for a handed-over event, or at least not for a trip that the server reports as `COMPLETED`. If a driver whose start is with the office shall count as "in shift", that is a business decision: write it into tab 5 and change the criterion through `/verify-plan`. Add the case to `resolveSession.test.ts`.

**EP-007-R10 · MINOR · OPEN** – The index of the errata log lacks Đ-66.
- Place: `docs/dinh-chinh-dac-ta.md:58`; the table ends with Đ-62.
- Scenario: someone looks up the rule for SOS outside a shift in the index and does not find it.
- Business impact: none. Technical impact: the log is the source for later decisions.
- Correction: add the row, together with Đ-63 to Đ-65 (EP-006-R05).

**EP-007-R11 · INFO · OPEN** – The title gives the time of pressing from the clock of the phone.
- Place: `dispatch/application/IncidentListener.java` (`title`), `SosRaised.pressedAt`.
- Scenario: the clock of the phone is two hours slow. The title says "lúc 23:00" for an SOS pressed at 01:00. The event gets the flag `clock_skew`, but `SosRaised` does not carry it. The list shows the time of arrival next to it, so the office can notice the difference. The titles of Đ-62 behave the same way.

**EP-007-R12 · INFO · OPEN** – Commit e351687 changes `sync/quarantine.test.ts`, which is not part of this plan. The first CI run failed only because TC-009-U2 (EP-003) needed more than 60 s. The limit is now 120 s and no assertion changed. In the green run the test took 43 s, so it stays the slowest test of the app.

### Criteria

| Criterion | Label | Evidence |
| --- | --- | --- |
| T01-AC1 | VERIFIED | `IncidentEventHandler.java`, `BR28_sosOutsideShiftOpensWorkItemWithoutLocation`, TC-014-E1 |
| T02-AC1 | VERIFIED | `useSosState`; TC-014-U2 |
| T02-AC2 | OBSERVED | Shown at once without a connection and after 30 s without an answer (TC-014-U2), but only with a filled hotline: V10 |
| T02-AC3 | Not met | R09 |
| T03-AC1, AC2 | VERIFIED | `SOS_withoutTripNamesTheDriverOnlyInTheList`, `ListWorkItemsUseCaseTest`, `dispatch.test.tsx` |

T01 and T03 are ACCEPTED. T02 stays REVIEW_REQUIRED.

### Decision

Of the review, only MINOR and INFO findings are open. V10 (MAJOR) is a condition of the verification that no change in this plan can solve; as in round 1 it stops the final acceptance, not the merge.

### Not proven

- Button, texts and the `tel:` links on a real phone; the alert during a night shift (ENG-015).
- The rollback described in Đ-66, point 5.

## Round 3 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commits 623fd73, 217a8a4

Reviewed: `git diff e351687 217a8a4` in full, with the code that it relies on (`driverDb.ts`, `handover.ts`, `tripStore.ts`, `resolveSession.ts`, `App.tsx`). The backend is unchanged since round 2. CI: [run 51615763745](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745) on 217a8a4, all jobs green (`postgres-image` and `terraform` skipped).

Not part of the review, changes of others in the working tree: the same seven files as in round 1.

### Findings of round 2

- **R09 CLOSED:** both ways are shut.
  - `replayPendingEffects` sets the shift mark only for events that are still in the outbox. The test `'status' in ev` is right: `OutboxEvent` always has `status`, `HandedOverEvent` never does.
  - `useInShift` does not count a trip that runs only on the phone while the server reports `DISPATCHED` or `ACCEPTED`. `trips.data` keeps the status of the server; no code on the phone overwrites it.
  - The normal start does not suffer: `TRIP_STARTED` sets the mark at once, and after the download the server status `IN_PROGRESS` counts.
  - Tests: `ACCEPTED`, `COMPLETED` and `IN_PROGRESS` after a handover, and a start that still waits. By reading, the first three fail without the change, as the implementation report says (3 failed). Run again here: 6 files, 45 passed.
- **R10 CLOSED:** the index has rows for Đ-63 to Đ-66, and the sections exist. The state of EP-006-R05 belongs to EP-006.
- **R04, R05, R06, R07, R11, R12** stay OPEN as INFO, unchanged. `TC-103-U5` (R05) passed again in CI.

### New findings

**EP-007-R13 · INFO · OPEN** – The shift mark can outlive a start that is handed over just after the bootstrap.
- Place: `frontend/apps/driver/src/session/resolveSession.ts:23-28`; `sync/handover.ts:53-77` does not touch the mark.
- Scenario: the app starts with a `QUARANTINED` or `REJECTED` `TRIP_STARTED` in the outbox, and the server reports no shift. The mark stays, because the event is still on the phone. The next synchronisation hands the event over. Until the next session load the phone counts as "in shift" and reads its position for an SOS.
- Impact: small. The server drops the position (BR-28). Tab 5 describes exactly this ("từ lần tải phiên sau"), and it is the same kind of limit as the accepted one in section 9 of the plan. Found by reading, not reproduced.
- Correction: none needed. If wanted, remove the mark when the start is handed over.

### Criteria

| Criterion | Label | Evidence |
| --- | --- | --- |
| T02-AC2 | OBSERVED | As in round 2: only with a filled hotline (V10) |
| T02-AC3 | VERIFIED | `resolveSession.ts`, `localEffects.ts:168-171`, `useInShift.ts`; TC-014-U3 |

The other criteria keep the label of round 2. T02 stays REVIEW_REQUIRED because of AC2.

### Decision

No finding of the review above INFO is open and no `CI_PENDING` row is left. V10 (MAJOR, from the verification) is the condition: without a hotline the driver sees no number. No change in this plan can solve it. It stops the final acceptance, not the merge.

### Not proven

- Button, texts and the `tel:` links on a real phone; the alert during a night shift (ENG-015).
- The rollback described in Đ-66, point 5.
- The consent of the project owner to the advice in `truc-dem.md` for an SOS without a known driver (call the drivers of the running trips one by one).

## Final acceptance · 2026-12-24

The project owner accepted EP-007 in the chat, after being told that V10 is open and stops the acceptance. V10 is therefore `ACCEPTED_RISK`.

- **Risk:** as long as `sos.hotline` is empty, a driver without a connection reads that the office must be called, but sees no number. EP-012-T03 (DEC-11, answer of the client) must fill it before the pilot.
- **T02-AC2:** VERIFIED for a filled hotline by TC-014-U2 ("mở lại khi mất mạng", "quá 30 giây không ai trả lời"). It is not met with an empty hotline.
- The points under "Not proven" of round 3 stay as they are. The advice in `truc-dem.md` was not confirmed separately.

