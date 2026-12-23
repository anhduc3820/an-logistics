# EP-007 - SOS is always available to the driver

## Metadata

- ID: EP-007
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-013, ENG-014)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

A driver can send an SOS at any time, also outside a shift, and sees honestly whether it has arrived.

Out of scope: duty list, hotline and night rehearsal (ENG-015), and duplicate alerts (ENG-114).

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Server: accept SOS outside an open shift | [ENG-013](../../improvement-plan/03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift): DR-02, GAP-20 |
| BRQ2 | Driver app: SOS button always available, with an honest result | [ENG-014](../../improvement-plan/03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result): DR-02, GAP-20 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `IncidentEventHandler.java:62-65` refuses `SOS_RAISED` with `SHIFT_REQUIRED`, like ordinary incidents. | ENG-013 | OBSERVED |
| `App.tsx:186` and `useInShift.ts:6-15` hide the emergency bar. A refused event leaves the local mark untouched. | ENG-014 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | An SOS sent before the shift starts or after it closed automatically is refused, so nobody is alerted. |
| BRQ2 | Outside a shift the button is hidden, and after a refusal the app still says that the alert was sent. |

## 5. Proposed Solution

The server skips the shift check for SOS only. The app shows the button at all times, together with the real state of the message.

- **Needs these plans first:** none
- **Why these tasks belong together:** Server and app are two halves of one function.

Decisions that apply:

| ID | Decision | State |
| --- | --- | --- |
| DEC-03 | Always accepted, marked as outside a shift, without a location | Final |

## 6. Technical Design

### Architecture

- **EP-007-T01:** execution, dispatch (title of the work item)
- **EP-007-T02:** driver app

### Database changes

- **EP-007-T01:** None. `driver_events.flags` is free text, and `incidents.trip_id` may be empty.

### API changes

- **EP-007-T01:** A new flag value in the batch result. `flags` is an open list, so this is additive.

### Compatibility

- **EP-007-T01:** Old apps gain the behaviour without an update when they send the event.
- **EP-007-T02:** With an older server the refusal is now shown honestly.

### Transactions, concurrency and failure

- **EP-007-T01:** Repeated SOS (see ENG-114); driver without a truck.
- **EP-007-T02:** Offline for a long time; app restarted while sending; refusal after "sending".

### Security

- **EP-007-T01:** The account must still be active and own `driver.self`. Rate limiting stays as for other events.
- **EP-007-T02:** The button must not reveal data of the previous user after logout.

## 7. Implementation Tasks

### EP-007-T01 · Server: accept SOS outside an open shift

- Status: PENDING
- Source: [ENG-013](../../improvement-plan/03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) · Safety · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java`, `backend/src/test/java/vn/anlogistics/tms/execution/application/IncidentEventHandlerTest.java`, `backend/src/test/java/vn/anlogistics/tms/execution/TripEventsIT.java`, `docs/02-nghiep-vu.md`, `docs/05-ung-dung-tai-xe.md`
- Description: An SOS sent before the shift starts or after it closed automatically is refused, so nobody is alerted.
- Implementation: Skip the shift check for `SOS_RAISED` only. Add the flag `OUTSIDE_SHIFT` to the event result. Store a location only if the existing consent and shift rules accept it (`ctx.acceptedLocation()`, BR-28). `INCIDENT_REPORTED` keeps the rule.
- Tests: TC-013-U1, TC-013-U2, TC-013-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-007-T01-AC1: Every SOS from an active driver account opens a work item, whatever the shift state

### EP-007-T02 · Driver app: SOS button always available, with an honest result

- Status: PENDING
- Source: [ENG-014](../../improvement-plan/03-engineering-backlog.md#eng-014--driver-app-sos-button-always-available-with-an-honest-result) · Safety, driver · size S · gate G1
- Priority: P1
- Depends on: EP-007-T01
- Files: `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.tsx`, `frontend/apps/driver/src/screens/EmergencyBar.test.tsx`, `frontend/apps/driver/src/trips/useInShift.ts`, `frontend/apps/driver/src/vi.ts`
- Description: Outside a shift the button is hidden, and after a refusal the app still says that the alert was sent.
- Implementation: Show the emergency bar for every logged-in driver. Show three states: "sending", "received by the office" (after a result other than `REJECTED`) and "not received, call now" with the hotline (after a refusal, or 30 seconds without an answer). If the hotline is empty, show the company number from the bootstrap data, if there is one.
- Tests: TC-014-U1, TC-014-U2, TC-014-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-007-T02-AC1: The text "received" is shown only after the server accepted the event
  - [ ] EP-007-T02-AC2: With no connection the driver sees the phone number within 30 seconds

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-013-U1` SOS without a shift is applied with the flag; an incident without a shift is still refused | unit | EP-007-T01 | here |
| `TC-013-U2` Without a shift no location is stored, even when the phone sends one | unit | EP-007-T01 | here |
| `TC-013-I1` SOS outside a shift opens one `SOS` work item and one notification for the people on duty | integration | EP-007-T01 | CI |
| `TC-014-U1` The bar is visible without a shift | unit | EP-007-T02 | here |
| `TC-014-U2` Each of the three states, including restart while offline | unit | EP-007-T02 | here |
| `TC-014-E1` Extend `frontend/e2e/breakdown-transfer.spec.ts` or add a short flow: SOS before the shift starts appears in the office | e2e or manual | EP-007-T02 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-007`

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
