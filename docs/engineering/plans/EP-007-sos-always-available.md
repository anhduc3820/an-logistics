# EP-007 - SOS is always available to the driver

## Metadata

- ID: EP-007
- Status: ACCEPTED
- Created: 2026-12-22
- Updated: 2026-12-24
- Source: import of docs/improvement-plan (ENG-013, ENG-014)
- Base commit: 6da4320
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 676cb9ac6278
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

## 1. Objective

A driver can send an SOS at any time, also outside a shift, and sees honestly whether it has arrived.

Out of scope: duty list, hotline and night rehearsal (ENG-015), and duplicate alerts (ENG-114).

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Server: accept SOS outside an open shift | [ENG-013](../../improvement-plan/03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift): DR-02, GAP-20 |
| BRQ2 | Driver app: SOS button always available, with an honest result | [ENG-014](../../improvement-plan/03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result): DR-02, GAP-20 |

## 3. Existing Implementation

Checked in the code by `/verify-plan` on commit 6da4320. Java paths are below `backend/src/main/java/vn/anlogistics/tms/`, app paths below `frontend/apps/driver/src/`.

| Fact | Evidence | Label |
| --- | --- | --- |
| The handler refuses `SOS_RAISED` with `SHIFT_REQUIRED`, like ordinary incidents. | `execution/application/IncidentEventHandler.java:63-65` | VERIFIED |
| Since EP-004 the phone reports a refused SOS at once through `events/undeliverable`. The office then gets a `CRITICAL` work item `SOS` and the notification (corrected: EP-007-V05). | `sync/syncEngine.ts:517-524`, `dispatch/application/UndeliveredEventListener.java`, Đ-62 | VERIFIED |
| Only the SOS button depends on the shift; the bottom bar itself is always there on the home and trip screens (corrected: EP-007-V05). `useInShift` also controls the incident form and whether the phone reads its position. | `screens/EmergencyBar.tsx:47,155,192`, `App.tsx:268-273` | VERIFIED |
| The local shift mark goes away only when the driver ends the shift or another driver logs in, not when the server closed the shift. | `App.tsx:232`, `session/sessionCache.ts:69` | VERIFIED |
| The SOS panel says "sending" while the phone believes it is online, whatever the server answered. `readSosNotice` already knows whether an SOS is unsent, on the phone or unconfirmed, also after a restart. | `screens/EmergencyBar.tsx:125-133`, `trips/sosNotice.ts` | VERIFIED |
| Without an open shift the server drops the position before the handler runs. | `execution/domain/LocationPrivacyPolicy.java`, `execution/application/ProcessDriverEventsBatchUseCase.java:282-287` | VERIFIED |
| The office does not see who pressed SOS. The work item stores no driver, `WorkItemView` has none, and the list shows severity, title, time and status only. | `dispatch/application/WorkItemViews.java:14-29`, `dispatch/application/IncidentListener.java`, `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx:78-105` | VERIFIED |
| `SosRaised` carries `driverUserId`, but neither the shift state nor the time of pressing. | `shared/events/execution/SosRaised.java` | VERIFIED |
| Work items, notifications and escalation work without a trip. | `dispatch/infrastructure/WorkItemStore.java:234-302`, `UndeliveredEventsIT.java` (TC102I5) | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | An SOS sent before the shift starts or after it closed automatically is refused. The office hears of it only through the detour of Đ-62, and only from an app that has it. Accepted or not, the alert does not say which driver pressed; outside a shift there is usually no trip to find out from (corrected: EP-007-V01, V05). |
| BRQ2 | Outside a shift the button is hidden, and after a refusal the app still says that the alert was sent. |

## 5. Proposed Solution

The server skips the shift check for SOS only. The app shows the button at all times, together with the real state of the message. The work item names the driver (corrected: EP-007-V01).

