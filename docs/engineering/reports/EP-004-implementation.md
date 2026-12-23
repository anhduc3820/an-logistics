# EP-004 - Implementation

## Batch 1 · 2026-12-23 · T01, T02, T03, T04 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-004-T01 | `apps/driver/src` (`db`, `sync`, `session`, `trips`, `App.tsx`, `vi.ts`), e2e spec, tab 5 | `npx vitest run --coverage`: 187 passed (TC-101-U1 to U6). TC-101-E1 waits for CI |
| EP-004-T02 | Migration `V202612231000`, `ReportUndeliveredEventsUseCase`, `UndeliveredEventListener`, `CloseWorkItemUseCase`, both batch use cases, `TripNotificationListener`, tabs 3, 4, 7, Đ-62 | 104 selected backend tests and `DriverEventItemReaderTest` (14) passed. TC-102-I1 to I7 wait for CI |
| EP-004-T03 | New `sync/handover.ts`, `trips/sosNotice.ts`; `sync/syncEngine.ts`, `db/driverDb.ts`, `session`, `screens`, `App.tsx`, `vi.ts`, e2e spec, tab 5 | `npx vitest run --coverage`: 27 files, 231 passed (TC-103-U1 to U14). TC-103-E1 waits for CI |
| EP-004-T04 | New `Get`/`ResolveUndeliveredEventUseCase`, `UndeliveredEventController`, `UndeliveredEventDialog.tsx`, `UndeliveredContent.tsx`; `backfillForm.ts`, `BackfillDialog.tsx`, `WorkItemsPanel.tsx`, `WorkItemViews`, contract, tab 4, Đ-62 | `OfficeUndeliveredEventUseCasesTest` 7 passed, admin suite 108 passed (TC-104-U1 to U3). TC-104-I1, I2, E1 wait for CI |

Full suites at the end: `./mvnw -B verify -DskipITs`: 1000 tests, 0 failures, BUILD SUCCESS. `pnpm verify`: exit 0 (admin 108, driver 231).

Deviations from the plan:

- The batch has four tasks instead of three; the full suites ran once after T03 on the backend and once for everything at the end.
- T01: a change of the owner also clears the local shift. Events without an owner, written by an old open tab, are adopted. There is a screen for a storage error. Events with `OWNER_UNKNOWN` count as events of another driver.
- T02: the metric keeps at most 60 reasons, then `OTHER`. Coordinate keys inside `payload` are dropped. An invalid reason becomes `UNSPECIFIED`, a time outside 2000 to 2100 is left empty, an item without `eventId` is skipped. An automatic resolution is written to the audit log.
- T03: entries in `handedOver` survive a forced end of the session. A failed automatic handover waits 5 minutes. End of shift waits for a running sync. A change of the owner clears the cached session. The SOS message is also shown outside a shift until it is confirmed. Logout with an empty queue needs no run.
- T03: the two one-hour tests in `syncRetry.test.ts` got a time limit of 30 s. They take about 1.5 s alone with coverage and exceeded 5 s once under load.
- T04: photos have two flags, uploaded and usable as a document photo. The office sees names, not the pictures. `resolve` answers 204. "Enter now" is also hidden when the stop or task is no longer in the trip.
- T04: if the office changes the result of the task, the original event ID is kept, so that the driver's copy still becomes `DUPLICATE`.
- T04: fields that the form cannot edit, for example the driver's note, are sent as the driver recorded them.

Open issues:

- `VietmapGeocodingProviderTest.reverseReturnsTheNearestAddressAtThePinnedPoint` (masterdata, not touched here) failed once in the full backend run after T03 and once of three times alone; it passed in the last full run. Its client has a time limit of 500 ms. Presumed cause: a slow first request; not confirmed.
- `api/openapi.yaml` was written by hand. `OpenApiExportIT` in CI may show a different order.
- EP-004-V30: TC-101-E1 on a real device with full storage is needed before the release to phones.
- The PR is far above 400 changed lines.

Next task: none. Run `/review-plan EP-004`.

## Batch 2 · 2026-12-23 · corrections of review round 1 · not committed

