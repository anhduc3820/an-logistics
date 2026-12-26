# EP-018 - Early alerts for the dispatcher

## Metadata

- ID: EP-018
- Status: IMPLEMENTED
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-302, ENG-303, ENG-304, ENG-112)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 9941021506e5
- Implementation: DONE
- Review: NOT_REVIEWED

## 1. Objective

The office learns by itself that a trip is not accepted, not started or late, that a driver is no longer available, or that data contradict each other.

Out of scope: forecast of arrival times and automatic new planning.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Alert for trips that are not accepted or not started | [ENG-302](../../improvement-plan/03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started): DR-12 |
| BRQ2 | Alert for stops that will miss their time window | [ENG-303](../../improvement-plan/03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window): DR-12 |
| BRQ3 | Tell the office when a driver with open trips is suspended | [ENG-304](../../improvement-plan/03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended): DR-11 |
| BRQ4 | Open a work item for each inconsistency | [ENG-112](../../improvement-plan/03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency): DR-01, DR-04 |

## 3. Existing Implementation

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `UnseenTripJob` and `WorkItemStore.java:138-145` cover `first_seen_at is null` only. | ENG-302; `WorkItemStore.java:148` | VERIFIED |
| Points have `window_from` and `window_to`; no job looks at them. | ENG-303; no job in `dispatch` reads them | VERIFIED |
| `UpdateDriverUseCase.java:47-74` and `UpdateUserUseCase.java:153-155` change the state without an event. | ENG-304; `UpdateDriverUseCase.java:63`, `UpdateUserUseCase.java:103` | VERIFIED |
| Only `dispatch` may write `dispatch.work_items`, and `reporting` publishes no event today. | ENG-112; `shared/events` has no `reporting` package | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The office is told only when a trip is not opened, not when it is opened but not accepted, or accepted but not started. |
| BRQ2 | The office learns about a late delivery only when the customer calls. |
| BRQ3 | A driver or an account can be disabled during a trip. The trip then has no working driver, and nobody is told. |
| BRQ4 | A number in a metric does not tell the office which order to repair. |

## 5. Proposed Solution

New types of work items with jobs or events that open and close them. The minutes are settings.

- **Needs these plans first:** EP-006 (EP-006-T05)
- **Why these tasks belong together:** All extend the same list of work items and its screen.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-09 | Suspension takes effect at once. One work item per open trip | Final |
| DEC-10 | Start values: not accepted 60 minutes before the planned start; not started 15 minutes after it; late when 30 minutes of the time window are left without an arrival. All three are settings | Dispatcher still to confirm |

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-018-T03 | ENG-302 | EP-018-T01 |

## 6. Technical Design

### Architecture

- **EP-018-T01:** dispatch, settings
- **EP-018-T02:** dispatch, settings
- **EP-018-T03:** fleet, identity, dispatch, shared.events
- **EP-018-T04:** reporting, dispatch, shared.events

### Database changes

- **EP-018-T01:** Extend the CHECK on `dispatch.work_items.type` with `TRIP_NOT_ACCEPTED` and `TRIP_NOT_STARTED` (drop and add the constraint in one migration; the table is small). Partial unique index on `(trip_id, type) where status <> 'CLOSED'` for these two types. The previous app version still works, because it writes only old values.
- **EP-018-T02:** Work item type `STOP_LATE` as in ENG-302. No column for the window (corrected: EP-018-V04).
- **EP-018-T03:** Work item type `DRIVER_UNAVAILABLE` as in ENG-302.

### API changes

- **EP-018-T01:** Two new enum values for the work item type in the response. Release the admin app first or at the same time, and make it show unknown types by title.
- **EP-018-T02:** New work item type value.
- **EP-018-T03:** New work item type value.

### Compatibility

- **EP-018-T01:** Additive in the database. Old screens must not fail on unknown types.
- **EP-018-T02:** Additive.
- **EP-018-T03:** Additive.
- **EP-018-T04:** New event. The `event_publication` format does not change.

### Transactions, concurrency and failure

- **EP-018-T01:** Trips without a planned start are ignored. Changing the plan moves the limit.
- **EP-018-T02:** Several orders with different windows at one stop: use the earliest end. Phone offline although the driver has arrived: the text must say "no arrival recorded".
- **EP-018-T03:** Unsent events on the phone of the disabled driver: they stay on the phone; the work item text mentions it.
- **EP-018-T04:** The same issue every night: one open work item only.

### Security

- **EP-018-T03:** Events contain IDs only. Disabling an account must keep closing its sessions at once.
- **EP-018-T04:** No personal data in the event.

## 7. Implementation Tasks

### EP-018-T01 · Alert for trips that are not accepted or not started

