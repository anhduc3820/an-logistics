# EP-026 - Small corrections of dispatch and execution rules

## Metadata

- ID: EP-026
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-113, ENG-114, ENG-115, ENG-117, ENG-310, ENG-311)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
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

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `Trip.apply` allows `Start` only from `ACCEPTED`. `StopMilestonePolicy.decideStart` allows `DISPATCHED` with an out-of-order flag. | ENG-113 | OBSERVED |
| `IncidentEventHandler.java:101-136` publishes before the event row is inserted; the unique key then refuses only the row. | ENG-114 | OBSERVED |
| `ShiftEndedEventHandler.java:36` uses `ctx.serverTime()`. `AutoCloseIdleShiftsJob.java:43-50` uses the current time. | ENG-115 | OBSERVED |
| `execution/domain/StopIssuePolicy.java:15-17` and `frontend/apps/driver/src/trips/exceptionActions.ts`. | ENG-117 | OBSERVED |
| `DispatchBoardUseCase.java:69` has a fixed limit, oldest first. | ENG-310 | OBSERVED |
| `ReportReader.java:24-28` holds four targets. `LicenseClassMatcher.java:23` holds the 750 kg default. | ENG-311 | OBSERVED |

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
| EP-026-T06 | ENG-512 | EP-010-T01 |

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
- **EP-026-T06:** Repeatable migration for the licence rules only if ENG-512 confirms the value.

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

- Status: PENDING
- Source: [ENG-113](../../improvement-plan/03-engineering-backlog.md#eng-113--put-start-without-accepting-into-the-trip-state-machine) · Dispatch · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/Trip.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/StopMilestonePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/dispatch/domain/TripStateMachineTest.java`, `docs/02-nghiep-vu.md`
- Description: The driver may start a dispatched trip that was never accepted, but the state machine does not know this transition. The rule lives in another class.
- Implementation: Add `TripTransition.StartWithoutAccept` (from `DISPATCHED`, own trips) and call `Trip.apply` from the start path in both cases.
- Tests: TC-113-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T01-AC1: Every status change of a trip goes through `Trip.apply`

### EP-026-T02 · One work item for two simultaneous SOS copies

- Status: PENDING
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

- Status: PENDING
- Source: [ENG-115](../../improvement-plan/03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) · Driver, reporting · size S · gate G3
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/ShiftEndedEventHandler.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJob.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJobTest.java`, `backend/src/test/java/vn/anlogistics/tms/reporting/application/ShiftHoursReportAssemblyTest.java`, `docs/02-nghiep-vu.md`
- Description: Shift hours are too long: the end is the server time, or the time of the idle job.
- Implementation: Manual end: device time, limited to between `last_activity_at` and server time. Idle end: `last_activity_at`; the closing moment stays in `updated_at` and the audit log.
- Tests: TC-115-U1, TC-115-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T03-AC1: The shift report for the examples in the spec shows the real hours

### EP-026-T04 · One tested source for issue types on phone and server

- Status: PENDING
- Source: [ENG-117](../../improvement-plan/03-engineering-backlog.md#eng-117--one-tested-source-for-issue-types-on-phone-and-server) · Driver, execution · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java`, `backend/src/test/java/vn/anlogistics/tms/execution/domain/StopIssuePolicyTest.java`, `frontend/apps/driver/src/trips/exceptionActions.ts`, `frontend/packages/domain/src/waybill-fields.json`
- Description: Issue types and failure parties are written twice and can drift, which would cause refused events.
- Implementation: Put the allowed types per point type and the failure parties into one JSON file in `frontend/packages/domain/src`, like `waybill-fields.json`. The app imports it, and a backend unit test compares it with `StopIssuePolicy`.
- Tests: TC-117-U1, TC-117-U2 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T04-AC1: Changing one side only makes CI fail

### EP-026-T05 · Show when the waiting list is cut off

- Status: PENDING
- Source: [ENG-310](../../improvement-plan/03-engineering-backlog.md#eng-310--show-when-the-waiting-list-is-cut-off) · Dispatch · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchBoardUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `frontend/apps/admin/src/features/dispatch/DispatchBoardPage.tsx`, `backend/src/test/java/vn/anlogistics/tms/dispatch/application/DispatchBoardIT.java`
- Description: The board shows at most 200 waiting orders and says nothing about the rest.
- Implementation: Return `waitingTotal` and show "200 of N" with a link to the filtered order list.
- Tests: TC-310-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T05-AC1: The dispatcher can see that more orders exist

### EP-026-T06 · Move fixed targets and the 750 kg limit to settings

- Status: PENDING
- Source: [ENG-311](../../improvement-plan/03-engineering-backlog.md#eng-311--move-fixed-targets-and-the-750-kg-limit-to-settings) · Reporting, fleet · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/reporting/application/ReportReader.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`, `backend/src/main/java/vn/anlogistics/tms/fleet/domain/LicenseClassMatcher.java`, `docs/dinh-chinh-dac-ta.md`
- Description: Business values are fixed in the code, against the project rule.
- Implementation: Four setting keys `kpi.target_*` with the present values as defaults. The 750 kg value is a legal limit: move it to the licence rule table with its source, after ENG-512.
- Tests: TC-311-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-026-T06-AC1: No percentage or weight limit stays in these two classes

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-113-U1` Full table of states and transitions, including the new one | unit | EP-026-T01 | here |
| `TC-114-I1` The same SOS in two parallel requests gives one work item and one notification | integration | EP-026-T02 | CI |
| `TC-115-U1` End offline at 20:00, sync at 23:00 gives 20:00; clock ahead gives server time | unit | EP-026-T03 | here |
| `TC-115-U2` Idle closing stores the last activity | unit | EP-026-T03 | here |
| `TC-117-U1` Backend test compares both directions | unit | EP-026-T04 | here |
| `TC-117-U2` App test reads the lists from the file | unit | EP-026-T04 | here |
| `TC-310-I1` 201 waiting orders give 200 rows and the total 201 | integration | EP-026-T05 | CI |
| `TC-311-U1` Report uses the setting; matcher uses the rule value | unit | EP-026-T06 | here |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-026`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
