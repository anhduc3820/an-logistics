# EP-007 - Implementation report

## Batch 1 · 2026-12-24 · T01, T02, T03 · 104fed4

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| T01 | `SosRaised`, `IncidentEventHandler`, `IncidentListener`, `UndeliveredEventListener`; tests `IncidentEventHandlerTest`, `IncidentListenerTest` (new), `SosRaisedTest` (new), `TripNotificationListenerTest`, `TripStopExecutionPropertyTest`, `StopIssuesIT`; tabs 2, 4, 5; Đ-60 (DEC-03), Đ-66 | Before the change: 10 run, 6 failures, 1 error. After: `./mvnw -B -o verify -DskipITs`: Tests run: 1112, Failures: 0, Errors: 0 |
| T02 | `sosNotice.ts`, `EmergencyBar.tsx`, `DriverHomeScreen.tsx`, `TripDetailScreen.tsx`, `UpdateRequiredScreen.tsx`, `resolveSession.ts`, `vi.ts`; tests `EmergencyBar.test.tsx`, `resolveSession.test.ts` (new), `App.handover.test.tsx`; `e2e/sos-outside-shift.spec.ts` (new), `e2e/README.md`; tab 5 | Before: 10 failed, 9 passed. After: `pnpm verify`: exit 0, driver 252 passed |
| T03 | Migration `V202612241100`, `WorkItemStore`, `WorkItemViews`, `ListWorkItemsUseCase`, both listeners, `FleetApi`, `FleetFacade`; `openapi.yaml`, `schema.d.ts`; `WorkItemsPanel.tsx`, `vi.ts`; tests `ListWorkItemsUseCaseTest` (new), `CloseWorkItemUseCaseTest`, both listener tests, `StopIssuesIT`, `dispatch.test.tsx`; tabs 3, 4; Đ-66; `CLAUDE.md` | Web before: 2 failed, 17 passed. After: `pnpm verify`: exit 0, admin 116 passed |

Integration tests ran locally in WSL on real PostGIS and Redis, in two parts: 50 and 976 run, 0 failures. This was a selection of the affected classes, not the full suite.

Deviations from the plan:

- **T03, backend tests were written together with the code**, so no failing run was seen for them. The web test was seen failing first.
- T02: any failed attempt shows "not sent, please call" at once, without waiting for the 30 seconds. "Đã hiểu" is hidden while the SOS is being sent, so that the driver does not dismiss the notice before the answer.
- T02: `App.tsx` needed no change.
- `CloseWorkItemUseCaseTest` and the new test files were not in the file list; the first only follows the new constructor.
- DEC-03 is updated in Đ-60, as that entry demands. Đ-66 holds only the additional decisions.

Open issues:

- **V10:** without a company number (EP-012-T03) the app has no call button; it then asks the driver to call the office.
- **V16, rollback:** the previous version rejects unknown fields. An `SosRaised` that is unprocessed at the moment of a rollback stays in the outbox until the new version is deployed again. Đ-66, point 5, says what to check.
- **TC-103-U5** (rejected end of shift, not part of this plan) failed once in `pnpm verify` while the backend suite ran in parallel. It then passed 6 of 6 times alone, in the whole driver suite and in a second `pnpm verify`. The failing test took 1442 ms and `findByText` waits 1000 ms, so a timeout under load is likely, but this is not proven. The test was not changed.
- `CI_PENDING`: the full `*IT` suite and the Playwright flow TC-014-E1.
- EP-006 was merged (PR 117) before the commit; the branch now starts from `7a9b77e`, whose content equals the base commit of the plan.

Next task: none; `/review-plan EP-007`

## Batch 2 · 2026-12-24 · corrections of review round 1 (R01, R02, R03, R08) · 3faf709

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R01 | `docs/huong-dan/truc-dem.md`, `tai-xe.md`, `dieu-phoi.md` | none, text only |
| R02 (T02) | `resolveSession.ts`, `useInShift.ts`, `tripStore.ts`, `localEffects.ts`, `resolveSession.test.ts`; tab 5 | Before: 3 failed, 5 passed. After: `pnpm verify`: exit 0, driver 258 passed |
| R03 (T03) | `DriverContact.tsx` (new, moved out of `WorkItemsPanel.tsx`), `HomePage.tsx`, `HomePage.test.tsx` | Before: 1 failed, 3 passed. After: `pnpm verify`: exit 0, admin 117 passed |
| R08 (T02) | `EmergencyBar.tsx`, `EmergencyBar.test.tsx` | Before: 1 failed, 10 passed. After: 11 passed |

- **R02:** a bootstrap without a shift marks the local trips as outdated. They do not count as a shift until the trips are downloaded or the driver starts a trip.
- **R08, a new finding:** TC-014-U3 failed in the first full run and in 1 of 4 runs alone. The SOS button used the `captureLocation` of the moment of pressing. When the shift state changed during the 2 seconds, the phone still read its position. The bar now uses the latest one when it sends. After that TC-014-U3 passed in 12 of 12 runs.

Deviations from the plan: the files of R02 and R03 that the plan does not list (`useInShift.ts`, `tripStore.ts`, `localEffects.ts`, `HomePage.tsx`, `DriverContact.tsx`). The backend is unchanged since batch 1, so its suite was not run again.

Open issues: as in batch 1. The advice in `truc-dem.md` for an SOS without a known driver (call the drivers of the running trips one by one) was written here and needs the consent of the project owner.

Next task: none; `/review-plan EP-007`, round 2

## Batch 3 · 2026-12-24 · corrections of review round 2 (R09, R10)

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R09 (T02) | `localEffects.ts`, `useInShift.ts`, `resolveSession.test.ts`; tab 5 | Before: 3 failed, 9 passed. After: lint, typecheck, test and build of the workspace exit 0, driver 262 passed |
| R10 | `docs/dinh-chinh-dac-ta.md`: index rows for Đ-63 to Đ-66 | none, text only |

- **R09** had two ways. The replay of a handed-over `TRIP_STARTED` set the shift mark; now only an event that is still on the phone sets it. The replay also shows the trip as `IN_PROGRESS`, which counts as a shift; now such a trip does not count while the server still reports `DISPATCHED` or `ACCEPTED`. The trip itself is shown as before.
- **Effect for the driver:** if the office holds the start of the trip and the app is opened again before the office enters it, the incident form is hidden and no position is read. The server would refuse both, because it has no shift. SOS works.
- **R10** also adds the rows that EP-006-R05 misses. The state of that finding in EP-006 was not changed.

Deviations from the plan: `localEffects.ts` and `useInShift.ts` are not in its file list (as in batch 2). The backend is unchanged.

Open issues: V10, and the consent of the project owner to the advice in `truc-dem.md` (batch 2).

Next task: none; `/review-plan EP-007`, round 3
