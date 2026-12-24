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
