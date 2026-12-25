# 05 · Acceptance Criteria

## Status values

| Status | Meaning |
| --- | --- |
| `BLOCKED` | A decision or outside contribution is missing. The task names it |
| `TODO` | Can start when its dependencies are `DONE` |
| `IN_PROGRESS` | A branch exists |
| `IN_REVIEW` | A PR exists and its CI has run |
| `DONE` | Merged, **and** every criterion has evidence in the register below |
| `NOT_NEEDED` | A check showed that the problem does not exist. The proof is linked |

A merged PR alone is not `DONE`. If a criterion can be shown only on staging or on a phone, the status stays `IN_REVIEW` until that is done.

## Ready to start

- All dependencies are `DONE`, and all named decisions are answered and written into the specification.
- The problem still exists in the current code.
- For size L: the task is split into PRs, each with its own acceptance criterion.
- For risk `High` in [01](01-priority-matrix.md): the way back is described.

## Definition of Done

Every line can be checked with a command or a link.

| # | Condition | Proof |
| --- | --- | --- |
| 1 | All acceptance criteria of the task are met | Evidence register filled in |
| 2 | All listed test cases exist and pass | Test names in the PR; the code of the rule is in the name |
| 3 | `cd backend && ./mvnw verify` passes, including integration tests | Green CI job `backend` |
| 4 | `cd frontend && pnpm verify` passes | Green CI job `frontend` |
| 5 | End-to-end flows pass, without a new repeated attempt | Green CI job `e2e` |
| 6 | Line coverage of `domain/` is at least 90% | JaCoCo check in the build |
| 7 | A defect correction has a test that failed before | Failing output in the PR |
| 8 | `api/openapi.yaml` is up to date, and oasdiff finds no breaking change | Green CI |
| 9 | The previous app version works with the new schema, for tasks with a migration | Statement in the PR; rehearsal for risk `High` |
| 10 | Every use case has one permission marker, and new endpoints are in `EndpointPermissionIT` | Green ArchUnit and permission tests |
| 11 | No phone number, coordinate, password or token in the log | Review; `LogMaskingIT` |
| 12 | Specification tab and errata entry are in the same PR | Link in the PR |
| 13 | At most about 400 changed lines without generated files, one purpose | PR size, or a reason in the PR |
| 14 | The spec review and the done check of the project were run | Result in the PR |
| 15 | No open dependency was passed over | Every "Depends on" is `DONE` |

Tasks without code (documents, decisions, drills) need lines 1, 12 and 15.

## Gate criteria

A gate is passed when the owner has seen the proof for each line. An exception needs a written reason, a responsible person and a date.

### G0: before the first staging deployment

- [ ] ENG-001 and ENG-002 are `DONE`
- [ ] CI starts the app from the generated settings and uploads a file
- [ ] DEC-01 is answered

### G1: before the first real trip (pilot start)

- [ ] All G0 and G1 tasks are `DONE`, or the owner accepted the exception in writing with a reason
- [ ] A release from CI runs on staging; rollback, restore and alarms were rehearsed, with dates
- [ ] Restore: data age at most 15 minutes, duration at most 4 hours
- [ ] Load report: no container reaches its memory limit when all phones connect again at once
- [ ] Every phone model has 20 photos in a row without an error
- [ ] An SOS at night reached a person within `sos.escalate_after_min`
- [ ] The consistency checks report 0 on staging after the end-to-end suite
- [ ] Legal answers exist, or the owner accepted the risk in writing
- [ ] The client's side confirmed DEC-07, DEC-08 and DEC-12 in writing

### G2: before the first real period is closed

- [ ] All G2 tasks are `DONE`
- [ ] Closing with a pending correction is refused until it is acknowledged
- [ ] A change after closing appears as a discrepancy within one minute
- [ ] Positions of all 7 trucks for one working week, compared with the odometer
- [ ] The accountant confirmed DEC-04 to DEC-06 in writing

