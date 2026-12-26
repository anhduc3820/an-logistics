# Implementation report · EP-014 - Readiness check before closing a period

## Batch 1 · 2026-12-26 · EP-014-T01 to T05

| Task | What changed | Main files |
| --- | --- | --- |
| T01 | A correction can be rejected after the period was closed; approval stays blocked. New event `CorrectionRejected`; `settlement` keeps the state of each correction, final states win in any order | `CorrectionPolicy`, `RejectCorrectionUseCase`, `PeriodReadinessStore`, migration `V202612261000` |
| T02 | `GET /settlement/periods/{id}/readiness` lists nine kinds of unfinished work | `PeriodReadiness`, `PeriodReadinessReader`, `EventBacklog` |
| T03 | Closing calculates the list again inside the company lock. Unprocessed events give `422 PERIOD_NOT_READY`, a kind without acknowledgement gives `409 WARNINGS_NOT_ACKNOWLEDGED`; the acknowledgement is an audit entry | `ClosePeriodUseCase`, `SettlementController` |
| T04 | Closing dialog with one checkbox per kind and links to the orders; a clean period still needs two clicks | `ClosePeriodDialog.tsx` |
| T05 | Order status and trip anomalies reach `settlement` by event | `ReadinessListener` |

Specification: tab 2 (BR-24), tab 3, tab 4, Đ-71, accountant guide.

Notes for the review:

- **Release:** server and office web go out together. An older office web cannot acknowledge, so it cannot close a period with unfinished work.
- `event_publication` has no company column, so unprocessed events are counted over all companies.
- Findings about lines count orders. The acknowledgement is per kind, not per order.
- `TRIP_NOT_COMPLETED` covers only trips that `settlement` knows from an order of the period.
- No backfill: corrections, order states and anomalies from before this release give no finding. There is no production data yet.
- Existing tests that close a period now acknowledge the findings, because their period contains the present day. No assertion was removed.
- Deviation: for T04 tests and code were written in the same step, not test first.
- The accountant has not confirmed these rules (DEC-04, DEC-05).
