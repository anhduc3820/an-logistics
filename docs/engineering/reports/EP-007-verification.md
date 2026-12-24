# EP-007 - Verification

## Round 1 · 2026-12-24 · NEEDS_REVISION · commit 6da4320

One CRITICAL finding (V01) is corrected in the plan and must be confirmed by a second round. One question needs an answer from the project owner (V09). Java paths are below `backend/src/main/java/vn/anlogistics/tms/`, app paths below `frontend/apps/driver/src/`.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Incomplete (V01, V08), unclear (V09) | Same wording as ENG-013 and ENG-014; DEC-03 is final in Đ-60; two of the five remedies of DR-02 were missing (`docs/project-audit/14-business-scenario-validation.md`, DR-02) |
| 2 Existing implementation | Main facts true, two out of date (V05) | Section 3 of the plan, all rows now VERIFIED |
| 3 Reuse | Corrected (V02, V06) | `trips/sosNotice.ts`, `vi.emergency.received`, `UndeliveredEventListener.sosTitle`, `HandlerDecision.appliedWithFlags` |
| 4 Feasibility, architecture | Corrected (V01, V02) | dispatch may call fleet but not execution or identity (`dispatch/package-info.java`); shift state must travel in the event |
| 5 Database | T01 needs nothing; T03 adds one nullable column (V01) | `trip_id` is nullable in `V202612060900__execution_create_core_tables.sql:10` and `V202612101300__execution_create_incidents.sql` |
| 6 API | Additive | `flags` is an array of strings in `api/openapi.yaml`; two new nullable fields in `WorkItemView` |
| 7 Security, personal data | Corrected (V01, V11) | No new endpoint; BR-28 is enforced before the handler |
| 8 Transactions, failure | Corrected (V06, V07) | `sync/syncEngine.ts:458-568`, `api/driverApi.ts:132` |
| 9 Tests | Corrected (V03, V12) | Four tests added |
| 10 Criteria | Three added, T02-AC1 open (V09), T02-AC2 with condition (V10) | Source criteria unchanged |
| 11 Tasks | Corrected (V01, V03) | T03 added after T01; T02 and T03 have no shared files |

### Findings

**EP-007-V01 · CRITICAL · FIXED** – The office cannot see who pressed SOS. `IncidentListener` receives `driverUserId` but writes only the fixed title "Tài xế bấm SOS"; `WorkItemView` has no driver (`dispatch/application/WorkItemViews.java:14-29`) and the list shows severity, title, time and status (`frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx:78-105`). Outside a shift there is usually no trip either, so the alert that this plan makes possible leads to nobody. DR-02 assumes that "the dispatcher still gets the name and phone"; that is not true. Correction: new task T03, with the driver stored in the work item, and name and phone read at display time.

**EP-007-V02 · MAJOR · FIXED** – The plan wants a title for "outside a shift", but `SosRaised` does not carry the shift state, and dispatch may not ask execution. It also lacks the time of pressing: an SOS that was refused shows this time today (Đ-62), an accepted one after hours without network would not. Correction: two nullable fields, because events of the previous version may still be in the outbox (pattern: `shared/events/order/OrderCompleted.java`, `paperworkRequired`).

**EP-007-V03 · MAJOR · FIXED** – Files missing in T01: `SosRaised`, `IncidentListener`, tab 4, `docs/dinh-chinh-dac-ta.md`, and `TripStopExecutionPropertyTest.java:517`, whose model refuses an SOS without a shift. The integration test for SOS is in `StopIssuesIT.java:187`, not in `TripEventsIT`. Tab 5 describes the refusal at lines 89, 155 and 182.

**EP-007-V04 · MINOR · CLOSED** – `OUTSIDE_SHIFT` does not fit the flags in use (`clock_skew`, `geofence_mismatch`, `out_of_order`). Now `outside_shift`, as DR-02 suggests.

**EP-007-V05 · MINOR · CLOSED** – "Nobody is alerted" is out of date: since EP-004 the phone reports each refused SOS through `events/undeliverable`, with work item and notification. The task is still needed: DEC-03 is final, and the detour depends on a second request. "The bar is hidden" is not exact: only the button is (`screens/EmergencyBar.tsx:155`).

**EP-007-V06 · MAJOR · FIXED** – The panel keeps its state in the component and shows "sending" for ever when the phone believes it is online (`screens/EmergencyBar.tsx:125-133`). `readSosNotice` already gives the real state after a restart. One request may take 30 seconds, and the report to the office as long again, so "30 seconds without an answer" cannot wait for the request. Correction: own timer from `createdAt` of the queued SOS.

**EP-007-V07 · MINOR · CLOSED** – A driver starts a trip offline and presses SOS. The SOS is sent before `TRIP_STARTED`, so the server sees no shift. Today it is refused, reported, and accepted later with its location. After T01 it is accepted at once, marked `outside_shift`, and the location is lost. DEC-03 covers this, and no screen shows the location of an incident. The title must not claim that the driver is off duty.

**EP-007-V08 · MAJOR · FIXED** – Remedy 3 of DR-02 was missing: the local shift mark stays after the server closed the shift, so the phone still reads its position for an SOS, against BR-28 and tab 5 ("Vị trí điện thoại"). `useInShift` also controls the incident form and `captureLocation` (`App.tsx:268-273`) and must not be opened for everybody. T02-AC3 and TC-014-U3 added.

