# Implementation report · EP-026 - Small corrections of dispatch and execution rules

## Batch 1 · 2026-12-26 · EP-026-T01 to T06

| Task | What changed | Main files |
| --- | --- | --- |
| T01 | Every state change of a trip goes through `Trip.apply`. Starting without accepting is an arrow of its own, for own trips | `Trip`, `TripTransition`, `DriverStopActions`, `DriverTripActions`, `TripCompletion` |
| T02 | The events of an SOS or incident are published after the driver event is stored, so a second copy sent at the same moment raises no alarm | `IncidentEventHandler` |
| T03 | A shift ends when the driver pressed the button; an idle shift ends at its last activity. The real closing time is in `updated_at` and in the audit log | `ShiftPolicy`, `ShiftStore`, `ShiftEndedEventHandler`, `AutoCloseIdleShiftsJob` |
| T04 | One file holds the types of stop issues and the responsible parties; a backend test compares it with `StopIssuePolicy` | `stop-issue-rules.json`, `stopIssues.ts` |
| T05 | The board returns `waitingTotal` and says when the list is cut | `DispatchBoardUseCase`, `OrderStore`, `DispatchBoardPage` |
| T06 | Four KPI targets are settings | `SettingKey`, `ReportReader` |

Specification: tab 2 (BR-27, trip diagram, KPI table), tab 4, Đ-73.

Notes for the review:

- Shifts that were closed before this change keep their times; the help text of the shift report says so.
- The link on the board opens the orders with status `UNASSIGNED`. Waiting orders also include rescheduled and partly planned ones, so the two numbers can differ; the link is named accordingly.
- `App.handover.test.tsx` failed twice when several suites ran at once, because it waited 1 second. It now waits up to 5 seconds, as `StopExecution.test.tsx` does. No assertion changed.
- Deviation: tests and code were written in the same step, not test first.

### Next task

EP-026-T07, blocked by DEC-16.