- Status: REVIEW_REQUIRED
- Source: [ENG-302](../../improvement-plan/03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started) · Dispatch · size M · gate G3
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UnseenTripJob.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `frontend/apps/admin/src/features/dispatch/workItemText.ts`, `docs/02-nghiep-vu.md`, `docs/dinh-chinh-dac-ta.md`, `backend/src/main/resources/db/migration`, `backend/src/main/resources/db/migration/R__zz_settings_defaults.sql`, `docs/03-co-so-du-lieu.md`, `docs/01-kien-truc.md`
- Description: The office is told only when a trip is not opened, not when it is opened but not accepted, or accepted but not started.
- Implementation: Two new settings in minutes before the planned start: `dispatch.not_accepted_alert_min` (default 60) and, after the planned start, `dispatch.not_started_alert_min` (default 15). A new job in the style of `UnseenTripJob` opens one work item per trip and type. Close the item automatically when the trip is accepted, started, recalled or cancelled. Open an item only if none of the type exists since `dispatched_at`, whatever its status, as `findUnseenTrips` does (corrected: EP-018-V01). Close by trip and type, never by source reference alone (corrected: EP-018-V02). Count from the later of the configured time and dispatch plus the unseen limit; no `TRIP_NOT_ACCEPTED` while `TRIP_UNSEEN` is open (corrected: EP-018-V03). `SettingKey` and Đ-12 state the number of keys: update it.
- Tests: TC-302-U1, TC-302-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-018-T01-AC1: A trip that is not accepted at the configured time has exactly one open work item

### EP-018-T02 · Alert for stops that will miss their time window

- Status: REVIEW_REQUIRED
- Source: [ENG-303](../../improvement-plan/03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) · Dispatch · size M · gate G4
- Priority: P3
- Depends on: EP-018-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/UnseenTripJob.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `docs/02-nghiep-vu.md`, `backend/src/main/resources/db/migration`, `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/resources/db/migration/R__zz_settings_defaults.sql`, `docs/dinh-chinh-dac-ta.md`
- Description: The office learns about a late delivery only when the customer calls.
- Implementation: Simple rule without a route forecast: the end of the window is less than `dispatch.late_alert_min` (default 30) away, and the stop has no arrival. One work item per stop, closed on arrival. Read the window through `OrderApi`, which `dispatch` may call (corrected: EP-018-V04).
- Tests: TC-303-U1, TC-303-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-018-T02-AC1: On past data of one pilot week the alert is useful in the dispatcher's judgement, otherwise it is switched off by setting

### EP-018-T03 · Tell the office when a driver with open trips is suspended

- Status: REVIEW_REQUIRED
- Source: [ENG-304](../../improvement-plan/03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) · Fleet, identity, dispatch · size M · gate G3
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/fleet/application/UpdateDriverUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/UpdateUserUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/fleet`, `backend/src/main/java/vn/anlogistics/tms/shared/events/identity`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `docs/04-api-su-kien.md`, `backend/src/main/resources/db/migration`, `frontend/apps/admin/src/features/fleet/DriversPage.tsx`, `frontend/apps/admin/src/features/platform/UsersPage.tsx`, `docs/02-nghiep-vu.md`, `docs/03-co-so-du-lieu.md`
- Description: A driver or an account can be disabled during a trip. The trip then has no working driver, and nobody is told.
- Implementation: Events `shared.events.fleet.DriverAvailabilityChanged` and `shared.events.identity.UserDisabled`, published only on a real change. `dispatch` opens one work item per open trip of that driver. The office can still save the change; show a warning in the form after saving. Open trip: not `COMPLETED` and not `CANCELLED`, with this driver. One item per trip; reactivation closes nothing; an archived driver counts as unavailable. The warning in the form is a fixed text (corrected: EP-018-V08).
- Tests: TC-304-U1, TC-304-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-018-T03-AC1: No open trip belongs to a disabled driver without an open work item

### EP-018-T04 · Open a work item for each inconsistency

- Status: REVIEW_REQUIRED
- Source: [ENG-112](../../improvement-plan/03-engineering-backlog.md#eng-112--open-a-work-item-for-each-inconsistency) · Dispatch, operations · size S · gate G3
- Priority: P2
- Depends on: EP-006-T05
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/events`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DataAnomalyListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/WorkItemStore.java`, `docs/01-kien-truc.md`, `docs/04-api-su-kien.md`, `backend/src/main/java/vn/anlogistics/tms/reporting/application/ConsistencyCheckJob.java`, `backend/src/main/java/vn/anlogistics/tms/reporting/infrastructure/ConsistencyQueries.java`, `backend/src/main/java/vn/anlogistics/tms/reporting/domain/ConsistencyCheck.java`, `backend/src/main/java/vn/anlogistics/tms/shared/events/reporting/package-info.java`, `docs/03-co-so-du-lieu.md`
- Description: A number in a metric does not tell the office which order to repair.
- Implementation: New event `shared.events.reporting.ConsistencyIssueFound` (check code, entity type, entity ID, trip and order if known). `dispatch` opens one `DATA_ANOMALY` work item per check and entity, unless one is open. Update the module table in tab 1, because `reporting` becomes a publisher. The query must also return company, trip and order; publish in an own writing transaction after the read-only check; new method in `WorkItemStore` (corrected: EP-018-V06). `v_check_lost_orders` leaves out orders with an open item, so the metric falls while the order is still lost: say so in tab 3 (corrected: EP-018-V07).
- Tests: TC-112-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-018-T04-AC1: Every violation leads to exactly one open work item with a link to the order or trip

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-302-U1` Time limits just before, at and after; each state that stops the alert | unit | EP-018-T01 | here |
| `TC-302-I1` Job run twice gives one item; accepting closes it; an item closed by hand is not opened again | integration | EP-018-T01 | CI |
| `TC-303-U1` Windows across midnight, no window, several tasks | unit | EP-018-T02 | here |
| `TC-303-I1` One item per stop; arrival closes it | integration | EP-018-T02 | CI |
| `TC-304-U1` Event only on change, not on every save | unit | EP-018-T03 | here |
| `TC-304-I1` Disable during a running trip gives one item; no open trip gives none | integration | EP-018-T03 | CI |
| `TC-112-I1` Two runs over the same violation give one open work item; after closing it, a new run opens it again only if the violation remains | integration | EP-018-T04 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| A late dispatch and an unseen trip give no second alert | ASSUMED | Too many or missing alerts; change of one query | Dispatcher, with DEC-10 (EP-018-V03) |
| EP-018-T02-AC1 needs data of one pilot week | NEEDS_VERIFICATION | T02 stays REVIEW_REQUIRED until then | Pilot (EP-018-V05) |
| The start values 60, 15 and 30 minutes fit the daily work | ASSUMED | Too many or too late alerts; change the setting | Dispatcher (DEC-10) |