### G3: before the present process is stopped (go-live)

- [ ] All G3 tasks are `DONE`, or moved to G4 with a reason
- [ ] One full period in both systems: every difference is explained
- [ ] No P0 or P1 defect is open
- [ ] For 14 days in a row: no lost event, and consistency counts of 0 or explained
- [ ] The client accepted in writing

### G4: after go-live

- [ ] Each task has its own decision; there is no common condition

## Evidence register

125 criteria. The wording comes from [03](03-engineering-backlog.md); change it there first, then here. Enter a link to a CI run, PR, report or photo in the last column. "Tested" without a link is not evidence.

### Phase 0 · Critical defects and production blockers

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-001-1` | An app started with only the variables written by `infra/bin/render-env.sh` returns `https://` upload addresses for the configured proofs bucket | TC-001-U1…U3 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704477), [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397) |
| `AC-001-2` | `prod` with a local or unknown storage mode does not start | TC-001-U1…U3 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704477) |
| `AC-002-1` | Reverting ENG-001 makes this CI step fail | TC-002-I1…I2 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [EP-001 review](../engineering/reviews/EP-001-review.md): shown locally on a temporary copy |
| `AC-002-2` | The step runs in the PR workflow whenever `backend/` or `infra/` changes | TC-002-I1…I2 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397) |
| `AC-003-1` | On staging, a wrong bucket policy makes the smoke test fail | TC-003-I1 | Open: needs staging (DEC-01), [EP-001 review](../engineering/reviews/EP-001-review.md) |
| `AC-003-2` | The log of a successful deployment shows the upload and export lines as `ok` | TC-003-I1 | Open: needs staging (DEC-01), [EP-001 review](../engineering/reviews/EP-001-review.md) |
| `AC-004-1` | Every decision has an answer with date, or a responsible person with a deadline | Review of the document | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [Đ-60](../dinh-chinh-dac-ta.md). Client page not sent yet (EP-002-V07) |
| `AC-004-2` | Every answered decision that changes behaviour is merged into its spec tab | Review of the document | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [Đ-60](../dinh-chinh-dac-ta.md), tabs 2 and 5 |
| `AC-005-1` | A release built by CI runs on staging and its version is visible | TC-005-I1, TC-005-E1 | – |
| `AC-005-2` | The runbook contains the date and the corrections found during the run | TC-005-I1, TC-005-E1 | – |
| `AC-006-1` | Every alarm has a recorded delivery time and recipient role | TC-006-I1 | – |
| `AC-006-2` | Rollback after a migration succeeds within the maintenance window | TC-006-I1 | – |
| `AC-007-1` | The runbook has a line with date, database size, duration and data age | TC-007-I1 | – |
| `AC-007-2` | Data age is at most 15 minutes and duration at most 4 hours, or a task exists for the difference | TC-007-I1 | – |
| `AC-008-1` | During a one-hour outage a phone sends at most 20 batch requests | TC-008-U1…U2 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582) |
| `AC-008-2` | After the outage all events are sent in order, and none is lost or marked as refused | TC-008-U1…U2 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582) |
| `AC-009-1` | One permanently refused event delays the others by at most one sync run | TC-009-U1…U3, TC-009-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) |
| `AC-009-2` | No code path deletes an event without a known final result | TC-009-U1…U3, TC-009-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582) |
| `AC-010-1` | No single event can fail the same batch twice for a permanent reason | TC-010-U1, TC-010-I1…I2 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512) |
| `AC-010-2` | The metric for received events counts refusals caused by internal errors separately | TC-010-U1, TC-010-I1…I2 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704477) |
| `AC-011-1` | The query "PENDING tasks on COMPLETED trips" returns 0 after every completion test | TC-011-U1, TC-011-I1…I2, TC-011-E1 | – |
| `AC-011-2` | The order can be put on a new trip without any manual repair | TC-011-U1, TC-011-I1…I2, TC-011-E1 | – |
| `AC-012-1` | A driver cannot complete a trip with skipped stops without seeing their names | TC-012-U1…U2 | – |
| `AC-013-1` | Every SOS from an active driver account opens a work item, whatever the shift state | TC-013-U1…U2, TC-013-I1 | [PR 118](https://github.com/anhduc3820/an-logistics/pull/118), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745/job/159539236315), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745/job/159539236344) |
| `AC-014-1` | The text "received" is shown only after the server accepted the event | TC-014-U1…U2, TC-014-E1 | [PR 118](https://github.com/anhduc3820/an-logistics/pull/118), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745/job/159539236382), [EP-007 review](../engineering/reviews/EP-007-review.md) |
| `AC-014-2` | With no connection the driver sees the phone number within 30 seconds | TC-014-U1…U2, TC-014-E1 | [PR 118](https://github.com/anhduc3820/an-logistics/pull/118), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51615763745/job/159539236382), [EP-007 review](../engineering/reviews/EP-007-review.md). Only with a filled hotline (EP-007-V10, ENG-015) |
| `AC-015-1` | The person on duty confirms the alert within `sos.escalate_after_min`, and the result is recorded in the guide | TC-015-I1, TC-015-E1 | – |

### Phase 1 · Business correctness and data integrity

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-101-1` | No event is sent in a session of another user | TC-101-U1…U3, TC-101-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) |
| `AC-101-2` | No event is lost during the upgrade in the tests above | TC-101-U1…U3, TC-101-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582). Not yet on a real phone (EP-004-V30) |
| `AC-102-1` | Every accepted event is visible as a work item within one minute | TC-102-U1, TC-102-I1…I3 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512) |
| `AC-102-2` | The endpoint accepts any event the batch endpoint refuses, except invalid JSON | TC-102-U1, TC-102-I1…I3 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512) |
| `AC-103-1` | While the phone is online there is no state in which logout stays blocked for more than one sync run | TC-103-U1…U2, TC-103-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471). Exception accepted by the project owner on 2026-12-23: [EP-004-R14](../engineering/plans/EP-004-driver-event-handover.md#12-review-findings) |
| `AC-104-1` | The office can finish every undelivered event without a developer | TC-104-U1, TC-104-I1, TC-104-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) |
| `AC-105-1` | Later stops reach the office although one photo failed | TC-105-U1…U3, TC-105-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) |
| `AC-105-2` | Driver and office both see which stop lacks its photo | TC-105-U1…U3, TC-105-E1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471) |
| `AC-106-1` | 20 consecutive CI runs of the new tests give the same result | TC-106-I1…I2 | – |
| `AC-106-2` | The helper is described in `docs/09-quy-chuan-phat-trien.md` with one example | TC-106-I1…I2 | – |
| `AC-107-1` | Each test fails when the related lock or unique key is removed (shown once in the PR) | TC-107-I1…I2 | [PR 120](https://github.com/anhduc3820/an-logistics/pull/120), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326037), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019), [EP-013 review](../engineering/reviews/EP-013-review.md) |
| `AC-108-1` | Of two parallel overlapping assignments, exactly one succeeds without a warning | TC-108-I1…I2 | – |
| `AC-109-1` | The query "CANCELLED orders with an active task" returns 0 after all race tests | TC-109-I1…I2 | – |
| `AC-110-1` | The logic for revision numbers exists in one class only | TC-110-U1, TC-110-I1 | [PR 120](https://github.com/anhduc3820/an-logistics/pull/120), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326037), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019), [EP-013 review](../engineering/reviews/EP-013-review.md) |
| `AC-110-2` | Km in the open statement equals km in `execution` after every test | TC-110-U1, TC-110-I1 | [PR 120](https://github.com/anhduc3820/an-logistics/pull/120), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326037), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019), [EP-013 review](../engineering/reviews/EP-013-review.md) |
| `AC-111-1` | All five counts are 0 on the data left behind by the end-to-end suite | TC-111-I1…I2 | – |
| `AC-111-2` | The metrics are visible, and an alarm exists for a count above 0 | TC-111-I1…I2 | – |
| `AC-112-1` | Every violation leads to exactly one open work item with a link to the order or trip | TC-112-I1 | – |
| `AC-113-1` | Every status change of a trip goes through `Trip.apply` | TC-113-U1 | – |
| `AC-114-1` | Exactly one `SosRaised` exists per event ID | TC-114-I1 | – |
| `AC-115-1` | The shift report for the examples in the spec shows the real hours | TC-115-U1…U2 | – |
| `AC-116-1` | No statement shows a loading party that nobody entered | TC-116-U1…U2 | – |
| `AC-117-1` | Changing one side only makes CI fail | TC-117-U1…U2 | – |

### Phase 2 · Core logistics workflows

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-201-1` | A driver with the flag cannot reach the trip list in the app before changing the password | TC-201-U1, TC-201-E1 | [PR 119](https://github.com/anhduc3820/an-logistics/pull/119), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51638184354/job/159614109556), [EP-008 review](../engineering/reviews/EP-008-review.md). TC-201-E1 not run yet |
| `AC-202-1` | Every loaded order of a cancelled trip has an open work item or an open trip | TC-202-U1, TC-202-I1, TC-202-E1 | – |
| `AC-203-1` | An order whose goods were not ready is never shown as being on a truck | TC-203-U1…U2, TC-203-I1, TC-203-E1 | – |
| `AC-204-1` | Goods on board after a late cancellation always have a work item | TC-204-U1, TC-204-I1 | – |
| `AC-205-1` | A late cancellation after a transfer gives the same work item as without one | TC-205-U1, TC-205-I1 | – |
| `AC-206-1` | The end-to-end test passes 20 times without a repeated attempt | TC-206-U1, TC-206-E1 | – |
| `AC-207-1` | Every model has a dated result for each line | TC-207-E1 | – |
| `AC-207-2` | No open P0 or P1 defect remains from the trials | TC-207-E1 | – |
| `AC-208-1` | The PR moves code only, and the request body for the existing test cases is identical | TC-208-U1, TC-208-E1 | – |
| `AC-209-1` | A dispatcher can set and correct a point for an address that is not in the catalogue | TC-209-U1, TC-209-E1 | – |
| `AC-210-1` | The client checked and approved the imported lists in writing | TC-210-U1, TC-210-I1 | – |
| `AC-210-2` | Each line of the input appears in the report with a result | TC-210-U1, TC-210-I1 | – |
| `AC-211-1` | 7 trucks and all drivers are ready for dispatch without manual entry | TC-211-U1, TC-211-I1, TC-211-E1 | – |

### Phase 3 · Dispatch and real-time

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-301-1` | No trip is dispatched with a warning that nobody acknowledged | TC-301-U1, TC-301-I1 | – |
| `AC-302-1` | A trip that is not accepted at the configured time has exactly one open work item | TC-302-U1, TC-302-I1 | – |
| `AC-303-1` | On past data of one pilot week the alert is useful in the dispatcher's judgement, otherwise it is switched off by setting | TC-303-U1, TC-303-I1 | – |
| `AC-304-1` | No open trip belongs to a disabled driver without an open work item | TC-304-U1, TC-304-I1 | – |
| `AC-305-1` | A real delivery can be recorded from the conflict without typing it again | TC-305-U1, TC-305-I1…I2, TC-305-E1 | – |
| `AC-305-2` | `driver_events` rows are never updated or deleted | TC-305-U1, TC-305-I1…I2, TC-305-E1 | – |
| `AC-306-1` | The dispatcher resolves a conflict in the dialog without opening another page | TC-306-U1, TC-306-E1 | – |
| `AC-307-1` | An accepted ADR names the interface, and anonymised samples are in the test resources | Review of the document | – |
| `AC-308-1` | All contract tests pass, and a slow provider never delays trip completion by more than 2 seconds | TC-308-U1, TC-308-I1 | – |
| `AC-309-1` | The report covers all 7 trucks, and the client confirmed the setting | Review of the document | – |
| `AC-310-1` | The dispatcher can see that more orders exist | TC-310-I1 | – |
| `AC-311-1` | No percentage or weight limit stays in these two classes | TC-311-U1 | – |

### Phase 4 · Settlement and financial consistency

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-401-1` | No event for a closed period disappears without a row or a proof that nothing changed | TC-401-U1, TC-401-I1…I2 | [PR 120](https://github.com/anhduc3820/an-logistics/pull/120), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326037), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019), [EP-013 review](../engineering/reviews/EP-013-review.md) |
| `AC-401-2` | Closed versions keep their checksum in all tests | TC-401-U1, TC-401-I1…I2 | [PR 120](https://github.com/anhduc3820/an-logistics/pull/120), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326037), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019), [EP-013 review](../engineering/reviews/EP-013-review.md) |
| `AC-402-1` | The accountant sees a late change at the latest one minute after it happened | TC-402-U1, TC-402-I1, TC-402-E1 | [PR 120](https://github.com/anhduc3820/an-logistics/pull/120), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326019), [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654/job/160159326047), [EP-013 review](../engineering/reviews/EP-013-review.md) |
| `AC-403-1` | No correction can stay pending for ever | TC-403-U1, TC-403-I1…I2 | – |
| `AC-404-1` | A clean period gives an empty list | TC-404-U1, TC-404-I1 | – |
| `AC-404-2` | Each finding names at least one order that the user can open | TC-404-U1, TC-404-I1 | – |
| `AC-405-1` | No period with findings closes without a recorded acknowledgement | TC-405-U1, TC-405-I1 | – |
| `AC-406-1` | A clean period closes with the same number of clicks as today | TC-406-U1, TC-406-E1 | – |
| `AC-407-1` | A period with a redelivery under way cannot be closed without acknowledgement | TC-407-U1, TC-407-I1 | – |
| `AC-408-1` | No trip or waiting time appears in two closed statements | TC-408-U1, TC-408-I1, TC-408-E1 | – |
| `AC-409-1` | The unapproved total change of a field never exceeds `edit.approval_threshold_pct` | TC-409-U1, TC-409-I1 | – |
| `AC-410-1` | No order changes its period through a correction without a second person | TC-410-U1 | – |
| `AC-411-1` | Every completed trip of an open period can be found on the page | TC-411-U1, TC-411-I1 | – |
| `AC-412-1` | No total row adds shared km | TC-412-U1 | – |
| `AC-413-1` | Every key used by `settlement` or by the billable facts is marked | TC-413-U1 | – |
| `AC-414-1` | Every confirmed rule from DEC-13 can be stored without free text | TC-414-U1, TC-414-I1 | – |
| `AC-415-1` | For one past period the client's own calculation gives the same quantities | TC-415-U1, TC-415-I1 | – |
| `AC-416-1` | The price lists of two real contracts can be entered completely | TC-416-U1, TC-416-I1 | – |
| `AC-417-1` | One past period is reproduced to the exact amount | TC-417-U1, TC-417-I1 | – |
| `AC-418-1` | Every difference between calculated and final amount has a reason and two names | TC-418-U1, TC-418-I1 | – |
| `AC-419-1` | The accounting product imports the file without manual changes | TC-419-U1, TC-419-E1 | – |

### Phase 5 · Security and operational reliability

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-501-1` | A user with the flag cannot read any order, trip or statement through the API | TC-501-U1, TC-501-I1, TC-501-E1 | [PR 119](https://github.com/anhduc3820/an-logistics/pull/119), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51638184354/job/159614109605), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51638184354/job/159614109655), [EP-008 review](../engineering/reviews/EP-008-review.md). TC-501-E1 not run yet |
| `AC-502-1` | Every refused login runs one hash calculation | TC-502-U1 | [PR 119](https://github.com/anhduc3820/an-logistics/pull/119), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51638184354/job/159614109605), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51638184354/job/159614109655), [EP-008 review](../engineering/reviews/EP-008-review.md) |
| `AC-503-1` | Wrong attempts from one address do not stop the user from logging in elsewhere | TC-503-U1, TC-503-I1 | – |
| `AC-504-1` | A production server does not start while the state of an integration is unknown | TC-504-U1, TC-504-I1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704477), [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397), [terraform](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704437) |
| `AC-505-1` | An administrator sees within the application that push is off | TC-505-U1, TC-505-I1 | – |
| `AC-506-1` | The runbook describes the whole procedure without a database console | TC-506-U1, TC-506-I1 | – |
| `AC-507-1` | The environment of the app container has no owner password | TC-507-I1 | – |
| `AC-508-1` | A person with full rights on the server cannot delete the copy | TC-508-I1 | – |
| `AC-509-1` | Either a written proof that the value is harmless, or no usable value in the table | TC-509-U1, TC-509-I1 | – |
| `AC-510-1` | A retry succeeds at most 5 minutes after a crash | TC-510-I1 | – |
| `AC-511-1` | An oversized body never reaches the app | TC-511-I1 | – |
| `AC-512-1` | A dated written answer exists for each of the four topics | TC-512-U1 | – |
| `AC-513-1` | The waybill shows the number entered on the screen | TC-513-U1, TC-513-I1 | – |
| `AC-514-1` | Each statement about unbuilt features was checked against the code, with the class or migration named in the PR | Review of the document | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [report](../engineering/reports/EP-002-implementation.md) |
| `AC-515-1` | Every difference between the two statements is explained | TC-515-E1 | – |
| `AC-515-2` | No P0 or P1 defect is open, and the client accepts in writing | TC-515-E1 | – |

### Phase 6 · Performance and scalability

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-601-1` | A dated report shows each NFR as met or not, with a task for each miss | TC-601-I1 | – |
| `AC-601-2` | No container reaches its memory limit during the peak | TC-601-I1 | – |
| `AC-602-1` | No storage call lasts longer than its limit | TC-602-U1, TC-602-I1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512) |
| `AC-603-1` | No storage request happens while a connection is held in the driver event path | TC-603-U1, TC-603-I1 | – |
| `AC-604-1` | The diff contains moved code and new constructors only | TC-604-I1 | – |
| `AC-604-2` | Each new class has one stated purpose | TC-604-I1 | – |
| `AC-605-1` | No page file has more than 400 lines after its PR | TC-605-U1 | – |
| `AC-606-1` | The coverage value is visible in every PR, and a fall below the threshold fails the job | TC-606-I1 | [PR 115](https://github.com/anhduc3820/an-logistics/pull/115), [frontend](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704582). Failure below the threshold shown locally only |
| `AC-607-1` | The size is printed in every PR that changes the frontend | TC-607-U1, TC-607-E1 | – |

### Phase 7 · Advanced logistics capabilities

| ID | Criterion | Shown by | Evidence |
| --- | --- | --- | --- |
| `AC-701-1` | The permission test covers branch as well as role for orders and trips | TC-701-U1, TC-701-I1 | – |
| `AC-702-1` | A user of branch A finds no data of branch B in any screen or file | TC-702-I1 | – |
| `AC-703-1` | On past trips the first three suggestions contain the chosen truck in the share agreed with the dispatcher | TC-703-U1 | – |
| `AC-704-1` | All open claims of a customer can be listed with their evidence | TC-704-U1, TC-704-I1 | – |
