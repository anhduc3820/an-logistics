# EP-016 - Real GPS provider and proven distance

## Metadata

- ID: EP-016
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-307, ENG-308, ENG-309)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Positions of all trucks come from the real provider, and the distance in the statement is compared with the odometer.

Out of scope: a forecast of arrival times.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Choose the GPS provider interface | [ENG-307](../../improvement-plan/03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface): IMP-014, AUD-06, GAP-05 |
| BRQ2 | Adapter for the real GPS provider | [ENG-308](../../improvement-plan/03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider): IMP-014, AUD-06, GAP-05 |
| BRQ3 | Compare GPS distance with the odometer for a week | [ENG-309](../../improvement-plan/03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week): IMP-014, GAP-05 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| ADR-08 waits for a trial. `VehiclePositionProvider` and a simulated source exist. | ENG-307 | OBSERVED |
| `tms.tracking.provider` knows `none` and `simulated`. | ENG-308 | OBSERVED |
| The setting `odometer.deviation_pct` has an assumed default of 15. | ENG-309 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The interface of the real tracking devices is unknown. |
| BRQ2 | Without real positions the map is empty and trip distance rests on the odometer only. |
| BRQ3 | Nobody knows how exact the measured distance is. |

## 5. Proposed Solution

Choose the interface after a trial and record it in an ADR, build the adapter behind the existing port, then compare for one week.

- **Needs these plans first:** EP-001 (EP-001-T04); EP-009 (EP-009-T01)
- **Why these tasks belong together:** Three steps of one integration.

## 6. Technical Design

### Architecture

- **EP-016-T01:** documentation
- **EP-016-T02:** tracking
- **EP-016-T03:** operations

### Database changes

- **EP-016-T02:** None expected; `tracking` tables hold provider data already.

### API changes

None.

### Compatibility

- **EP-016-T01:** Documentation only.
- **EP-016-T02:** `none` stays possible.
- **EP-016-T03:** Only a setting may change.

### Transactions, concurrency and failure

- **EP-016-T01:** No interface offered: record the alternatives (file export, other device) and ask the owner.
- **EP-016-T02:** Empty, late, malformed, slow and doubled answers; time without zone; login expired during the day.
- **EP-016-T03:** Trucks without signal for hours: mark them, do not leave them out.

### Security

- **EP-016-T01:** Credentials only in the parameter store.
- **EP-016-T02:** Do not log positions or credentials. Validate all values from outside.
- **EP-016-T03:** Only plates and km in the report, no routes.

## 7. Implementation Tasks

### EP-016-T01 · Choose the GPS provider interface

- Status: BLOCKED
- Source: [ENG-307](../../improvement-plan/03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface) · Tracking · size S · gate G2
- Priority: P1
- Depends on: -
- Blocked by: DEC-14, see section 9
- Files: `docs/adr/README.md`, `docs/06-tich-hop-ben-ngoai.md`, `backend/src/main/java/vn/anlogistics/tms/tracking/domain/VehiclePositionProvider.java`
- Description: The interface of the real tracking devices is unknown.
- Implementation: Get the documentation and test credentials of the provider of the installed devices. Record the answers for a normal hour, no signal, unknown device and expired login. Remove real plates and positions from the samples. Write an ADR with limits, update interval, time zone and cost.
- Tests: None; review of the result
- Acceptance criteria:
  - [ ] EP-016-T01-AC1: An accepted ADR names the interface, and anonymised samples are in the test resources

### EP-016-T02 · Adapter for the real GPS provider

- Status: BLOCKED
- Source: [ENG-308](../../improvement-plan/03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) · Tracking · size M · gate G2
- Priority: P1
- Depends on: EP-016-T01, EP-001-T04
- Blocked by: DEC-14, see section 9
- Files: `backend/src/main/java/vn/anlogistics/tms/tracking/infrastructure/SimulatedPositionProvider.java`, `backend/src/main/java/vn/anlogistics/tms/tracking/domain/VehiclePositionProvider.java`, `backend/src/test/java/vn/anlogistics/tms/tracking/DeviceTrackingIT.java`, `backend/src/main/resources/application.yaml`, `infra/bin/render-env.sh`, `docs/06-tich-hop-ben-ngoai.md`
- Description: Without real positions the map is empty and trip distance rests on the odometer only.
- Implementation: Implement `VehiclePositionProvider` behind `@ConditionalOnProperty`, with connect and total timeouts below half the polling interval, removal of duplicates by device and time, and counters for errors and age of data. `distanceKm` runs inside a listener: total timeout 2 seconds, then return empty, so that the own calculation is used.
- Tests: TC-308-U1, TC-308-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-016-T02-AC1: All contract tests pass, and a slow provider never delays trip completion by more than 2 seconds

### EP-016-T03 · Compare GPS distance with the odometer for a week

- Status: PENDING
- Source: [ENG-309](../../improvement-plan/03-engineering-backlog.md#eng-309--compare-gps-distance-with-the-odometer-for-a-week) · Tracking, settlement · size S · gate G2
- Priority: P1
- Depends on: EP-009-T01, EP-016-T02
- Files: `docs/06-tich-hop-ben-ngoai.md`, `ops/perf/README.md`
- Description: Nobody knows how exact the measured distance is.
- Implementation: After one working week, list per trip: odometer km, provider km, own calculation. Explain each difference above 10%, and propose a value for the setting.
- Tests: None; review of the result
- Acceptance criteria:
  - [ ] EP-016-T03-AC1: The report covers all 7 trucks, and the client confirmed the setting

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-308-U1` Mapping of each recorded sample | unit | EP-016-T02 | here |
| `TC-308-I1` Contract tests against the samples through a local HTTP server, including a slow answer | integration | EP-016-T02 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| Interface, limits and accuracy of the provider are unknown | NEEDS_VERIFICATION | The adapter cannot be designed in detail before the choice | Client (DEC-14) |
| EP-016-T01 waits for DEC-14: GPS provider, its interface and credentials | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Client |
| EP-016-T02 waits for DEC-14: GPS provider, its interface and credentials | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-016-T01 (DEC-14), EP-016-T02 (DEC-14)
- Next action: Run `/verify-plan EP-016`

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
