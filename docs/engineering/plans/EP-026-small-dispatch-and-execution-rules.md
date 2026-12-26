# EP-026 - Small corrections of dispatch and execution rules

## Metadata

- ID: EP-026
- Status: IN_PROGRESS
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-113, ENG-114, ENG-115, ENG-117, ENG-310, ENG-311)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: cb8d042529a7
- Implementation: IN_PROGRESS
- Review: NOT_REVIEWED

## 1. Objective

Remove small deviations between rule, code and display that do little harm today.

Out of scope: new functions.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Put "start without accepting" into the trip state machine | [ENG-113](../../improvement-plan/03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine): DR-19 |
| BRQ2 | One work item for two simultaneous SOS copies | [ENG-114](../../improvement-plan/03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies): DR-14 |
| BRQ3 | Record the real end of a shift | [ENG-115](../../improvement-plan/03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift): DR-15 |
| BRQ4 | One tested source for issue types on phone and server | [ENG-117](../../improvement-plan/03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server): DR-21 |
| BRQ5 | Show when the waiting list is cut off | [ENG-310](../../improvement-plan/03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off): DR-20 |
| BRQ6 | Move fixed targets and the 750 kg limit to settings | [ENG-311](../../improvement-plan/03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings): DR-20 |

## 3. Existing Implementation

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `Trip.apply` allows `Start` only from `ACCEPTED`. `StopMilestonePolicy.decideStart` allows `DISPATCHED` with an out-of-order flag. | ENG-113; `Trip.java:24`, `StopMilestonePolicy.java:114` | VERIFIED |
| `IncidentEventHandler.java:101-136` publishes before the event row is inserted; the unique key then refuses only the row. | ENG-114; the events are published before `persist` runs | VERIFIED |
| `ShiftEndedEventHandler.java:36` uses `ctx.serverTime()`. `AutoCloseIdleShiftsJob.java:43-50` uses the current time. | ENG-115; `ShiftStore.java:90` | VERIFIED |
| `execution/domain/StopIssuePolicy.java:15-17` and `frontend/apps/driver/src/trips/exceptionActions.ts`. | ENG-117; both files read | VERIFIED |
| `DispatchBoardUseCase.java:69` has a fixed limit, oldest first. | ENG-310; `WAITING_LIMIT`, `OrderStore.java:376` | VERIFIED |
| `ReportReader.java:24-28` holds four targets. `LicenseClassMatcher.java:23` holds the 750 kg default. | ENG-311; lines 25-28 and 23 | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The driver may start a dispatched trip that was never accepted, but the state machine does not know this transition. The rule lives in another class. |
| BRQ2 | The same SOS sent twice at the same moment can raise two alerts. |
| BRQ3 | Shift hours are too long: the end is the server time, or the time of the idle job. |
| BRQ4 | Issue types and failure parties are written twice and can drift, which would cause refused events. |
| BRQ5 | The board shows at most 200 waiting orders and says nothing about the rest. |
| BRQ6 | Business values are fixed in the code, against the project rule. |

## 5. Proposed Solution

Six small and separate changes. Each can be released alone.

- **Needs these plans first:** EP-006 (EP-006-T01); EP-007 (EP-007-T01)
- **Why these tasks belong together:** None is worth an own plan. They touch the rules of trips, shifts and alerts and the screens around them.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-19 | Last recorded activity | Final |

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-026-T07 | ENG-512 | EP-010-T01 |

## 6. Technical Design

### Architecture

- **EP-026-T01:** dispatch
- **EP-026-T02:** execution
- **EP-026-T03:** execution, reporting
- **EP-026-T04:** execution (test), domain package, driver app
- **EP-026-T05:** order, dispatch, admin
- **EP-026-T06:** reporting, fleet, settings

### Database changes

- **EP-026-T03:** None. Old rows stay as they are; say so in the report's help text.
- **EP-026-T07:** Repeatable migration for the licence rules only if ENG-512 confirms the value.

### API changes

- **EP-026-T05:** New response field `waitingTotal`.

### Compatibility

- **EP-026-T01:** Same behaviour.
- **EP-026-T02:** Same events, later in the same transaction.
- **EP-026-T03:** Report values change from the release date on.
- **EP-026-T04:** Same values.
- **EP-026-T05:** Additive.
- **EP-026-T06:** Same values by default.

### Transactions, concurrency and failure

- **EP-026-T02:** Insert fails for another reason: the phone sends again.
- **EP-026-T03:** Phone clock far wrong: the limit applies. An event with an earlier device time arrives after the end.
- **EP-026-T04:** The backend build in the Docker image has no `frontend/` folder: run this test only where the repository is complete.
- **EP-026-T05:** Count and list read at slightly different moments: acceptable.
- **EP-026-T06:** Setting outside 0 to 100.

### Security

None.

## 7. Implementation Tasks

### EP-026-T01 · Put "start without accepting" into the trip state machine

