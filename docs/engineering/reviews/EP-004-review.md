# EP-004 - Review

## Round 1 · 2026-12-23 · CHANGES_REQUIRED · dc6be67..2256d35

Reviewed: commits `42b32aa`, `722d216`, `2256d35` (84 files). The base commit of the plan is b7704bb; the commits up to dc6be67 belong to EP-001 to EP-003. The review ran in the session that wrote the code, so it is not independent. EP-004-R01 and the phone part of EP-004-R02 were reproduced with a temporary Vitest file (real engine and Dexie on `fake-indexeddb`, faked transport), which was removed afterwards. The server part of EP-004-R02 was found by reading.

### Findings

**EP-004-R01 · MAJOR · OPEN** – An event without a known owner is never handed over.
- Place: `frontend/apps/driver/src/sync/syncEngine.ts:985` takes only `eventsOf(run.owner)`; `eventsOf` in `db/driverDb.ts` never returns events with `ownerUserId = null`. The app never sends the reason `OWNER_UNKNOWN`, although the server handles it (`ReportUndeliveredEventsUseCase.java`, `store`).
- Reproduce: put one event with `ownerUserId: null`, `QUARANTINED`, `OWNER_UNKNOWN` into the queue; one manual sync, then logout. Result: 0 events reported, logout `READY` with `left: 0`, the event is still on the phone.
- Business impact: the office never learns of the action. The phone only counts it as "of another driver", and no login can release it. It can only occur on a phone upgraded from version 1 with a queue and no `tripsOwner`; no phone is in productive use yet.
- Technical impact: the plan requires the handover (EP-004-T01 last point, EP-004-T02 `reported_by`/`driver_user_id`, objective of the plan). Tab 5 step 8 says only "never sent", which hides the gap.
- Correction: in the normal handover and at logout also take events with `ownerUserId = null` and reason `OWNER_UNKNOWN`, report them to the intake and delete only confirmed IDs. Never send them in the batch. They must not block logout. Say so in tab 5. Test: the scenario above, and an intake that does not confirm.

**EP-004-R02 · MAJOR · OPEN** – A photo taken again after the report is lost if the event is refused afterwards.
- Place, phone: `trips/photoRetake.ts:93` changes the payload but keeps `reportedAt`; `syncEngine.ts:968` then treats the event as known to the office and deletes it. Place, server: `UndeliveredEventStore.java`, `insertIfAbsent` (`on conflict (id) do nothing`), keeps the first payload.
- Reproduce: the photo of `TASK_COMPLETED` is lost, sync (reported with `key/old`), retake (`key/new`), sync.
  - The batch answers HTTP 400: the only report is the one with `key/old`; event and photo are deleted from the phone.
  - The batch answers `REJECTED`: a second report with `key/new` is sent, but the server confirms it without storing the new payload. The phone deletes event and photo.
- Business impact: proof of delivery. The new photo is on S3, but no record names its key. The office sees the photo as missing and has to ask for another document or dismiss the delivery.
- Technical impact: "sending again is harmless" (section 6) holds only while the content is unchanged. The test at `sync/handover.test.ts:321` runs exactly this case but checks only that the queue is empty.
- Correction: remove `reportedAt` when the payload changes, so that the event is reported again. The intake replaces payload and reason of a row that is still `OPEN` and belongs to the same company and reporter, and raises `version`, so that an open dialog in the office gets 409; it opens no second work item. Tests: both answers above with the new key in the last report; an integration test for the changed payload.

**EP-004-R03 · MINOR · OPEN** – While the photo storage is down, the office can neither read nor dismiss an undelivered event.
- Place: `GetUndeliveredEventUseCase.java`, `photo`: `headObject` throws `StorageUnavailableException`, and the whole request fails. `UndeliveredEventDialog.tsx` then has no content and no note field.
- Reproduce (by reading): an event with one valid photo key while S3 is unreachable. With up to 30 photos the calls also run one after another.
- Business impact: a handed-over SOS with photos is unlikely, other events wait until the storage works again. Technical impact: EP-004-T04-AC1 depends on S3.
- Correction: return the event with the photo state "unknown", stop asking after the first storage failure, offer no such photo as a document, and keep "dismiss" possible.