## 10. Implementation Progress

- Branch: `feat/EP-018-dispatcher-alerts`, on top of `feat/EP-026-small-dispatch-rules`
- Changed files: see the report
- Blockers: none; EP-018-V03 waits for the dispatcher, EP-018-V05 for the pilot
- Next action: CI of the PR, then `/review-plan EP-018`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-018-T01 | `./mvnw verify -DskipITs` | PASS | 1234 tests, 0 failures; `TripAlertPolicyTest` 4 (TC-302-U1) |
| 2026-12-26 | EP-018-T01 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `TripAlertsIT` 5 (TC-302-I1), `SettingsCacheIT` 1 with 35 keys, `TripDispatchIT` 6, `TripTransferIT` 6, `DispatchBoardIT` 6 |
| 2026-12-26 | EP-018-T02 | `./mvnw verify -DskipITs` | PASS | `TripAlertPolicyTest` (TC-303-U1) |
| 2026-12-26 | EP-018-T02 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `TripAlertsIT.BR29_lateStopHasOneItemUntilTheVehicleArrives` (TC-303-I1) |
| 2026-12-26 | EP-018-T03 | `./mvnw verify -DskipITs` | PASS | `UpdateDriverUseCaseTest` 4, `ManageUsersUseCaseTest` (TC-304-U1) |
| 2026-12-26 | EP-018-T03 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `TripAlertsIT.BR08_suspendedDriverWithAnOpenTripGivesOneItem` (TC-304-I1) |
| 2026-12-26 | EP-018-T04 | `./mvnw verify -DskipITs` | PASS | `ConsistencyCheckJobTest` 4 |
| 2026-12-26 | EP-018-T04 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `ConsistencyWorkItemsIT` 1 (TC-112-I1), `ConsistencyViewsIT` 12, `OpenApiExportIT` 1 |
| 2026-12-26 | EP-018-T04 | `pnpm verify` | PASS | admin 145, driver 295; links to trip and order in `dispatch.test.tsx` |
| 2026-12-26 | EP-018-T01 | PR CI: full `./mvnw -B verify`, Playwright | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-018-V01 | MAJOR | FIXED | T01: a unique index over open items lets the job open the item again every minute after a manual close |
| EP-018-V02 | MAJOR | FIXED | T01: closing by source reference would also close `TRIP_UNSEEN` and position anomalies of the trip |
| EP-018-V03 | MAJOR | OPEN | T01: rule missing for trips dispatched less than 60 minutes before the start and for trips that also are unseen. Condition: dispatcher confirms the default |
| EP-018-V04 | MAJOR | FIXED | T02: copying the window would go stale; `dispatch` may read it from `order` |
| EP-018-V05 | MAJOR | OPEN | T02-AC1 needs data of a pilot week. Condition: T02 cannot be ACCEPTED before the pilot |
| EP-018-V06 | MAJOR | FIXED | T04: the check returns only IDs and runs read-only; the files that must change were not named |
| EP-018-V07 | MINOR | CLOSED | T04: an open work item hides a lost order from the metric the next night |
| EP-018-V08 | MINOR | CLOSED | T03: open trips, double events, reactivation and the warning text were not defined |
| EP-018-V09 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