**EP-007-V09 · MAJOR · OPEN** – ENG-014 shows "received" only after a result other than `REJECTED`. The code of EP-004, which is newer, shows "SOS đã tới văn phòng" as soon as the office has confirmed the report (`screens/UpdateRequiredScreen.tsx`, `App.handover.test.tsx`, TC-103-U13), and tab 5 treats both as the end of the alarm. Following the source literally gives two screens that contradict each other. **Question to the project owner:** does a confirmation through `events/undeliverable` count as "received"? Recommended: yes, always with the call button, because the office has the same `CRITICAL` work item.

**EP-007-V10 · MAJOR · OPEN** – Bootstrap has no company number (`execution/application/GetDriverBootstrapUseCase.java`, `DriverAppSettings`), so the fallback of ENG-014 does not exist. `sos.hotline` is empty by default. Condition: T02-AC2 holds only with a filled hotline, enforced by EP-012-T03 (blocked by DEC-11).

**EP-007-V11 · MINOR · CLOSED** – "Rate limiting stays as for other events": `events:batch` has none; only `client-logs` and `events/undeliverable` do.

**EP-007-V12 · MAJOR · FIXED** – The present unit test mocks `DriverEventContext`. `acceptedLocation()` would then be empty anyway, and TC-013-U2 would pass without the rule. It now runs through `DriverEventBatchEngine`, and the integration test checks the stored rows. `breakdown-transfer.spec.ts` uses REST only, so TC-014-E1 does not test the app; button and texts need a check on a device.

### Not checked

- NEEDS_VERIFICATION: that the outbox reads old `SosRaised` rows without the new fields. The pattern is in use for `OrderCompleted`, but no test was run here.
- NEEDS_VERIFICATION: that the previous version ignores the new fields after a rollback.
- No test was run; this round read code and documents only.

### After the round

2026-12-24: the project owner answered V09 in the chat: yes, a confirmation through `events/undeliverable` counts as "received", with the call button. Written into sections 5, 7 (T02, T02-AC1) and 8 of the plan. V09 is FIXED until round 2 confirms it.

## Round 2 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 6da4320

Checked: the FIXED findings of round 1, the sections changed since then, and the code that they touch. No BLOCKER or CRITICAL finding is open. Application code has not changed since round 1.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Pass | Section 2 unchanged; T02-AC1 changed only by the owner's answer (V09); remedies 1 to 4 of DR-02 are covered, remedy 5 is EP-012-T03 |
| 2 Existing implementation | Pass | `IncidentEventHandler.java`, `EmergencyBar.tsx`, `sosNotice.ts`, `syncEngine.ts` read again |
| 3 Reuse | Pass | `sosTitle`, `readSosNotice`, `IdentityApi.findUserProfile` |
| 4 Feasibility, architecture | Pass | dispatch may call fleet, fleet may call identity (`package-info.java` of both); `UndeliveredEventReceived` and `IncidentReported` already carry the driver |
| 5 Database | Pass | One nullable column |
| 6 API | Pass | Two nullable fields; `api/openapi.yaml` is in T03. Apps in use treat `APPLIED_WITH_FLAGS` as final (`sync/syncEngine.ts:130-133`) |
| 7 Security, personal data | Corrected (V13) | Default roles with `trip.read` have `fleet.read` (`R__zz_identity_default_roles.sql`), and `DriverDto` already carries the phone |
| 8 Transactions, failure | Pass, one open check (V16) | `createdAt` is stored in the outbox (`db/driverDb.ts:60`) |
| 9 Tests | Corrected (V13, V16) | `DriverEventBatchEngine.processSingle` applies `LocationPrivacyPolicy` before the handler, so TC-013-U2 tests the rule |
| 10 Criteria | Corrected (V15) | T02-AC3 |
| 11 Tasks | Corrected (V14) | T02 and T03 still share no file |

### Findings

**Round 1:** V01, V02, V03, V06, V08, V09 and V12 are confirmed and CLOSED. V10 stays OPEN with its condition: EP-012-T03 must enforce a filled `sos.hotline` before the pilot.

**EP-007-V13 · MAJOR · FIXED** – `AssignWorkItemUseCase.java:41-49` and `CloseWorkItemUseCase.java:46-54` put the whole `WorkItemView` into the audit log as before and after. If `WorkItemViews.view` filled the new fields, name and phone would go into a log that is never changed or deleted, against T03-AC2. The planned test did not name these entries. Correction: only the list fills the fields. Condition: TC-007-I1 in EP-007-T03 also checks the entries of assigning and closing.

**EP-007-V14 · MINOR · CLOSED** – Files missing. T01: `UndeliveredEventListener.java` (shared title) and `TripNotificationListenerTest.java:45,59`, which calls the constructor of `SosRaised` and would not compile. T02: `DriverHomeScreen.tsx:313` and `TripDetailScreen.tsx:312`, which pass `hasOpenShift` to the bar. T03: `vi.ts` of the admin feature, because texts may not stand in JSX.

**EP-007-V15 · MINOR · CLOSED** – T02-AC3 said "after the server closed the shift", but the app loads the bootstrap only at start and login (`App.tsx`, `session/resolveSession.ts`). The criterion now follows DR-02: "when the server reports no open shift". The rest is recorded in section 9; the server drops the position in any case.

**EP-007-V16 · MINOR · OPEN · NEEDS_VERIFICATION** – Not tested: that the outbox reads a stored `SosRaised` without the new fields, and that the previous version ignores them after a rollback. Condition: TC-013-U3 in EP-007-T01.

### Not checked

- No test was run; this round read code and documents only.
- `*IT`, Playwright and the trial on a device run later (CI, staging).
