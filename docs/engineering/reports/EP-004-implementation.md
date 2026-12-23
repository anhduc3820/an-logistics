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