- Status: REVIEW_REQUIRED
- Source: [ENG-113](../../improvement-plan/03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) · Dispatch · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/Trip.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/TripStateMachineTest.java`, `docs/02-nghiep-vu.md`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripCompletion.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`
- Description: The driver may start a dispatched trip that was never accepted, but the state machine does not know this transition. The rule lives in another class.
- Implementation: Add `TripTransition.StartWithoutAccept` (from `DISPATCHED`, own trips) and call `Trip.apply` from the start path in both cases. Accept, reject and complete also call `Trip.apply` before `TripStore` writes the state (corrected: EP-026-V01).
- Tests: TC-113-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T01-AC1: Every status change of a trip goes through `Trip.apply`

### EP-026-T02 · One work item for two simultaneous SOS copies

- Status: REVIEW_REQUIRED
- Source: [ENG-114](../../improvement-plan/03-engineering-backlog.md#eng-114--one-work-item-for-two-simultaneous-sos-copies) · Safety · size S · gate G4
- Priority: P3
- Depends on: EP-007-T01, EP-006-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/IncidentEventHandlerTest.java`
- Description: The same SOS sent twice at the same moment can raise two alerts.
- Implementation: Move `publishEvent` into the `appliedAfterPersist` action, after the insert. Check that a refused insert publishes nothing.
- Tests: TC-114-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T02-AC1: Exactly one `SosRaised` exists per event ID

### EP-026-T03 · Record the real end of a shift

- Status: REVIEW_REQUIRED
- Source: [ENG-115](../../improvement-plan/03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) · Driver, reporting · size S · gate G3
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/ShiftEndedEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJob.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJobTest.java`, `backend/src/test/java/vn/anlogistics/tms/reporting/application/ShiftHoursReportAssemblyTest.java`, `docs/02-nghiep-vu.md`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ShiftStore.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/StopMilestoneEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/LocationSamplesEventHandler.java`, `docs/dinh-chinh-dac-ta.md`
- Description: Shift hours are too long: the end is the server time, or the time of the idle job.
- Implementation: Manual end: device time, limited to between `last_activity_at` and server time. Idle end: `last_activity_at`; the closing moment stays in `updated_at` and the audit log. `touchLastActivity` records the device time, limited to the server time and not before the start of the shift (corrected: EP-026-V02). `closeShift` gets the end and the closing moment separately; the automatic end writes an audit entry (corrected: EP-026-V03).
- Tests: TC-115-U1, TC-115-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T03-AC1: The shift report for the examples in the spec shows the real hours

### EP-026-T04 · One tested source for issue types on phone and server

- Status: REVIEW_REQUIRED
- Source: [ENG-117](../../improvement-plan/03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) · Driver, execution · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/StopIssuePolicyTest.java`, `frontend/apps/driver/src/trips/exceptionActions.ts`, `frontend/packages/domain/src/waybill-fields.json`, `frontend/packages/domain/src/index.ts`
- Description: Issue types and failure parties are written twice and can drift, which would cause refused events.
- Implementation: Put the allowed types per point type and the failure parties into one JSON file in `frontend/packages/domain/src`, like `waybill-fields.json`. The app imports it, and a backend unit test compares it with `StopIssuePolicy`.
- Tests: TC-117-U1, TC-117-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T04-AC1: Changing one side only makes CI fail

### EP-026-T05 · Show when the waiting list is cut off

- Status: REVIEW_REQUIRED
- Source: [ENG-310](../../improvement-plan/03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off) · Dispatch · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchBoardUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `frontend/apps/admin/src/features/dispatch/DispatchBoardPage.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/DispatchBoardIT.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`, `frontend/apps/admin/src/features/dispatch/vi.ts`, `api/openapi.yaml`, `frontend/packages/api-client/src/generated/schema.d.ts`, `docs/04-api-su-kien.md`
- Description: The board shows at most 200 waiting orders and says nothing about the rest.
- Implementation: Return `waitingTotal` and show "200 of N" with a link to the filtered order list. Count and list share one condition. The link opens the list of `UNASSIGNED` orders and says so (corrected: EP-026-V05).
- Tests: TC-310-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T05-AC1: The dispatcher can see that more orders exist

### EP-026-T06 · Move fixed targets and the 750 kg limit to settings

- Status: REVIEW_REQUIRED
- Source: [ENG-311](../../improvement-plan/03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) · Reporting, fleet · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/reporting/application/ReportReader.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `docs/dinh-chinh-dac-ta.md`, `backend/src/main/resources/db/migration/R__zz_settings_defaults.sql`
- Description: Business values are fixed in the code, against the project rule.
- Implementation: Four setting keys `kpi.target_*` with the present values as defaults. The 750 kg limit is EP-026-T07 (corrected: EP-026-V04).
- Tests: TC-311-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T06-AC1: No target percentage stays in `ReportReader`

### EP-026-T07 · Move the 750 kg limit to the licence rules

- Status: BLOCKED
- Source: [ENG-311](../../improvement-plan/03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) · Reporting, fleet · size S · gate G4
- Priority: P3
- Depends on: EP-010-T01
- Blocked by: DEC-16, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/fleet/domain/LicenseClassMatcher.java`, `backend/src/main/resources/db/migration/R__fleet_license_class_rules.sql`, `docs/03-co-so-du-lieu.md`, `docs/dinh-chinh-dac-ta.md`
- Description: The limit for a trailer without an own licence class is fixed in the code.
- Implementation: Split from EP-026-T06 (corrected: EP-026-V04). Move the value to the licence rule table with its legal source, after ENG-512.
- Tests: TC-311-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T07-AC1: No weight limit stays in `LicenseClassMatcher`

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-113-U1` Full table of states and transitions, including the new one | unit | EP-026-T01 | here |
| `TC-114-I1` The same SOS in two parallel requests gives one work item and one notification | integration | EP-026-T02 | CI |
| `TC-115-U1` End offline at 20:00, sync at 23:00 together with earlier events of the same shift, gives 20:00; clock ahead gives server time | unit | EP-026-T03 | here |
| `TC-115-U2` Idle closing stores the last activity | unit | EP-026-T03 | here |
| `TC-117-U1` Backend test compares both directions | unit | EP-026-T04 | here |
| `TC-117-U2` App test reads the lists from the file | unit | EP-026-T04 | here |
| `TC-310-I1` 201 waiting orders give 200 rows and the total 201 | integration | EP-026-T05 | CI |
| `TC-311-U1` Report uses the setting | unit | EP-026-T06 | here |
| `TC-311-U2` Matcher uses the rule value | unit | EP-026-T07 | here |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| EP-026-T07 waits for DEC-16: legal review of the licence rules | NEEDS_VERIFICATION | Task stays BLOCKED; the code keeps 750 kg | Legal adviser |

## 10. Implementation Progress

- Branch: `feat/EP-026-small-dispatch-rules`, on top of `feat/EP-027-access-hardening`
- Changed files: see the report
- Blockers: EP-026-T07 waits for DEC-16
- Next action: CI of the PR; after the answer to DEC-16 run `/impl-plan EP-026` with EP-026-T07

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-026-T01 | `./mvnw verify -DskipITs` | PASS | 1223 tests, 0 failures; `TripStateMachineTest` (TC-113-U1) |
| 2026-12-26 | EP-026-T01 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `StopMilestonesIT` 1, `StopIssuesIT` 8 |
| 2026-12-26 | EP-026-T02 | `./mvnw verify -DskipITs` | PASS | `IncidentEventHandlerTest.SOS_refusedByTheEventTablePublishesNothing` |
| 2026-12-26 | EP-026-T02 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `StopIssuesIT.SOS_twoSimultaneousCopiesRaiseOneAlarm` (TC-114-I1), 5 rounds |
| 2026-12-26 | EP-026-T03 | `./mvnw verify -DskipITs` | PASS | `ShiftEndedEventHandlerTest` 3 (TC-115-U1), `AutoCloseIdleShiftsJobTest` (TC-115-U2) |
| 2026-12-26 | EP-026-T03 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `ShiftEndIT` 1, `DriverEventsBatchIT` 3 |
| 2026-12-26 | EP-026-T04 | `./mvnw verify -DskipITs` | PASS | `StopIssuePolicyTest.DRV06_rulesMatchTheFileOfTheDriverApp` (TC-117-U1) |
| 2026-12-26 | EP-026-T04 | `npx vitest run` in `apps/driver` | PASS | 295 tests, with `stopIssueRules.test.ts` (TC-117-U2) |
| 2026-12-26 | EP-026-T05 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | FAIL | TC-310-I1: the clean-up of the test used DELETE, which the application role may not do |
| 2026-12-26 | EP-026-T05 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `DispatchBoardIT` 6 (TC-310-I1), clean-up by status; `OpenApiExportIT` 1 |
| 2026-12-26 | EP-026-T06 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | FAIL | `SettingsCacheIT` expected 28 keys |
| 2026-12-26 | EP-026-T06 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `SettingsCacheIT` 1 with 32 keys, `ReportApiIT` 5 |
| 2026-12-26 | EP-026-T06 | `./mvnw verify -DskipITs` | PASS | `ReportReaderTest` (TC-311-U1) |
| 2026-12-26 | EP-026-T04 | `pnpm verify` | FAIL | beside the backend suite: 1 of 295 driver tests, `App.handover.test.tsx`, a wait of 1 second |
| 2026-12-26 | EP-026-T04 | `pnpm verify` | PASS | same code with the longer wait: admin 144, driver 295, domain 9, ui 5, api-client 3 |
| 2026-12-26 | EP-026-T01 | PR CI: full `./mvnw -B verify`, Playwright | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-026-V01 | MAJOR | FIXED | T01-AC1 covers every status change, but accept, reject, start and complete write the status without `Trip.apply`; files and work extended |
| EP-026-V02 | MAJOR | FIXED | T03: `last_activity_at` holds server times, so an offline shift end at 20:00 synced at 23:00 would still give 23:00 |
| EP-026-V03 | MAJOR | FIXED | T03: `closeShift` writes the end also into `updated_at`, and no audit entry exists for the closing moment |
| EP-026-V04 | MAJOR | FIXED | T06: the 750 kg half waits for the legal review (DEC-16); split off as T07, BLOCKED |
| EP-026-V05 | MINOR | CLOSED | T05: the order list filters by one status only, so a link cannot show the same waiting orders |
| EP-026-V06 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