**EP-004-R04 · MINOR · OPEN** – An event that the office has dismissed disappears if the phone reports it again with new content.
- Place: `ReportUndeliveredEventsUseCase.java`, `store`: every existing row counts as accepted, also a `DISMISSED` one.
- Reproduce (by reading): photo lost and reported; the office dismisses it; the driver takes the photo again; the batch refuses the event. The phone deletes it, and no work item is open.
- Business impact: the office decided without the new photo and does not learn of it. Rare, because it needs a refusal after the retake.
- Correction: decide it together with EP-004-R02. Opening the item again touches the marker of EP-004-V12, so it may need a decision about the design; the smaller choice is to record the case as accepted.

**EP-004-R05 · INFO · OPEN** – A payload over 64 KB is replaced by `{"payloadTooLarge": true}`. If its type can be entered later, "enter now" is still offered and sends this field along (`withOriginal` in `backfillForm.ts`). The server checks the entry, and no known action of the app is that large.

**EP-004-R06 · INFO · OPEN** – The push message of a handed-over SOS says only "Tài xế bấm SOS", without the time of the button press (`TripNotificationListener.java`). The work item has the time, as the plan requires. For an SOS that is hours old, the time would help in the message too.

**EP-004-R07 · INFO · OPEN** – Files outside the lists of the plan: tests and helpers (`exceptionActions.ts`, `UndeliveredContent.tsx`, `UndeliveredEventDialog.tsx`, `UndeliveredEventListener.java` instead of `DataAnomalyListener.java`) and one line in `CLAUDE.md`. All serve the tasks. The three commits are far above 400 changed lines for one pull request.

### Checked without a finding

- Ownership: owner fixed per run and checked before each request and after an error; the "no session" mark is removed only by `claimLocalTrips`; the version 1 definition is kept.
- SOS: every answer that is not an acceptance is reported in the same run, before photos; it stays on the phone; the update screen keeps sending.
- Intake: one transaction per item, temporary errors answer 503, no payload and no error text in the log, coordinates removed at every level, unknown trip not reported to the phone (BR-19).
- Listeners: received and resolved in both orders, also without the marker; the general close is refused.
- Resolution: company in every statement, version in the `UPDATE`, note required, audit record without the payload.
- Migration: additive; the previous version ignores the table. The later entry uses the original ID (BR-15) and still needs reason and document (BR-18).

### Criteria

| Criterion | Label | Reason |
| --- | --- | --- |
| EP-004-T01-AC1 | VERIFIED | Code read; TC-101-U3, U4, U6 passed on 2026-12-23 |
| EP-004-T01-AC2 | VERIFIED | TC-101-U1, U2 passed on 2026-12-23. Real phones: EP-004-V30 |
| EP-004-T02-AC1 | NEEDS_VERIFICATION | Only the integration tests show it; they have not run |
| EP-004-T02-AC2 | NEEDS_VERIFICATION | Unit tests passed; the test on the real database has not run |
| EP-004-T03-AC1 | OBSERVED | TC-103-U8 to U12 passed. A failing photo storage or 429 still blocks logout while the phone is online; the approved design wants that (section 6, EP-004-V15) |
| EP-004-T04-AC1 | NEEDS_VERIFICATION | EP-004-R03 is open, the integration tests have not run |

### Not reviewed

- No CI result exists: the branch is not pushed. `UndeliveredEventsIT`, `EndpointPermissionIT`, `OpenApiExportIT` and the Playwright tests TC-101-E1, TC-103-E1 and TC-104-E1 stay `CI_PENDING`.
- Upgrade on real phones and with full storage (EP-004-V30).
- The full suites were not run again; no application file changed since the recorded runs.

## Round 2 · 2026-12-23 · CHANGES_REQUIRED · uncommitted changes since 2256d35

Reviewed: the working tree against `2256d35` (18 code and contract files, tabs 4 and 5, Đ-62): the corrections of EP-004-R01, R02 and R03. All changes belong to the plan. The review ran in the session line that wrote the code, so it is not independent.