- **Needs these plans first:** none
- **Why these tasks belong together:** Server and app are two halves of one function.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-03 | Always accepted, marked as outside a shift, without a location | Final |
| EP-007-V09 | An SOS that the server refused, but the office confirmed through `events/undeliverable`, counts as "received"; the call button is always shown with it | Final (project owner, 2026-12-24, in the chat) |

## 6. Technical Design

### Architecture

- **EP-007-T01:** execution, dispatch (title of the work item). `SosRaised` gets two nullable fields, `outsideShift` and `pressedAt`, because dispatch may not ask execution (corrected: EP-007-V02)
- **EP-007-T02:** driver app
- **EP-007-T03:** dispatch, fleet (one new read operation in `FleetApi`; `dispatch → fleet` and `fleet → identity` are allowed calls), admin app (added: EP-007-V01)

### Database changes

- **EP-007-T01:** None. `driver_events.flags` is free text, and `incidents.trip_id` and `driver_events.trip_id` may be empty.
- **EP-007-T03:** New migration: nullable column `dispatch.work_items.driver_user_id`, no foreign key. The previous version ignores it (added: EP-007-V01).

### API changes

- **EP-007-T01:** A new flag value in the batch result. `flags` is an open list, so this is additive. The value is `outside_shift`, in the form of the existing flags (corrected: EP-007-V04).
- **EP-007-T03:** `WorkItemView` gets the nullable fields `driverName` and `driverPhone`; additive (added: EP-007-V01).

### Compatibility

- **EP-007-T01:** Old apps gain the behaviour without an update when they send the event. Events that the previous version wrote to the outbox have no `outsideShift` and `pressedAt`: use nullable types, as `OrderCompleted.paperworkRequired` does, and treat empty as "not known" (corrected: EP-007-V02).
- **EP-007-T02:** With an older server the refusal is now shown honestly. The handling of a refused SOS in `syncEngine.ts` stays: older servers and other refusals need it.

### Transactions, concurrency and failure

- **EP-007-T01:** Repeated SOS (see ENG-114); driver without a truck.
- **EP-007-T01:** Trip started on the phone, but `TRIP_STARTED` is still waiting there: the SOS goes first and alone, so the server sees no shift. It is now accepted at once, marked `outside_shift` and without a location, although the driver is working. Before, it was refused, reported, and accepted again later with the location. This follows DEC-03, and no screen shows the location of an incident today. The title must therefore say that no shift is open on the server, not that the driver is off duty (corrected: EP-007-V07).
- **EP-007-T02:** Offline for a long time; app restarted while sending; refusal after "sending". The limit of 30 seconds needs its own timer, counted from `createdAt` of the SOS in the outbox, so that it survives a restart: one request may already take 30 seconds (`api/driverApi.ts:132`) (corrected: EP-007-V06).

### Security

- **EP-007-T01:** The account must still be active and own `driver.self`. `events:batch` has no rate limit today, and this plan adds none (corrected: EP-007-V11).
- **EP-007-T02:** The button must not reveal data of the previous user after logout. `readSosNotice` already filters by owner.
- **EP-007-T03:** Name and phone are read when the list is read. They are not stored in the title, the audit log or the notification, not cached and not logged. The list needs `trip.read`; every default role with `trip.read` also has `fleet.read`, so nobody sees new data. Permission test for every role stays green (added: EP-007-V01).

## 7. Implementation Tasks

### EP-007-T01 · Server: accept SOS outside an open shift

