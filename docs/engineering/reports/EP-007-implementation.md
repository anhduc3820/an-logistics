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