Reason for the decision: only MINOR and INFO findings are open, which alone would allow APPROVED_WITH_CONDITIONS. But the last result of a test of EP-004-T03 is FAIL (EP-004-R08), and a task with a failing test is not finished. Only that test must be corrected; no application code. Still open after that: every `CI_PENDING` row, and EP-004-V30 before the release to phones.

### Earlier findings

| ID | New state | Checked |
| --- | --- | --- |
| EP-004-R01 | CLOSED | `handOverOwnerless` in `sync/syncEngine.ts` reports events without an owner as `OWNER_UNKNOWN`, never in the batch. They leave the phone only after the confirmation and when every photo is uploaded or unreadable. A logout run skips them, which the implementation report explains and tab 5 states. Five tests passed |
| EP-004-R02 | CLOSED | `retakePhoto` removes `reportedAt`; `settleHandedOver` deletes only if the payload is still the confirmed one, also when the retake happens during the report. `replaceOpenContent` changes only an `OPEN` row of the same company and reporter and raises `version`; no second work item. Unit tests passed; the statement on the real database is covered by `UndeliveredEventsIT` (`CI_PENDING`) |
| EP-004-R03 | CLOSED | After the first `StorageUnavailableException` (no answer, 401, 403, 408, 429, 5xx) no further photo is asked for; the photos have `checked = false`, and both actions stay possible. The server role has `s3:ListBucket` (`iam.tf:47`), so a missing photo is reported as missing, not as a storage failure. Unit and component tests passed |
| EP-004-V28 | CLOSED | Both tests TC-103-U13 passed in two runs of the full suite; the first one also passed 12 of 12 times in the corrected form of EP-004-R08 |
| EP-004-R04 | ACCEPTED_RISK | Recorded in Đ-62 |
| EP-004-R05, R06, R07 | OPEN | Unchanged, INFO |

### New findings

**EP-004-R08 · MINOR · OPEN** – The first test TC-103-U13 fails at random.
- Place: `frontend/apps/driver/src/App.handover.test.tsx:140-148`. The test waits until the first request is recorded and then moves the clock by 20 seconds. If the first attempt has not finished, it still holds the SOS lock, and `sendWaitingSos` skips the tick (`syncEngine.ts:292`, no waiting). The faked clock does not move again before the assertion.
- Reproduce: `npx vitest run src/App.handover.test.tsx` in `frontend/apps/driver`: 4 of 6 runs failed with "Unable to find an element with the text: SOS đã tới văn phòng …". In a temporary copy, removed afterwards, the original steps failed 9 of 12 times, each time with one batch request and no report. With a wait for the end of the first attempt they passed 12 of 12 times. The full suite passed 2 of 2 times.
- Business impact: none. In the app the next attempt follows after 20 seconds.
- Technical impact: `pnpm verify` in CI can fail without a defect, and the test guards the SOS on the update screen (EP-004-V26), so a real failure could be taken for the known one.
- Correction: before moving the clock, wait until the first attempt has ended (`retryCount` of the SOS is 1 and `sosRetryAt` is written, and the lock is released), or move the clock step by step until the second request arrives. Do not raise the timeout: it does not help. Run the file alone at least ten times.

**EP-004-R09 · INFO · OPEN** – An event without an owner whose intact photo is refused for good (`PHOTO_REFUSED`, `PHOTO_FORBIDDEN`) never leaves the phone.
- Place: `photosSettled` in `syncEngine.ts`; tested on purpose in `handover.test.ts` ("kho ảnh lỗi hoặc từ chối"), and stated in tab 5 step 9.
- Reproduce: ownerless event, confirmed report, upload answers `PhotoLostError('PHOTO_FORBIDDEN')` in every run.
- Impact: the office already has the event and nothing is blocked. The sync bar keeps counting one event of another driver, and the phone tries the photo every 5 minutes. It needs a phone upgraded from version 1 with a queue and no known driver; none is in productive use.
- Correction: none needed now. If the pilot shows the case, give up the photo after a limit.

### Checked without a finding

- A photo that was only uploaded late keeps its key, so the first report stays correct and the mark `reportedAt` may stay.
- Two retakes on one event: each change is reported again; an open dismissal then gets 409.
- An open later-entry dialog can still send the content that it has loaded (deviation in the implementation report). The office has chosen a document (BR-18) and the original ID is kept (BR-15), so nothing is counted twice.
- `checked` is an additive field; `api/openapi.yaml`, `schema.d.ts` and tab 4 have it. No migration changed.
- No new log line contains event content.