| Finding | Files changed | Tests |
| --- | --- | --- |
| EP-004-R02 (T02, T03) | `photoRetake.ts`, `handover.ts`; `ReportUndeliveredEventsUseCase.java`, `UndeliveredEventStore.java`; Đ-62, tabs 4 and 5 | `handover.test.ts`: refused and quarantined after a retake, retake during a report. `ReportUndeliveredEventsUseCaseTest`: 14 passed. `UndeliveredEventsIT`: CI |
| EP-004-R01 (T03) | `driverDb.ts`, `syncEngine.ts`; tab 5 | `handover.test.ts`: five new tests. Whole file: 42 passed |
| EP-004-R03 (T04) | `GetUndeliveredEventUseCase.java`, `api/openapi.yaml`, `schema.d.ts`, `UndeliveredContent.tsx`, `UndeliveredEventDialog.tsx`, `BackfillDialog.tsx`, `vi.ts`; Đ-62, tab 4 | `OfficeUndeliveredEventUseCasesTest`, `undelivered.test.tsx` |

Suites: `./mvnw -B verify -DskipITs` 1003 tests, BUILD SUCCESS. Driver 238, admin 109 passed; typecheck, lint and build of the frontend passed.

What changed:

- R02: a retake removes the mark "reported", and the phone deletes an event only if the confirmed content is still the current one. The intake replaces the content of an `OPEN` row for the same reporter and raises `version`.
- R01: events without an owner are reported in a normal run of whoever is logged in, then their photos are uploaded. They leave the phone when they are confirmed and every photo is on S3 or unreadable.
- R03: photos have the additional field `checked`. After the first storage failure the server asks no more.

Deviations from the recommendation of the review:

- R01: a logout run does not touch events without an owner. An error there could otherwise block the logout of a driver whom they do not concern. The next normal run takes them.
- R02: `version` protects "dismiss". An open later-entry dialog still sends the content that it has loaded, because the later entry checks no version. The office has chosen a document for it, and the original ID is kept.

Open issues: EP-004-R04 is unchanged; the project owner accepted the risk on 2026-12-23. For EP-004-R03 no failing run was recorded before the correction. `api/openapi.yaml` was changed by hand; CI compares it.

Next task: `/review-plan EP-004`, round 2.

## Batch 3 · 2026-12-23 · T03, correction of EP-004-R08 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-004-T03 | `frontend/apps/driver/src/App.handover.test.tsx` | `npx vitest run src/App.handover.test.tsx`: 9 of 12 runs failed before, 15 of 15 runs passed after the change |

Suites: `pnpm verify`: admin 109, driver 238 passed, both apps built. `./mvnw -B verify -DskipITs`: 1003 tests, BUILD SUCCESS.

What changed: the first test TC-103-U13 waits until the first attempt has written its retry time, the last thing it stores before it releases the SOS lock. Only then the clock moves. One step of 20 seconds must still be enough, so the test did not become weaker. No application code changed.

Deviations from the plan: none.

Open issues: all `CI_PENDING` rows, EP-004-V30, and the exception to EP-004-T03-AC1 that the project owner must confirm.

Next task: none. Run `/review-plan EP-004`, round 3.

## Batch 4 · 2026-12-23 · T04, corrections of EP-004-R10 and R11 · pull request 115

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-004-R10 | `UndeliveredEventsIT.java` | Compiles; runs only in CI |
| EP-004-R11 | `api/openapi.yaml`, `schema.d.ts` | `pnpm -r typecheck` passed; the comparison runs only in CI |

What changed: TC-104-I2 sends to the later entry only the fields that the office screen sends. `api/openapi.yaml` is the file that CI generated; only the order of one schema differs. No application code changed.

Deviations from the plan: none.

Open issues: the assertions of TC-104-I2 after the later entry have never run before, so CI can still show a new problem there. Playwright, EP-004-V30 and the exception to EP-004-T03-AC1 stay open.

Next task: none. Run `/review-plan EP-004`, round 4, with the CI results.

## Batch 5 · 2026-12-23 · T01, correction of EP-004-R12 · pull request 115

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| EP-004-R12 | `driverApi.ts`, `resolveSession.ts`, `App.test.tsx`, `App.handover.test.tsx` | `npx vitest run`: 238 passed; typecheck, eslint and build passed; built app in Chrome asks for trips after login |

What happened: five Playwright tests with the real driver app failed in CI because no trip appeared. The type of the answer of `/api/v1/me` was written by hand with `userId`, but the contract says `id`. The wrong name is older than this plan. It became fatal with EP-004-T01, which synchronises only for a known owner.

What changed: the type now comes from the OpenAPI contract, and the mock data of the tests is checked against it.

Deviations from the plan: none.

Open issues: the steps of the Playwright tests after the trip list have not run yet, so CI can still show a new problem. Phones that used an earlier build stored no owner; their waiting events go to the office as "owner unknown" after the update, as designed in EP-004-T01.

Next task: none. Run `/review-plan EP-004`, round 4, with the CI results.
