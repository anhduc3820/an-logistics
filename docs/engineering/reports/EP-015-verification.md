# EP-015 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

Six small tasks. The rule of T01 had a gap that would have allowed what it should forbid. T05 contradicts the specification and waits for the owner.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as the source. T05 contradicts Đ-48 item 3 (V06) | `docs/dinh-chinh-dac-ta.md:1942`, `docs/02-nghiep-vu.md:170` |
| 2 Existing implementation | True | Section 3 of the plan |
| 3 Reuse | `BusinessTime`, `VersionDiff` and the correction store are reused | `shared/BusinessTime.java` |
| 4 Feasibility, architecture | OK, no new module call | `settlement/package-info.java` |
| 5 Database | No table changes; `ix_corrections_trip` exists | Migrations of `dispatch` |
| 6 API | Three additive changes were missing (V02, V03, V05) | `ListTripsUseCase.java` |
| 7 Security | T01 and T02 close ways around the approval | `CorrectionPolicy.java` |
| 8 Transactions, concurrency | The request locks the trip row, so parallel corrections are ordered | `RequestCorrectionUseCase.java` |
| 9 Tests | Extended for V01 and V04 | Section 8 |
| 10 Criteria | T04-AC1 is true already: there is no total row today. It protects against a later one | `StatementExcelWriter.java` |
| 11 Tasks | T02 follows T01; the others are independent | Section 7 |

### Findings

**EP-015-V01 · MAJOR · FIXED** – `ODOMETER_START` and `ODOMETER_END` both change the driven km; `ARRIVED_AT` and `WORK_STARTED_AT` both change the waiting time (`CorrectionPolicy.java:82-84`). With one base per field, 9% on the start and 9% on the end pass without approval, together 18%. BR-22 speaks of km or waiting time, not of fields. Correction: one base per trip (km) and per stop (waiting time), rebuilt from the values of both fields before the first correction since the last approved one. Approved means `APPLIED` with `decided_by`; `PENDING` and `REJECTED` do not count. `ApproveCorrectionUseCase` calls the same method and must be adapted.

**EP-015-V02 · MAJOR · FIXED** – `CorrectionDialog.tsx` shows neither the old value nor a deviation, and the plan had no API change. Correction: additive fields `baseValue` and `totalDeviationPct` in the correction answer; the dialog shows them after sending.

**EP-015-V03 · MAJOR · FIXED** – `GET /api/v1/trips` takes date, status and page only. Correction: optional parameter `code`; with a code the date is not needed. List and count use the same filter (`TripStore.java:169-173`, sort line 384). The page prints `plannedStartAt`, which is empty for exactly these trips, and loads at most 100 rows; both corrected in the task.

**EP-015-V04 · MAJOR · FIXED** – `VersionDiff` compares the record fields one by one, and since EP-013 the late changes use it. A closed line has no value for the new field, a rebuilt line has one: every later event of an old line would open a discrepancy. Correction: a value that is missing in the closed version counts as equal, with a test.

**EP-015-V05 · MINOR · CLOSED** – `totalKm` adds all trips of an order (`StatementLineAssembler.java:164`), for example after a redelivery. Correction: the number of orders goes into the trip summary. It comes from `order_snapshots.trip_ids`; when an order joins the trip, the open lines of the other orders are rebuilt. The headings also apply to "Km có hàng", "Km rỗng" and "Số đêm".

**EP-015-V06 · MAJOR · OPEN** – `docs/dinh-chinh-dac-ta.md:1942` says that a stop with only a failed delivery or a skip is not asked and its fact "vẫn ghi `WAREHOUSE`". T05-AC1 forbids this. The specification wins, so the task waits. Question to the owner: may such stops have no loading party at all? Proposed: yes, no fact and no warning, because nothing was handled; a warning only where goods were handled and the value is missing.

**EP-015-V07 · MINOR · CLOSED** – Existing flags are `distance_unavailable`, `odometer_from_device` and `odometer_anomaly`. Correction: new flag `handled_by_missing`.

**EP-015-V08 · MINOR · CLOSED** – Keys that change a statement: cutoff, default period, default assignment rule, odometer deviation, approval threshold. `ExportStatementUseCase` also reads the lifetime of photo links; it changes no amount and is not marked.

**EP-015-V09 · MINOR · CLOSED** – `CorrectionPolicy` is pure and gets no cutoff today. The use case passes it; `BusinessTime.businessDate` calculates. No old value: approval needed.

**EP-015-V10 · MINOR · CLOSED** – Several tasks change an endpoint, a table or a rule, but their Files lists did not name the migration, `api/openapi.yaml`, the generated client or the tab. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- The template file `docs/mau-bang-ke/bang-ke-mau-1-theo-don.xlsx` was not compared with the new heading.
- DEC-06 is provisional.

## Round 2 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

Only T05 changed. The owner answered V06 on 2026-12-25: a stop with only a failed delivery or a skip has no loading party and no warning. The code, the other tasks and the commit are the same as in round 1; their results stay.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | The contradiction is decided. T05 changes Đ-48 item 3 in its PR | `docs/dinh-chinh-dac-ta.md:1942` |
| 2 Existing implementation | The calculator knows the tasks of a stop, so "goods were handled" can be decided there | `BillableFactsCalculator.java:136-147` |
| 9 Tests | TC-116-U1 extended | Section 8 of the plan |
| 11 Tasks | T05 is READY; EP-014-T02 needs it for its finding about the loading party | Section 7 |

Conditions: none open. DEC-06 is still provisional.
