# EP-014 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

The workflow is needed and fits the modules. Two hidden dependencies on other plans were found; one criterion needs the reading of the owner.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-403 to 407. BR-24 needs the update that T02 and T03 name | `docs/02-nghiep-vu.md:172` |
| 2 Existing implementation | True, except the place of the confirmation (V04) | Section 3 of the plan |
| 3 Reuse | Assignment already has the pattern "409 with a list, then acknowledge"; reused | `ErrorCode.java`, `ProblemDetailsFactory.java` |
| 4 Feasibility, architecture | OK. No new module call; settlement learns by events | `settlement/package-info.java` |
| 5 Database | Additive: one table, three columns. Trips lead to orders through `trip_ids` | `V202612111100__settlement_create_statement_tables.sql` |
| 6 API | Additive; error code added (V06). T03 and T04 go out together | `SettlementController.java:56` |
| 7 Security | Permissions exist; no detail text is stored | `docs/07-bao-mat.md` |
| 8 Transactions, concurrency | Readiness after `lockCompany` is right; endless block corrected (V01) | `ClosePeriodUseCase.java:66` |
| 9 Tests | Cover the rules; out-of-order events are in TC-403 | Section 8 |
| 10 Criteria | T02-AC2 is not reachable for two findings (V02) | Section 7 |
| 11 Tasks | Order T01, T02, then T03 with T04, then T05. T03 waits for EP-022-T02 | Section 7 |

### Findings

**EP-014-V01 · MAJOR · FIXED** – `EventRepublisher` stops after 10 retries (`EventRepublisher.java`, `MAX_RETRIES`); the publication then stays `FAILED`. T02 makes every unfinished settlement publication a blocker and `event_publication` has no `company_id`, so one such row stops the closing of all periods, and only SQL can remove it. Correction: EP-014-T03 depends on EP-022-T02, which has no dependency of its own. Note: EP-022-T02 has gate G3 in the source, EP-014-T03 gate G2; the replay therefore has to come earlier than its gate.

**EP-014-V02 · MAJOR · OPEN** – "Each finding names at least one order that the user can open" is the wording of the source and was not changed. `event_publication` holds only listener, event type and serialised content; the period end is a property of the period. Condition for EP-014-T02: the owner confirms that these two findings show a count or a date without an order, and every other finding names an order.

**EP-014-V03 · MAJOR · FIXED** – `BillableFactsCalculator.java:142` replaces a missing value by `WAREHOUSE`, so settlement never sees a missing loading party. The rule can be written now, but works only after EP-015-T05. Correction: written into T02; the plan cannot be ACCEPTED on this finding before EP-015-T05.

**EP-014-V04 · MINOR · CLOSED** – `PeriodDrawer.tsx:94-105` holds the `Popconfirm`; `PeriodDialogs.tsx` holds reopening and customer confirmation. A clean period takes two clicks today, which is the measure of T04-AC1.

**EP-014-V05 · MINOR · CLOSED** – Below the threshold a correction is applied at once, without `CorrectionRequested`. The table would get rows without a request. Correction: `requested_at` nullable, states `PENDING`, `APPLIED`, `REJECTED`; a final state is never overwritten.

**EP-014-V06 · MINOR · CLOSED** – `WARNINGS_NOT_ACKNOWLEDGED` (409) exists in `ErrorCode.java`; for blockers nothing was named. Correction: new code `PERIOD_NOT_READY` (422) in `ErrorCode` and tab 4.

**EP-014-V07 · MINOR · CLOSED** – Several tasks change an endpoint, a table or a rule, but their Files lists did not name the migration, `api/openapi.yaml`, the generated client or the tab. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- DEC-04 and DEC-05 are provisional; the accountant has not confirmed them.
