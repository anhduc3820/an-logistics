# Implementation report · EP-015 - Correction rules and clear statements

## Batch 1 · 2026-12-26 · EP-015-T01 to T06

| Task | What changed | Main files |
| --- | --- | --- |
| T01 | The approval threshold of BR-22 is measured against the base value: the value before every edit that nobody approved. Both fields of one measure share the base. The approver sees base value and total deviation | `dispatch/domain/CorrectionPolicy.java`, `dispatch/application/CorrectionEvaluator.java`, `CorrectionStore.findAppliedNewestFirst` |
| T02 | A new arrival or completion time on another business date always waits for approval; so does a time that was empty before | `CorrectionPolicy.evaluateTimestamp` |
| T03 | `GET /trips` puts a trip without a planned start on the day it started, else the day it was created; new filter `code`, new field `referenceAt` | `TripStore`, `ListTripsUseCase`, `CorrectionsPage.tsx` |
| T04 | The column is called "Km chuyến (chung)", next to "Số đơn trên chuyến". No total row adds km | `StatementLineAssembler`, `ByOrderTemplate`, `LinesTable.tsx`, `ops/seed/MauBangKe.java` |
| T05 | No `HANDLED_BY` fact without a value; flag `handled_by_missing` only where goods were handled; the statement prints "Không ghi nhận" | `BillableFactsCalculator`, `StatementCells` |
| T06 | `affectsBilling` in `GET /settings`; the page marks these keys and asks before saving | `SettingKey`, `SettingsPage.tsx` |

Specification: tab 2 (BR-22, billable facts), tab 4, Đ-69, Đ-70. No migration.

Notes for the review:

- `orderCount` is left out of the JSON when it is null, so checksums of lines closed before this release stay the same and ignored discrepancies do not open again (`LateChangesTest.BR24_orderCountMissingInTheClosedLineIsNotALateChange`).
- The number of orders on a trip is counted from the orders that have facts of that trip, because `TripCompleted` carries no order list.
- The flag `handled_by_missing` goes to an order only when the stop belongs to that order.
- The accountant has not confirmed the rule of T01 and T02 yet (Đ-60).
- Deviation: for T03 to T06 tests and code were written in the same step, not test first.
- The sample `bang-ke-mau-1-theo-don.xlsx` was generated again with the new columns.