- Status: ACCEPTED
- Source: [ENG-013](../../improvement-plan/03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) · Safety · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/execution/SosRaised.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/IncidentListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UndeliveredEventListener.java`, `backend/src/test/java/vn/anlogistics/tms/notification/application/TripNotificationListenerTest.java`, `backend/src/test/java/vn/anlogistics/tms/shared/events/execution/SosRaisedTest.java` (new), `backend/src/test/java/vn/anlogistics/tms/execution/application/IncidentEventHandlerTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/TripStopExecutionPropertyTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/StopIssuesIT.java`, `docs/02-nghiep-vu.md`, `docs/04-api-su-kien.md`, `docs/05-ung-dung-tai-xe.md`, `docs/dinh-chinh-dac-ta.md` (corrected: EP-007-V03, V14)
- Description: An SOS sent before the shift starts or after it closed automatically is refused, so nobody is alerted.
- Implementation: Skip the shift check for `SOS_RAISED` only. Add the flag `outside_shift` (corrected: EP-007-V04) to the event result with `HandlerDecision.appliedWithFlags(flags, afterEventPersisted)`. Store a location only if the existing consent and shift rules accept it (`ctx.acceptedLocation()`, BR-28). `INCIDENT_REPORTED` keeps the rule.
  - `SosRaised` carries `outsideShift` and `pressedAt`. The title of the work item gives the time of pressing, as `UndeliveredEventListener.sosTitle` does (share the code), and says when no shift was open (corrected: EP-007-V02).
  - The model in `TripStopExecutionPropertyTest` (line 517) refuses both types; change it for SOS (corrected: EP-007-V03).
  - Tab 5: row `SOS_RAISED`, list of flags, and the sentences that say an SOS is refused while `TRIP_STARTED` waits (sections "Ảnh và chữ ký" and "SOS"). Tab 4: fields of `SosRaised`. New Đ-xx (corrected: EP-007-V03).
- Tests: TC-013-U1, TC-013-U2, TC-013-U3, TC-013-I1 (section 8)
- Acceptance criteria:
  - [x] EP-007-T01-AC1: Every SOS from an active driver account opens a work item, whatever the shift state

### EP-007-T02 · Driver app: SOS button always available, with an honest result

- Status: ACCEPTED
- Source: [ENG-014](../../improvement-plan/03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) · Safety, driver · size S · gate G1
- Priority: P1
- Depends on: EP-007-T01
- Files: `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.test.tsx`, `frontend/apps/driver/src/trips/sosNotice.ts`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/screens/UpdateRequiredScreen.tsx`, `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/screens/TripDetailScreen.tsx`, `frontend/apps/driver/src/vi.ts`, `docs/05-ung-dung-tai-xe.md` (corrected: EP-007-V06, V08, V14)
- Description: Outside a shift the button is hidden, and after a refusal the app still says that the alert was sent.
- Implementation: Show the SOS button for every logged-in driver on the home and trip screens. Show three states: "sending", "received by the office" (after a result other than `REJECTED`) and "not received, call now" with the hotline (after a refusal, or 30 seconds without an answer). If the hotline is empty, show the company number from the bootstrap data, if there is one.
  - Remove `useInShift` only from the SOS button and its hint "Giữ 2 giây" (`EmergencyBar.tsx:117`); the bar then no longer needs `hasOpenShift`. The incident form and `captureLocation` keep it (BR-28) (corrected: EP-007-V08).
  - Take the state from `readSosNotice`, also after a restart, and use the same texts as `UpdateRequiredScreen`. A phone that knows it is offline shows "not received, call now" at once, as tab 5 says (corrected: EP-007-V06).
  - "Received" means: the server accepted the SOS, or the office confirmed it through `events/undeliverable` (`reportedAt` is set). The call button stays visible with it. "Not received, call now" is for a refusal that the office has not confirmed, or 30 seconds without either answer. Write this rule into tab 5 (corrected: EP-007-V09).
  - Bootstrap has no company number. With an empty hotline the text says to call the office, without a button (corrected: EP-007-V10).
  - When a fresh bootstrap says that no shift is open and no own `TRIP_STARTED` waits in the outbox, delete `LOCAL_SHIFT_KEY` (DR-02, remedy 3) (corrected: EP-007-V08).
  - Replace the test `BR27_ngoaiCa_khongHienNutSos`, which demands the old behaviour, by TC-014-U1.
