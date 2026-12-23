# EP-003 - Review

## Round 1 · 2026-12-23 · CHANGES_REQUIRED · uncommitted working tree on b7704bb

Reviewed: the diff of the files named in `reports/EP-003-implementation.md` against b7704bb, and the new files. The review ran in the session that wrote the code, so it is not independent. The two MAJOR findings were reproduced with a temporary test (engine, `uploadBlobToS3`, faked `fetch`), which was removed afterwards.

Not part of this review, in the same working tree: EP-001 (storage profile, `infra/`, `deploy-prod.yml`, `main.yml`, smoke tests in `pr.yml`), EP-002 (Đ-60, tabs 0 and 2, `CLAUDE.md`, `AGENTS.md`), and changes of the owner (deleted `docs/plan` and others, `.claude/`, `README.md`).

### Findings

**EP-003-R01 · MAJOR · OPEN** – A general refusal by S3 makes every waiting photo lost for good.
- Place: `frontend/apps/driver/src/sync/photoUpload.ts:44` and `:62`, `syncEngine.ts:636`. A photo with status `FAILED` is never uploaded again; the only way out is a new photo.
- Reproduce: five completed tasks with one photo each; S3 answers 403 to every PUT; one sync. All five events are `QUARANTINED`. S3 works again, five more manual syncs: still all five `QUARANTINED`, nothing sent. Control with 503 instead of 403: all five are sent.
- Business impact: one wrong bucket policy, server role or server clock costs all drivers the proof of deliveries that they already left. The pictures are still on the phones, but the app offers no way to send them.
- Technical impact: contradicts the principle of EP-003-V03 (a general fault must not empty the queue into quarantine), and Đ-61 point 6, which calls 403 a matter of the server and not of the photo. The same happens if the address request answers 400 or 422 to everybody.
- Correction: keep `FAILED` and the quarantine, so that later events go on. In addition send the same photo again for `PHOTO_FORBIDDEN` and `PHOTO_REFUSED`: at a manual sync, and automatically at most once per hour. After success the event returns to `PENDING`. Only `PHOTO_UNREADABLE` needs a new photo at once. Tests: the scenario above, and that a repeated 403 does not hold up other events. Update tab 5. The plan stays valid: this adds a way back and changes neither the classification nor the quarantine.

**EP-003-R02 · MAJOR · OPEN** – A photo with damaged data still blocks the queue without end.
- Place: `photoUpload.ts:32` checks only that the data can be read and is not empty; `:54` treats every S3 status except 403 as temporary.
- Reproduce: S3 answers 400 to the PUT, as it does when the content does not match the signed SHA-256. After 50 syncs with elapsed waits: the event with the photo and the later `STOP_DEPARTED` are both `PENDING`, 0 events sent.
- Business impact: exactly the problem of ENG-105: one photo holds back all later stops of the day, and the driver gets no request to take it again.
- Technical impact: EP-003-T04-AC1 is not met for this case.
- Correction: compute the SHA-256 of the data before the upload and compare it with the stored value; a difference is `PHOTO_UNREADABLE`. Do not treat every 400 of S3 as final, because S3 also answers 400 (`RequestTimeout`) on a slow connection.

**EP-003-R03 · MINOR · OPEN** – A hanging S3 delays events that need no photo.
- Place: `syncEngine.ts:341` uploads all waiting photos before the first batch; the loop at `:631` goes on after a time limit.
- Reproduce: 10 waiting photos, every PUT runs into its time limit: 10 PUTs in one run. With 120 seconds each, events recorded before the first photo wait 20 minutes. An SOS is not affected, because it has its own lock.
- Business impact: the office sees arrivals late. Technical impact: the sync lock is held that long.
- Correction: end the uploads of this run after the first network error or time limit. To be done in EP-003-T04.

**EP-003-R04 · MINOR · OPEN** – Exhausted connections do not always give 503.
- Place: `ProcessDriverEventsBatchUseCase.java:131-132` reads two settings from the database before the isolation of `processIsolated`; loading the session does the same even earlier. Only errors inside `processIsolated` become 503.
- Reproduce (by reading, not executed): all 20 connections are in use for more than 5 seconds when the request arrives. The exception reaches the general handler: 500 without `Retry-After`.
- Impact: small. The app also waits after 500 and quarantines nothing during a general outage. But `application.yaml:11`, tab 8 and Đ-61 point 2 promise 503.
- Correction: map the temporary database errors of `TemporaryFailure` around the whole use case, or correct the three texts.

**EP-003-R05 · INFO · OPEN** – The connection timeout of 2 seconds is checked only as a configured value; no test shows that it takes effect. The total limit of 10 seconds covers the case.

**EP-003-R06 · INFO · OPEN** – Files outside the lists of the plan: `syncRetry.ts`, `photoUpload.ts`, `photoRetake.ts`, `LostPhotos.tsx`, `DriverHomeScreen.tsx`, `TemporaryFailure`, `DriverEventItemReader`, `IntegrationTestBase`, `e2e/support/api.ts` and new test classes. All serve the tasks and are explained in the implementation report, except the helper files of T04 and T03, which are normal parts of the change.

