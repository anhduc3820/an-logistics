# EP-013 - Implementation report

## Batch 1 · 2026-12-25 · T01, T02, T03 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| T01 | Tests only: `SettlementCloseReopenIT` (two `BR24_T07_*`), new `execution/DuplicateBatchRaceIT` (T-08) | `SettlementCloseReopenIT,DuplicateBatchRaceIT`: Tests run: 4, Failures: 0, Errors: 0. On a copy without the locks and the key: 7 run, 1 failure, 4 errors, as intended |
| T02 | New `BillableFactsRecorder`; `TripDistanceListener`, `CorrectionAppliedListener`, `BillableFactStore`; tests `BillableFactsRecorderTest`, `BillableFactsRaceIT` (new), `CorrectionAppliedListenerTest` | Unit and architecture: Tests run: 50, Failures: 0. `BillableFactsRaceIT,CorrectionIT`: Tests run: 5, Failures: 0 |
| T03 | Migration `V202612251000__settlement_create_period_discrepancies.sql`; new `DiscrepancyStatus`, `PeriodDiscrepancyStore`, `PeriodDiscrepancyRecorder`; `VersionDiff`, `SettlementLineMaterializer`, four listeners, `ApproveReopenUseCase`; tests `LateChangesTest`, `RedeliveryAfterClosingIT` (new), `SettlementCloseReopenIT`, `StatementListenersTest`; tabs 2 and 3, Đ-68, Đ-43 item 4 | `LateChangesTest` before: 12 run, 8 failures. After: 12 run, 0 failures. `SettlementCloseReopenIT,StatementLineIT`: 6 run, 0 failures. `RedeliveryAfterClosingIT,GoodsNotReadyIT,BillableFactsRaceIT`: 6 run, 0 failures |

Deviations from the plan:

- T01: `T-08` is in its own class, because it holds a row lock from outside the driver batch.
- T02: the unit tests were written after the code. The run on the changed copy shows that the integration tests fail without the lock.
- T03: storage and rules of a discrepancy are in two new classes, `PeriodDiscrepancyStore` and `PeriodDiscrepancyRecorder`, not in `StatementStore`.
- T03: TC-401-I2 is in `execution/RedeliveryAfterClosingIT`, because the helpers for trips are there.
- T03: the fields that `VersionDiff` compares now also appear in the comparison of two closed versions. The recipient name is recorded only as "changed", without its value.

Open issues: none.

Next task: EP-013-T04

## Batch 2 · 2026-12-25 · T04 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| T04, backend | New `PeriodDiscrepancyDetected`, `ListDiscrepanciesUseCase`, `IgnoreDiscrepancyUseCase`; `SettlementController`, `SettlementViews`, `SettlementPeriodPolicy`, `ApproveReopenUseCase`, `SettlementNotificationListener`; `api/openapi.yaml`; tabs 4 and 7, Đ-68; tests `PeriodDiscrepancyIT`, `SettlementNotificationListenerTest`, `LateChangeScenario` (new), `SettlementPeriodDomainTest`, `EndpointPermissionIT` | `PeriodDiscrepancyIT,SettlementCloseReopenIT,OpenApiExportIT`: Tests run: 7, Failures: 0. `EndpointPermissionIT,RedeliveryAfterClosingIT`: Tests run: 949, Failures: 0 |
| T04, frontend | New `DiscrepanciesPanel.tsx`, `ChangeList.tsx`; `SettlementPage.tsx`, `PeriodDrawer.tsx`, `ReopenRequestsPanel.tsx`, `VersionsPanel.tsx`, both `vi.ts`, `packages/domain` (`DISCREPANCY_STATUS`), generated client; tests `settlement.test.tsx`, `e2e/settlement.spec.ts` | `vitest run src/features/settlement`: Tests 8 passed (8). Playwright: `CI_PENDING` |

Suites at the end: `./mvnw -o verify -DskipITs`: Tests run: 1165, Failures: 0, Errors: 0. `pnpm verify`: exit 0; admin 129, driver 293, other packages 17 passed. One lint warning, in `liveStream.ts`, which this work does not touch.

