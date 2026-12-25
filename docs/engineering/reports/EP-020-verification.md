# EP-020 - Verification

## Round 1 · 2026-12-25 · NEEDS_REVISION · commit c066c00

The aim fits DEC-05, but the plan names the danger of double billing without a rule that prevents it.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-408. BR-23 needs the rule of V02 | `docs/02-nghiep-vu.md:171` |
| 2 Existing implementation | True, but a second constraint exists (V03) | Migration lines 48-49 |
| 3 Reuse | Discrepancies of EP-013 are the right start | `PeriodDiscrepancyRecorder.java` |
| 4 Feasibility, architecture | OK, inside `settlement` | `settlement/package-info.java` |
| 5 Database | Corrected (V03, V05) | Section 6 |
| 6 API | Additive | Section 6 |
| 7 Security | `statement.manage` fits | `docs/07-bao-mat.md` |
| 8 Transactions, concurrency | Double billing open (V01) | `SettlementLineMaterializer.java:72` |
| 9 Tests | Add a test: supplement, then reopening of the first period | Section 8 |
| 10 Criteria | T01-AC1 is right and cannot be reached yet | Section 7 |
| 11 Tasks | Waits for EP-014-T05 | Section 7 |

### Findings

**EP-020-V01 · CRITICAL · OPEN** – The plan names the danger but no mechanism. `SettlementLineMaterializer` builds the line of an order from all its trips; after a reopening it would take in the redelivery that the supplement already bills. Proposed: column `covered_trip_ids uuid[]` on the supplement; the main line always leaves out trips covered by a supplement, whatever the state of either period. Reopening the first period then changes nothing for these trips, and events of a covered trip update the supplement while its period is open.

**EP-020-V02 · CRITICAL · OPEN** – "Only the new work" is clear for trips, stops, km and waiting time. It is not clear for order status, completion time, delivered quantity and paperwork, which belong to the order. It is also not clear for a discrepancy without a new trip, for example corrected km of a billed trip. Proposed: a supplement is allowed only if the discrepancy has trips that the closed version does not have, otherwise 422 and the way is reopening; order-level values stay on the main line as closed, and the supplement shows the final ones. The accountant should confirm this with DEC-05.

**EP-020-V03 · MAJOR · FIXED** – `V202612111100__settlement_create_statement_tables.sql:48-49` has two constraints. Correction: both are replaced by versions with `supplement_no`.

**EP-020-V04 · MAJOR · FIXED** – `VersionDiff.java:104-106` puts lines into a map by `orderId`, so one of two lines would be lost; `StatementStore.java:232` fails with two rows. The index of open discrepancies is per order and period and can stay. Correction: compare by order and supplement number; `findLineByOrder` reads the main line. After a supplement the discrepancy becomes `RESOLVED` with a reference to the new line.

**EP-020-V05 · MINOR · CLOSED** – P03 is blocked and no version runs in production, so no old version can meet a supplement. Correction: if the task is released before the first production release, one migration is enough; otherwise two steps as written.

**EP-020-V06 · MINOR · CLOSED** – Files needed by the tasks were not named. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- DEC-05 is provisional.

## Decision after round 1 · 2026-12-25

The owner agreed with the proposals of V01 and V02. They are written into T01 and both findings are FIXED. The result stays NEEDS_REVISION until a new round has checked them. One detail came up while writing: weight, volume, packages and pallets belong to the order. The plan now assumes that they stand only on the main line; the accountant confirms this together with DEC-05.