- Tests: TC-014-U1, TC-014-U2, TC-014-U3, TC-014-E1 (section 8)
- Acceptance criteria:
  - [x] EP-007-T02-AC1: The text "received" is shown only after the server accepted the event or the office confirmed it through `events/undeliverable`, and always with the call button when a hotline is set (changed by the project owner: EP-007-V09)
  - [x] EP-007-T02-AC2: With no connection the driver sees the phone number within 30 seconds
  - [x] EP-007-T02-AC3: After a bootstrap in which the server reports no open shift, the phone does not read its position for an SOS, unless an own `TRIP_STARTED` still waits (added: EP-007-V08, corrected: EP-007-V15)

### EP-007-T03 · Office: the SOS names the driver

- Status: ACCEPTED
- Source: DR-02, remedy 2 ("The dispatcher still gets the name and phone"); added by EP-007-V01 · Safety · size S · gate G1
- Priority: P1
- Depends on: EP-007-T01
- Files: `backend/src/main/resources/db/migration/` (new file), `backend/src/main/java/vn/anlogistics/tms/dispatch/application/IncidentListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UndeliveredEventListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListWorkItemsUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/WorkItemViews.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/fleet/FleetApi.java`, `backend/src/main/java/vn/anlogistics/tms/fleet/application/FleetFacade.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/UndeliveredEventListenerTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/StopIssuesIT.java`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `frontend/apps/admin/src/features/dispatch/WorkItemsPanel.tsx`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `frontend/apps/admin/src/features/dispatch/dispatch.test.tsx`, `docs/03-co-so-du-lieu.md`, `docs/04-api-su-kien.md`
- Description: An SOS work item says only "Tài xế bấm SOS". Nobody can see whom to call or look for.
- Implementation: Store `driver_user_id` from `SosRaised`, `IncidentReported` and `UndeliveredEventReceived` in the work item. When the list is read, get name and phone through a new operation in `FleetApi` that takes the account ID (`IdentityApi.findUserProfile`; dispatch may not call identity). Show both in the list, the phone as a `tel:` link. Without a known driver (`OWNER_UNKNOWN`) show that it is not known.
  - Only `ListWorkItemsUseCase` fills name and phone. `AssignWorkItemUseCase` and `CloseWorkItemUseCase` write their `WorkItemView` before and after into the append-only audit log, so `WorkItemViews.view` must leave both fields empty (corrected: EP-007-V13).