### Findings of the verification

| Finding | Result | Evidence |
| --- | --- | --- |
| EP-003-V08 | stays OPEN | The office part of EP-003-T04-AC2 needs EP-004-T03 and T04 |
| EP-003-V10 | CLOSED | Tab 5 says that the proof keeps the time of the event; `LostPhotos.tsx` prints the real time on the new photo |
| EP-003-V11 | CLOSED | Isolation starts with single events, `MAX_PROBES` = 3; TC-009-U2 limits the first hour to 20 requests |
| EP-003-V12 | CLOSED | A batch ends before an SOS (`sosAt`); TC-008-U4 |
| EP-003-V13 | CLOSED | `invalidEvents` are counted in the use case; `markTripSeen` test in `quarantine.test.ts` |

### Checked without a finding

- Idempotency: events saved before a 503 return as `DUPLICATE`; `PhoneLocationsRecorded` has the ID of the driver event, and `PhoneLocationsListener` checks it.
- Transactions: one per event; an exception rolls back the event together with its published events.
- HEAD on a missing photo: the server role has `s3:ListBucket` (`iam.tf:47`), so S3 answers 404 and not 403; the event is refused and does not cause endless 503.
- Late proof: `DriverStopActions.completeTask` accepts it after the departure from the stop, with `out_of_order`.
- Deletion on the phone: only after the four final results.
- Personal data: the log has event ID, type and exception class; quarantine reasons have only a code.
- API: no new field; the request schema is unchanged by unit test.

### Criteria

| Criterion | Result |
| --- | --- |
| T01-AC1, AC2, AC3 | VERIFIED: `syncRetry.test.ts`, `quarantine.test.ts` |
| T02-AC1, AC2 | VERIFIED by unit tests; the browser flow waits for CI |
| T03-AC1 | OBSERVED: code and unit tests; integration tests wait for CI |
| T03-AC2 | VERIFIED: `ProcessDriverEventsBatchUseCaseTest` |
| T04-AC1 | Not met (R02) |
| T04-AC2 | Driver part observed; office part open (V08) |
| T05-AC1 | VERIFIED for each operation in `S3FileStorageTest`; the integration test waits for CI |
| T06-AC1 | The threshold works locally; the display in the PR waits for CI |

Tests run again in this review: `npx vitest run src/sync src/trips` in `apps/driver`: 9 files, 96 tests passed. The other results are from the same day and the same code.

### Not reviewed

- No CI run exists, because nothing is pushed: `DriverEventIsolationIT`, `StorageTimeoutIT`, `OpenApiExportIT`, both new Playwright flows and the new steps of `pr.yml` have never run.
- Behaviour on real phones, and against the real S3.

## Round 2 · 2026-12-23 · APPROVED_WITH_CONDITIONS · uncommitted working tree on b7704bb

Reviewed: the corrections of R01 to R04 (batch 3 of the implementation report) and the code they rely on. Since round 1 only these files of the application changed: `driverDb.ts`, `photoCapture.ts`, `photoUpload.ts`, `syncEngine.ts`, `photoRetake.ts`, `vi.ts`, `ProcessDriverEventsBatchUseCase.java`, and the tests `photoLoss.test.ts` and `ProcessDriverEventsBatchUseCaseTest.java`. This round ran in a session with a short summary of the earlier work, not with its reasoning. The other changes in the working tree are the same as in round 1 and were not reviewed.

Conditions:

1. CI must be green: all `CI_PENDING` rows in section 11 of the plan. There is no remote branch and no CI run yet.
2. EP-003-V08 (MAJOR) stays OPEN. The rules ask for CHANGES_REQUIRED when a MAJOR finding is open. It is not applied here, because V08 is the condition set by the verification and nothing in EP-003 can solve it: it needs EP-004-T03 and EP-004-T04. It still stops the acceptance of EP-003-T04 and of the plan.
3. EP-003-R07 (MINOR) is open.

### Findings of round 1

| Finding | Result | Evidence |
| --- | --- | --- |
| EP-003-R01 | CLOSED | `syncEngine.ts:652` sends refused, intact photos again; `photoRetake.ts:57` releases the event. Repeated independently with the real `uploadBlobToS3`: five photos with 403, then S3 works, one manual sync sends all five events in order. Side effect: R07 |
| EP-003-R02 | CLOSED | `photoUpload.ts:26` compares the SHA-256. Repeated: the damaged photo is set aside without a PUT, the later event is sent in the same run |
| EP-003-R03 | CLOSED | `syncEngine.ts:668` ends the uploads after a network error or time limit. Repeated with 10 photos: one PUT, and the event before the photos is sent. One time limit of up to 120 seconds per run remains, as recommended |
| EP-003-R04 | CLOSED | `ProcessDriverEventsBatchUseCase.java:88-98` maps temporary errors of the whole use case; `temporaryErrorBeforeTheFirstEventAnswers503`. Loading the session still gives 500; Đ-61 point 2 says so |
| EP-003-R05, R06 | OPEN (INFO) | Unchanged, no action needed |

### New finding