Related integration tests in WSL on real PostGIS and Redis: settlement, notification, reporting and `CorrectionIT` 55 run, `execution` 69 run, 0 failures. The generated `openapi.yaml` equals the one in the repository. The other `*IT` were not run here: `CI_PENDING`.

Deviations from the plan:

- The tests of T04 were written after the code or together with it, and not seen failing first.
- The audit entry `PERIOD_DISCREPANCY_IGNORED` belongs to the entity `SettlementPeriod`, so that `audit.read.settlement` shows it.
- Helpers for late changes moved from `SettlementCloseReopenIT` to the base class `LateChangeScenario`; no assertion was removed.
- `VersionsPanel` uses the same `ChangeList` as the new tab, so values are formatted there too, not only field names.

Open issues:

- TC-402-E1 (Playwright) is type-checked but has never run; the first run is in the PR.

Next task: none; `/review-plan EP-013`

## Batch 3 · 2026-12-25 · corrections of review round 1 (R01 to R04) · not committed

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R01 | `VersionDiff` (`LateChanges` with a checksum of the rebuilt line; trip, result, pallets and number of proofs in the summary of a stop), `Checksum`, `PeriodDiscrepancyRecorder`, `PeriodDiscrepancyStore`, migration (`line_checksum`); tab 3, Đ-68; tests `LateChangesTest`, `PeriodDiscrepancyRecorderTest` (new) | `LateChangesTest` before: 15 run, 2 failures. After: 15 run, 0 failures; `PeriodDiscrepancyRecorderTest` 2 run, 0 failures |
| R02, R03 | `ChangeList.tsx`, `settlement/vi.ts`, `useOrderCatalogs.ts` (`useReasonLabel`), `packages/domain` (`FACT_FLAG`); `settlement.test.tsx` | Before: 2 failed, 7 passed. After: Tests 9 passed (9) |
| R04 | `docs/huong-dan/ke-toan.md` | - |

Suites: `./mvnw -o verify -DskipITs`: Tests run: 1170, Failures: 0, Errors: 0. `pnpm verify`: the first run stopped at a type error in the new test; after the correction exit 0, admin 130 and driver 293 passed. Integration tests: settlement, reporting, `CorrectionIT` and `OpenApiExportIT` 51 run; `RedeliveryAfterClosingIT`, `BillableFactsRaceIT` and `EndpointPermissionIT` 952 run; 0 failures. `api/openapi.yaml` did not change.

Deviations from the plan:

- `period_discrepancies` has the column `line_checksum`, which section 5 of the plan does not list. It is the correction that the review proposed and the user ordered (2026-12-25). The migration is not committed yet, so it was edited in place. The column is not in the API.
- `PeriodDiscrepancyRecorderTest` was written together with the correction and not seen failing first.
- `BR24_proofAddedToAStop...` became `BR24_proofReplacedAtAStop...`: a different number of proofs is now shown with its values, so only a replaced proof has equal descriptions.

Open issues: R05 (INFO) stays as it is.

Next task: none; `/review-plan EP-013`

## Batch 4 · 2026-12-25 · correction of review round 2 (R06) · not committed

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R06 | `VersionDiff` (`withoutNames`: names of places and vehicle types are left out of the checksum; IDs of points and trips stay in it), Đ-68 point 4; test in `LateChangesTest` | `LateChangesTest` before: 16 run, 1 failure. After: 16 run, 0 failures |

Suites: `PeriodDiscrepancyIT,SettlementCloseReopenIT` 6 run and `RedeliveryAfterClosingIT,StatementLineIT` 3 run, 0 failures. `./mvnw -o verify -DskipITs`: the first run, at the same time as the integration tests, had 1 failure in `VietmapGeocodingProviderTest` (timeout of 500 ms, code not touched here); run alone: Tests run: 1171, Failures: 0.

Deviations from the plan: none. API, migration and web are unchanged by this correction.

Open issues: an open row keeps the name that was valid when it was recorded, until another change of the order updates it.

Next task: none; `/review-plan EP-013`