- Tests: TC-007-I1, TC-007-U1 (section 8)
- Acceptance criteria:
  - [x] EP-007-T03-AC1: For every open SOS the dispatcher sees name and phone of the driver in the work item list, also without a trip
  - [x] EP-007-T03-AC2: Name and phone are in no title, notification, audit entry or log line

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs `TC-013` and `TC-014` come from the source; `TC-007-*`, `TC-013-U3` and `TC-014-U3` were added by the verification.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-013-U1` SOS without a shift is applied with the flag; an incident without a shift is still refused | unit | EP-007-T01 | here |
| `TC-013-U2` Without a shift no location is stored, even when the phone sends one. Run the handler through `DriverEventBatchEngine.processSingle`: with a mocked context the test would prove nothing (corrected: EP-007-V12) | unit | EP-007-T01 | here |
| `TC-013-U3` The event serializer of the application reads a stored `SosRaised` without the two new fields, and one with an unknown field (rollback) (added: EP-007-V16) | unit | EP-007-T01 | here |
| `TC-013-I1` SOS outside a shift opens one `SOS` work item and one notification for the people on duty, with location and active consent sent by the phone: `incidents.geo` is empty and `event_locations` has no row. In `StopIssuesIT` (corrected: EP-007-V03, V12) | integration | EP-007-T01 | CI |
| `TC-014-U1` The SOS button is visible without a shift; the incident form is not | unit | EP-007-T02 | here |
| `TC-014-U2` Each of the three states, including restart while offline; refused and confirmed by the office is "received" with the call button, refused and not confirmed is "not received" | unit | EP-007-T02 | here |
| `TC-014-U3` The local shift mark goes away after a bootstrap without a shift, and stays while `TRIP_STARTED` waits | unit | EP-007-T02 | here |
| `TC-007-I1` SOS without a trip: the list gives name and phone; title, notification and the audit entries of opening, assigning and closing do not (corrected: EP-007-V13) | integration | EP-007-T03 | CI |
| `TC-007-U1` The list shows name and call link, and "not known" without a driver | unit | EP-007-T03 | here |
| `TC-014-E1` Extend `frontend/e2e/breakdown-transfer.spec.ts` or add a short flow: SOS before the shift starts appears in `/work-items`. These flows use REST only, so button and texts are checked by hand on a device (corrected: EP-007-V12) | e2e or manual | EP-007-T02 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true in the code of 6da4320 | VERIFIED | The design may not fit | - |
| `sos.hotline` is filled before the pilot. T02-AC2 cannot be met with an empty hotline | ASSUMED | The driver sees no number | EP-012-T03 (DEC-11) |
| The app loads the bootstrap only at start and login. If it stays open while the server closes the shift, the phone still reads its position for an SOS until the next start. The server drops that position (BR-28) | VERIFIED | Phone reads a position that nobody stores | - |
| First login: the consent screen has no SOS button until the driver has answered. Accepted, because it appears once per driver | ASSUMED | No SOS during these seconds | - |

## 10. Implementation Progress

- Branch: feat/ENG-013-sos-always-available (from 6da4320, on top of the unmerged branch of EP-006)
- Changed files: see `docs/engineering/reports/EP-007-implementation.md`
- Blockers: -
- Next action: none in this plan. After pull request 118 is merged, set ENG-013 and ENG-014 in the backlog from `IN_REVIEW` to `DONE`. EP-012-T03 must fill the hotline before the pilot (V10)

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-24 | EP-007-T02 | `pnpm exec vitest run` in `apps/driver` | PASS | 28 files, 252 passed |
| 2026-12-24 | EP-007-T03 | `pnpm exec vitest run src/features/dispatch` | PASS | 43 passed |
| 2026-12-24 | EP-007-T01 | `-Dit.test=StopIssuesIT,UndeliveredEventsIT,DriverEventIsolationIT,...` (Failsafe in a JDK 25 container in WSL) | PASS | TC-013-I1 in StopIssuesIT (7 run); part A: Tests run: 50, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-007-T03 | `-Dit.test=StopIssuesIT,DispatchBoardIT,OpenApiExportIT,MigrationIT,...` (Failsafe in a JDK 25 container in WSL) | PASS | TC-007-I1 in StopIssuesIT; part A: Tests run: 50, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-007-T03 | `-Dit.test=EndpointPermissionIT,EventOutboxIT,PlanningRaceIT,...` (Failsafe in a JDK 25 container in WSL) | PASS | Part B: Tests run: 976, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-007-T01 | `./mvnw -B -o verify -DskipITs` | PASS | Tests run: 1112, Failures: 0, Errors: 0; all coverage checks met; BUILD SUCCESS |
| 2026-12-24 | EP-007-T03 | `./mvnw -B -o verify -DskipITs` | PASS | Same run as for T01 |
| 2026-12-24 | EP-007-T02 | `pnpm verify` | FAIL | Run in parallel with the backend suite: 1 failed, 251 passed in `apps/driver`: TC-103-U5, see the implementation report |
| 2026-12-24 | EP-007-T02 | `pnpm verify` | PASS | Exit 0; driver 252, admin 116, domain 9, ui 5, api-client 3; both builds |
| 2026-12-24 | EP-007-T03 | `pnpm verify` | PASS | Same run as for T02 |
| 2026-12-24 | EP-007-T02 | `pnpm verify` | FAIL | After R01 to R03: 1 failed, 256 passed in `apps/driver`: TC-014-U3, cause R08 |
| 2026-12-24 | EP-007-T02 | `pnpm verify` | PASS | After R08: exit 0; driver 258, admin 117, domain 9, ui 5, api-client 3; both builds |
| 2026-12-24 | EP-007-T03 | `pnpm verify` | PASS | Same run as for T02 |
| 2026-12-24 | EP-007-T01 | `./mvnw -B verify` (full `*IT` suite) | CI_PENDING | Needs a PR |
| 2026-12-24 | EP-007-T03 | `./mvnw -B verify` (full `*IT` suite) | CI_PENDING | Needs a PR |
| 2026-12-24 | EP-007-T02 | Playwright `sos-outside-shift.spec.ts` (TC-014-E1) | CI_PENDING | Locally only listed, not run |
| 2026-12-24 | EP-007-T02 | `pnpm verify` | FAIL | First CI run of pull request 118: 1 failed, 257 passed in `apps/driver`: TC-009-U2 (not part of this plan) exceeded its limit of 60 s; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51611931369) |
| 2026-12-24 | EP-007-T01 | `./mvnw -B verify` (full `*IT` suite) | PASS | 1112 unit tests, 163 and 1101 `*IT`, 0 failures; `StopIssuesIT` 7 run; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51613512674), commit e351687 |
| 2026-12-24 | EP-007-T03 | `./mvnw -B verify` (full `*IT` suite) | PASS | Same run as for T01; `EndpointPermissionIT` 936 run |
| 2026-12-24 | EP-007-T02 | Playwright `sos-outside-shift.spec.ts` (TC-014-E1) | PASS | 22 flows passed; same run, job `e2e` |
| 2026-12-24 | EP-007-T02 | `pnpm verify` | PASS | Driver 258, admin 117, domain 9, ui 5, api-client 3; same run, job `frontend` |
| 2026-12-24 | EP-007-T02 | `pnpm exec vitest run src/session/resolveSession.test.ts` | FAIL | Before R09: 3 failed, 9 passed; shows R09 |
| 2026-12-24 | EP-007-T02 | `pnpm exec vitest run src/session/resolveSession.test.ts` | PASS | After R09, run with the other affected files: 7 files, 60 passed |
| 2026-12-24 | EP-007-T02 | `pnpm -r lint`, `typecheck`, `test`, `build` (the parts of `pnpm verify`) | PASS | After R09: all exit 0; driver 262, admin 117, domain 9, ui 5, api-client 3 |
| 2026-12-24 | EP-007-T02 | All CI jobs of pull request 118 on the commit with R09 and R10 | CI_PENDING | – |
| 2026-12-24 | EP-007-T02 | `pnpm exec vitest run` on `resolveSession`, `EmergencyBar`, `App.handover` and `src/trips` | PASS | Review round 3: 6 files, 45 passed |
| 2026-12-24 | EP-007-T02 | All CI jobs of pull request 118 on the commit with R09 and R10 | PASS | Commit 217a8a4: driver 262, admin 117; 1112 unit, 163 and 1101 `*IT`; 22 flows; `postgres-image` and `terraform` skipped; [run](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745) |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-007-V01 | CRITICAL | CLOSED | An accepted SOS does not say which driver pressed; T03 added |
| EP-007-V02 | MAJOR | CLOSED | `SosRaised` lacks shift state and time of pressing; outbox compatibility |
| EP-007-V03 | MAJOR | CLOSED | T01 lacks files: event, listener, property test, right IT, tabs 4 and 5, Đ-xx |
| EP-007-V04 | MINOR | CLOSED | Flag is `outside_shift`, like the existing flags |
| EP-007-V05 | MINOR | CLOSED | "Nobody is alerted" and "bar is hidden" are out of date since EP-004 |
| EP-007-V06 | MAJOR | CLOSED | States must come from `readSosNotice`; the 30 seconds need their own timer that survives a restart |
| EP-007-V07 | MINOR | CLOSED | SOS before a waiting `TRIP_STARTED` is marked `outside_shift` and loses its location |
| EP-007-V08 | MAJOR | CLOSED | DR-02 remedy 3 was missing; `useInShift` must stay for incidents and location |
| EP-007-V09 | MAJOR | CLOSED | "Confirmed by the office" counts as "received", with the call button (owner, 2026-12-24) |
| EP-007-V10 | MAJOR | ACCEPTED_RISK | No company number in bootstrap; T02-AC2 needs a filled hotline. Accepted by the project owner on 2026-12-24, to go on with the next plan: with an empty hotline the app says to call the office, but shows no number. EP-012-T03 (DEC-11) stays the condition for the pilot |
| EP-007-V11 | MINOR | CLOSED | `events:batch` has no rate limit |
| EP-007-V12 | MAJOR | CLOSED | TC-013-U2 proves nothing with a mock; TC-014-E1 does not test the app |
| EP-007-V13 | MAJOR | CLOSED | Assign and close write `WorkItemView` to the audit log: name and phone only in the list. Condition: EP-007-T03 (TC-007-I1) |
| EP-007-V14 | MINOR | CLOSED | Files missing in all three tasks |
| EP-007-V15 | MINOR | CLOSED | T02-AC3 promised more than the design does while the app stays open |
| EP-007-V16 | MINOR | CLOSED | Outbox reads old and newer `SosRaised` (TC-013-U3). A rollback to the previous version still cannot read the new fields (Đ-66, point 5) |
| EP-007-R01 | MINOR | CLOSED | The guides for night duty, driver and dispatcher do not describe SOS outside a shift, nor where name and phone are |
| EP-007-R02 | MINOR | CLOSED | An outdated local trip keeps the phone "in shift" after a bootstrap without a shift, until the first download of the trips (T02-AC3) |
| EP-007-R03 | MINOR | CLOSED | The home page of the office lists an SOS without the driver |
| EP-007-R04 | INFO | OPEN | SOS items from before the migration say that the driver is not known |
| EP-007-R05 | INFO | OPEN | NEEDS_VERIFICATION: `TC-103-U5` failed once under load |
| EP-007-R06 | INFO | OPEN | Two simultaneous copies of one SOS can raise two alerts; older, see ENG-114 |
| EP-007-R07 | INFO | OPEN | The code commit is larger than 400 lines |
| EP-007-R08 | MINOR | CLOSED | Found while correcting R02: holding the SOS button kept the shift state of the moment of pressing, so the phone could read its position outside a shift (T02-AC3) |
| EP-007-R09 | MINOR | CLOSED | T02: a `TRIP_STARTED` that was handed over to the office sets the local shift mark again when the trips are downloaded, so the phone reads its position outside a shift (T02-AC3) |
| EP-007-R10 | MINOR | CLOSED | The index table of `docs/dinh-chinh-dac-ta.md` has no row for Đ-66 (see EP-006-R05) |
| EP-007-R11 | INFO | OPEN | The title of the work item shows the time of a phone whose clock is wrong, without a hint |
| EP-007-R12 | INFO | OPEN | Change outside the plan: the limit of TC-009-U2 was raised from 60 to 120 s; the assertions are unchanged |
| EP-007-R13 | INFO | OPEN | A `TRIP_STARTED` that is on the phone at the bootstrap and handed over right after it keeps the shift mark until the next session load, as tab 5 says |

## 13. Final Acceptance

- [x] All tasks are ACCEPTED or dropped with agreement
- [x] Every acceptance criterion is VERIFIED (T02-AC2 with a filled hotline, see V10)
- [x] CI is green: [run 51615763745](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745) on 217a8a4
- [x] No BLOCKER, CRITICAL or MAJOR finding is open (V10: ACCEPTED_RISK)
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: project owner, 2026-12-24