**EP-003-R07 · MINOR · OPEN** – Sending a refused photo again can delay events that have nothing to do with it by up to 5 minutes.

- Place: `frontend/apps/driver/src/sync/syncEngine.ts:652-672` and `:467`. If the retry of a `FAILED` photo ends with a temporary error, `failedAt` stays old, so the photo is due again in every run, not once per hour. The error is also returned as `photoError`, and `waitAfter` then raises the general wait to 300 seconds.
- Reproduce: one photo gets 403 and becomes `FAILED`. One hour later S3 answers 500, or cannot be reached while our server works. The driver records an arrival every 7 minutes, with the timer every 20 seconds. The arrivals leave the phone 20 to 280 seconds late, with 46 PUTs in one hour. Control with a photo that is not sent again (`PHOTO_UNREADABLE`): 0 seconds and 0 PUTs. Run on 2026-12-23 with a temporary test outside the repository.
- Business impact: the office sees arrivals up to 5 minutes late during such an outage. Nothing is lost, the order stays, an SOS is not affected, and "sync now" skips the wait.
- Technical impact: a photo that was set aside so that it holds up nothing does hold up other events. Tab 5 says "at most once per hour" for the automatic retry, which is not true in this case.
- Correction: after any failed retry of a `FAILED` photo store the time of the attempt (`failedAt`), and do not return its error as `photoError`; only errors of `PENDING` photos may cause the general wait. Test: the scenario above, with the arrival sent in the same run and at most one retry per hour.

### Checked without a finding

- Photo retaken while the old one is being sent: `update` of a deleted photo changes nothing, so the event is not released by the old key (`syncEngine.ts:525`, `:538`).
- Two photos, one damaged: the event is released only when none is `FAILED`; a `PENDING` one still holds it back.
- The address request answers 400, 422 or 426 by rule, never 403 or 404 for a single photo (`CreateDriverUploadUseCase`, `DriverUploadKeyPolicy`), so no photo is treated as temporary without end for such a reason.
- 503 from the use case carries `Retry-After` (`GlobalExceptionHandler.respond`). Logs hold only the event ID and the class of the error.
- `api/openapi.yaml` and the generated client have no difference to the base commit.

### Criteria

| Criterion | Result |
| --- | --- |
| T03-AC1 | OBSERVED, as in round 1: `DriverEventIsolationIT` waits for CI |
| T04-AC1 | VERIFIED by unit tests and the repetition above; the browser flow waits for CI. R07 delays events, it does not stop them |
| T04-AC2 | Driver part observed; office part open (V08) |
| T06-AC1 | The display in the PR waits for CI |

Tests run in this round: `npx vitest run` in `apps/driver`: 167 tests passed. `./mvnw -o test` with the 8 unit and architecture test classes of T03 and T05: 74 tests, 0 failures. The full `verify` runs of batch 3 were not repeated.

### Not reviewed

- As in round 1: nothing that needs CI has ever run, and neither real phones nor the real S3 were used.
- The two new Playwright flows and the integration tests were only read.

## Round 3 · 2026-12-23 · APPROVED · ebb76f0

Reviewed: the correction of R07, the office part of V08 that EP-004 built, and the [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489) of `ebb76f0`, in which every job passed. Not independent: same session as the work on EP-004.

### Findings

| Finding | Result | Evidence |
| --- | --- | --- |
| EP-003-R07 | CLOSED | `syncEngine.ts:1185` (`uploadPhotos`): an error of a `FAILED` photo stores the time of the attempt and is not returned as `lastError`. `photoLoss.test.ts` repeats the scenario of round 2: arrivals leave in the same run, one attempt per hour. Run again: 31 tests passed |
| EP-003-V08 | CLOSED | The phone reports an event with a lost photo (`handover.test.ts`, TC-103-U3). `GetUndeliveredEventUseCase` asks the storage for each photo; `UndeliveredEventDialog.tsx` shows the stop and the missing photos (`undelivered.test.tsx`, TC-104-U1 and U2). EP-004-T03 and T04 are ACCEPTED |
| EP-003-R05, R06 | OPEN (INFO) | Unchanged |

### Criteria

| Criterion | Result |
| --- | --- |
| T02-AC1, AC2 | Also confirmed in the browser: TC-009-E1 |
| T03-AC1 | VERIFIED: `DriverEventIsolationIT`, 5 tests on a real database |
| T04-AC1 | Also confirmed in the browser: TC-105-E1 |
| T04-AC2 | VERIFIED: driver TC-105-E1, office as above. No single browser flow covers the office view of a missing photo |
| T05-AC1 | Also confirmed by `StorageTimeoutIT` |
| T06-AC1 | VERIFIED: values printed in the job `frontend`; the failure below the threshold was shown locally (TC-606-I1), not in CI |

All tasks are `ACCEPTED`.

### Not reviewed

- Real phones and the real S3.

### Final acceptance · 2026-12-23

`check EP-003 --for accept` was OK. The project owner accepted EP-003 in the chat. The ENG tasks are `IN_REVIEW` in the backlog, not `DONE`, because `DONE` needs the merge of pull request 115.
