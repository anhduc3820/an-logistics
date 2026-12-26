# Implementation report · EP-018 - Early alerts for the dispatcher

## Batch 1 · 2026-12-26 · EP-018-T01 to T04

| Task | What changed | Main files |
| --- | --- | --- |
| T01 | Work items `TRIP_NOT_ACCEPTED` and `TRIP_NOT_STARTED`, opened and closed by the job that already runs every minute | `TripAlerts`, `TripAlertPolicy`, `TripAlertStore`, `UnseenTripJob`, migration `V202612261500` |
| T02 | Work item `STOP_LATE`, one per stop, closed on arrival; `dispatch.late_alert_min = 0` switches it off | the same files |
| T03 | Events `DriverAvailabilityChanged` and `UserDisabled`; one `DRIVER_UNAVAILABLE` per open trip; a warning after saving | `UpdateDriverUseCase`, `UpdateUserUseCase`, `DriverUnavailableListener`, `DriversPage`, `UsersPage` |
| T04 | Event `ConsistencyIssueFound`; one open `DATA_ANOMALY` per check and record; links to the trip and the order in the list | `ConsistencyCheckJob`, `DataAnomalyListener`, `WorkItemsPanel` |

Specification: tabs 1, 2, 3, 4, Đ-74.

Notes for the review:

- Three partial unique indexes keep one open item per trip, stop or record, also when two workers run at once.
- An alert closes at the next run of the job, at most one minute after its reason is gone. This keeps the rule in one query instead of five use cases.
- If the plan of a trip moves later while its alert is open, the item stays open until the trip is accepted, started or recalled.
- The queries of T01 and T02 are in the new class `TripAlertStore`, not in `WorkItemStore`, which is already large.
- **Open for the dispatcher (EP-018-V03, DEC-10):** the values 60, 15 and 30 minutes, and no second alert for unseen trips and for trips sent shortly before the start.
- **Open until the pilot (EP-018-V05):** T02-AC1 needs the judgement of the dispatcher on one week of data.
- The warning after saving has no component test yet; it comes with the dialogs in EP-028-T03.
- Deviation: tests and code were written in the same step, not test first.