### Tests run in this round

| Command | Result |
| --- | --- |
| `npx vitest run` in `frontend/apps/driver`, twice | 238 passed each time |
| `npx vitest run src/App.handover.test.tsx`, six times | 4 runs with 1 failure (EP-004-R08), 2 runs with 5 passed |
| `npx vitest run src/features/dispatch/undelivered.test.tsx` in `frontend/apps/admin` | 17 passed |
| `./mvnw test -Dtest='ReportUndeliveredEventsUseCaseTest,OfficeUndeliveredEventUseCasesTest,ArchitectureRulesTest,ModularityTests,UseCaseRulesTest'` | 66 passed |

### Criteria

| Criterion | Label | Reason |
| --- | --- | --- |
| EP-004-T01-AC1, AC2 | VERIFIED | As in round 1; ownerless events do not enter the batch |
| EP-004-T02-AC1, AC2 | NEEDS_VERIFICATION | Integration tests have not run |
| EP-004-T03-AC1 | OBSERVED | As in round 1: a failing photo storage, 429 or an old server without the intake still blocks logout while the phone is online. The approved design wants that (EP-004-V15), but the wording of the criterion does not allow it. For acceptance the project owner must confirm the exception |
| EP-004-T04-AC1 | NEEDS_VERIFICATION | EP-004-R03 is corrected; the integration tests have not run |

### Not reviewed

- No CI result: the branch is not pushed and has no pull request. `UndeliveredEventsIT`, `EndpointPermissionIT`, `OpenApiExportIT` and the Playwright tests stay `CI_PENDING`. No task becomes ACCEPTED for this reason. EP-004-T03 goes back to `READY` for EP-004-R08 only; the other tasks stay `REVIEW_REQUIRED`.
- Upgrade on real phones and with full storage (EP-004-V30).

## Round 3 · 2026-12-23 · CHANGES_REQUIRED · 3e5e543

Reviewed: the change of EP-004-R08 in `App.handover.test.tsx`, the only code change since round 2, and the first CI run of [pull request 115](https://github.com/anhduc3820/an-logistics/pull/115) on commit `3e5e543` ([run](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657)). The review is not independent: same session as the implementation.

Reason for the decision: two CI jobs are red because of EP-004-T04 (EP-004-R10, R11). As in round 2, only MINOR and INFO findings are open, but a task with a failing test is not finished. Only a test and the order inside the contract file must be corrected; no application code.

### Earlier findings

| ID | New state | Checked |
| --- | --- | --- |
| EP-004-R08 | CLOSED | The test waits for `sosRetryAt`, the last value that the first attempt stores, and still needs exactly one step of 20 seconds. 10 of 10 runs of the file alone passed in this round, and the job `frontend` is green |
| EP-004-R05, R06, R07, R09 | OPEN | Unchanged, INFO |

### New findings

**EP-004-R10 · MINOR · OPEN** – TC-104-I2 sends fields that the later-entry endpoint does not accept, so the test fails and the flow stays unproven on a real database.
- Place: `backend/src/test/java/vn/anlogistics/tms/execution/UndeliveredEventsIT.java:310-322`. The test puts the whole events of the phone into `events`, with `appVersion` and `tripId`. `BackfillEventRequest` (`BackfillController.java:29`) has neither, and `application.yaml:41` refuses unknown fields.
- Reproduce: CI job [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906697): 138 integration tests, 1 failure, "Expected status code <200> but was <400>" at line 322. The cause was found by reading; the answer body is not in the log.
- Business impact: none known. The office screen builds only the declared fields (`buildEvents` in `backfillForm.ts`), and the generated client type has no others.
- Technical impact: `backend (a)` is red. The assertions after line 322 have never run: row `ENTERED`, work item closed, copy of the driver `DUPLICATE` (BR-15).
- Correction: send only `eventId`, `type`, `stopId`, `deviceTime` and `payload` in the later entry, as the screen does. Do not relax the endpoint. If an assertion after line 322 then fails, treat it as a new finding.

**EP-004-R11 · MINOR · OPEN** – `api/openapi.yaml` differs from the generated file in the order of one schema.
- Place: `api/openapi.yaml`, `UndeliveredPhoto` (about line 7827). The file was edited by hand; the generator puts this schema after `UndeliveredEventView`. The content is the same.
- Reproduce: CI job [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51350553657/job/158644906720), step "api/openapi.yaml khớp bản trong repo".
- Business impact: none. Technical impact: `backend (b)` is red, and the step after it (oasdiff, breaking changes in v1) was skipped.
- Correction: take the file that this step prints in the log, run `pnpm gen:api`, commit both.

### CI results on 3e5e543

| Job | Result | Meaning for this plan |
| --- | --- | --- |
| backend (a) | FAIL | `UndeliveredEventsIT`: 11 of 12 passed, among them all TC-102 tests of that class, TC-104-I1 and the test of EP-004-R02. TC-104-I2 failed |
| frontend | PASS | Lint, types, unit tests, build |
| backend (b) | FAIL | All tests passed: 1003 unit, 1089 integration, with `EndpointPermissionIT` (936) and `OpenApiExportIT`. Only the comparison of the contract file failed (EP-004-R11) |
| security, terraform, postgres-image | PASS | – |
| containers, e2e | Running at the time of the review | Playwright stays `CI_PENDING` |

### Criteria

| Criterion | Label | Reason |
| --- | --- | --- |
| EP-004-T01-AC1, AC2 | VERIFIED | As before |
| EP-004-T02-AC1 | VERIFIED | TC-102-I1, I5 and I7 passed on the real database: the item is open within 10 seconds. `LOCATION_SAMPLES` is the agreed exception |
| EP-004-T02-AC2 | VERIFIED | TC-102-U1, U2 and `UndeliveredEventsIT` passed; the generated contract of this endpoint equals the file in the repository |

EP-004-T02 becomes `ACCEPTED`: both criteria are VERIFIED and its CI tests passed. EP-004-T04 goes back to `READY` for R10 and R11.

| Criterion | Label | Reason |
| --- | --- | --- |
| EP-004-T03-AC1 | OBSERVED | Needs the confirmation of the project owner, see round 2 |
| EP-004-T04-AC1 | NEEDS_VERIFICATION | "Dismiss" is proven by TC-104-I1, "enter now" waits for EP-004-R10 |

### Not reviewed

- Results of the jobs that were still running, and the upgrade on real phones (EP-004-V30).

## Round 4 · 2026-12-23 · APPROVED_WITH_CONDITIONS · ebb76f0

Reviewed: commits `3330144` (EP-004-R10, R11) and `ebb76f0` (EP-004-R12), and their CI runs. The review is not independent: same session as the implementation.

Reason for the decision: no finding above MINOR is open, and the open test rows wait only for CI. **Condition:** the job `e2e` on `ebb76f0` must be green. The only complete run of `e2e` so far found EP-004-R12, which three review rounds and 238 unit tests had missed, and the steps after opening a trip have never run. A failure there is a new finding and takes the plan back to IN_PROGRESS.

### Earlier findings

| ID | New state | Checked |
| --- | --- | --- |
| EP-004-R10 | CLOSED | `UndeliveredEventsIT` 12 of 12 in [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477957). TC-104-I2 now runs to its end: row `ENTERED`, work item closed, copy of the driver `DUPLICATE`. No assertion was changed |
| EP-004-R11 | CLOSED | The comparison of `api/openapi.yaml` and oasdiff passed in [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51352101605/job/158650477870) |
| EP-004-R12 | CLOSED | `resolveSession.ts:22` reads `me.id`; `DriverMeData` (`driverApi.ts:74`) comes from the contract. With the real field name in the mock data 6 tests failed before the change and 238 pass after it. The built app in Chrome asks for trips after login; before it did not |
| EP-004-R05, R06, R07, R09 | OPEN | Unchanged, INFO |

### EP-004-R12 in full

- Severity CRITICAL. Place: `driverApi.ts` (`DriverMeData.userId`) and `resolveSession.ts:22` in `3330144`.
- Reproduce: log in to the built driver app against the real server. `/api/v1/me` answers with `id`, so `claimLocalTrips` stored no owner and every synchronisation ended at `readSessionOwner`.
- Business impact: a driver sees no trip and sends no action, while the screen says that everything is synchronised.
- Technical impact: five Playwright tests failed. The wrong name is older than EP-004, which made it fatal.
- Why it was missed: the type was written by hand, the mock data repeated the wrong name, and the review trusted both.

### New finding

**EP-004-R13 · INFO · OPEN** – The answers of `/driver/bootstrap` and `/driver/events:batch` still have hand-written types.
- Place: `frontend/apps/driver/src/api/driverApi.ts:31-71`.
- Checked: every field name equals the generated schema today, so there is no defect. A later change of the contract would not be noticed by the compiler, as with EP-004-R12.
- Correction: derive them from the contract like `DriverMeData`, in a later change.

### CI

| Commit | Result |
| --- | --- |
| `3330144` | All jobs passed except `e2e` (EP-004-R12): 1003 unit tests, 138 and 1089 integration tests |
| `ebb76f0` | [Run](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489) in progress at the time of the review: backend (a), security, terraform and postgres-image passed; backend (b), frontend, containers and e2e were running |

### Criteria

| Criterion | Label | Reason |
| --- | --- | --- |
| EP-004-T01-AC1, AC2 | VERIFIED | As before; the owner is now also known in the real app |
| EP-004-T02-AC1, AC2 | VERIFIED | As in round 3 |
| EP-004-T03-AC1 | OBSERVED | Needs the confirmation of the project owner, see round 2 |
| EP-004-T04-AC1 | VERIFIED | "Dismiss" by TC-104-I1 and "enter now" by TC-104-I2 on the real database, the screen by the admin tests |

EP-004-T01, T03 and T04 stay `REVIEW_REQUIRED` until their Playwright rows have a result.

### Not reviewed

- Playwright on `ebb76f0`, and the upgrade on real phones (EP-004-V30).

### Decision of the project owner after round 4 · 2026-12-23

**EP-004-R14 · MINOR · ACCEPTED_RISK** – Exception to EP-004-T03-AC1, described in round 2. While the phone is online, logout stays blocked for more than one sync run when the photo storage fails, when the server answers 429, or when an old server has no intake. The project owner accepted this in the chat, so that no photo or event is lost. EP-004-T03-AC1 is therefore VERIFIED with this exception. EP-004-T03 stays `REVIEW_REQUIRED` until TC-103-E1 has a result.

## Round 5 · 2026-12-23 · APPROVED_WITH_CONDITIONS · ebb76f0

Reviewed: the CI results of `ebb76f0`. No code changed since round 4. The review is not independent: same session as the implementation.

Reason for the decision: the condition of round 4 is met. Only EP-004-V30 (MINOR) and INFO findings are open. **Condition for the release to phones, not for the merge:** EP-004-V30, the upgrade of the local database on real phones and with full storage.

### CI on ebb76f0

[Run](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489): every job passed. [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471): 20 of 20 Playwright tests passed at the first attempt, none repeated or skipped.

| Test | What it proves on the real stack |
| --- | --- |
| TC-101-E1 | The waiting event of the first driver is not in any batch sent under the second driver, and reaches the server when the first driver logs in again |
| TC-103-E1 | A refused event does not stop the next stop, the office gets exactly one work item, and the driver can log out |
| TC-104-E1 | The dispatcher enters that event from the work item; the item closes and stop 1 is `DONE` |

Limits: the refusal is simulated with an answer 422 in the browser, and the service worker is switched off in these tests.

### Criteria and tasks

All criteria are VERIFIED, EP-004-T03-AC1 with the exception EP-004-R14. EP-004-T01, T03 and T04 become `ACCEPTED`; T02 already was.

### Findings

No new finding. EP-004-R05, R06, R07, R09 and R13 stay OPEN as INFO.

### Not reviewed

- The upgrade on real phones (EP-004-V30).

### Final acceptance · 2026-12-23

`check EP-004 --for accept` was OK. The project owner accepted EP-004 in the chat. ENG-101 to ENG-104 are `IN_REVIEW` in the backlog, not `DONE`, because `DONE` needs the merge of pull request 115. EP-004-V30 stays a condition for the release to phones.
