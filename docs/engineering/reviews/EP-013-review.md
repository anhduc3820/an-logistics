# EP-013 - Review

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · uncommitted work on `feat/ENG-107-late-changes-after-closing`, base 2fae69a

The review ran in the same session as the implementation, so the reviewer knew the reasoning of the author. No PR exists yet, so there are no CI results.

Subject: the backend, frontend, `api/openapi.yaml` and documents named in [EP-013-implementation.md](../reports/EP-013-implementation.md). Not part of it, changes of others in the working tree: plans EP-008 and EP-009, `EP-008-review.md`, `EP-009-verification.md`, `docs/improvement-plan/03` and `05`.

### Result by requirement

| Requirement | Result | Evidence |
| --- | --- | --- |
| BRQ1 | Met | Both orders of `T-07` and `T-08` hold a real lock until the other side waits (`SettlementCloseReopenIT`, `DuplicateBatchRaceIT`). The log of the run on a copy without the locks shows the intended failures |
| BRQ2 | Met | Lock before the first read (`BillableFactsRecorder.java`, `record`); the revision is calculated only there. The calculation equals the two old listeners |
| BRQ3 | Met, with R01 | The closed line is not written; a difference becomes one open row (partial unique index). All writers take the company lock |
| BRQ4 | Met in code; the web flow is unproven | List, ignore, resolve and notification: `PeriodDiscrepancyIT`, `SettlementNotificationListenerTest`, permission matrix. TC-402-E1 has never run |

Also checked without a finding: module boundaries and markers (architecture tests), migration is additive and the old version runs on it, every query filters by `company_id`, the recipient name is neither stored nor sent, the API change is additive, no assertion was removed when the helpers moved to `LateChangeScenario`.

### Findings

**EP-013-R01 · MINOR · OPEN** – Two different late changes can look equal.

- Place: `VersionDiff.java:353` (`checkList`), `VersionDiff.java:145` (`recipientName`), `PeriodDiscrepancyRecorder.java` (both `changes().equals(changes)`).
- Description: the summary of a stop leaves out pallets, proofs, result and trip. If only these differ, the change is stored as "changed" without a value. The recorder compares these stored changes, not the lines.
- Reproduce: call `lateChanges` for a closed stop with 0 returned pallets against 3 and against 5. Both give `stops, null, null`, and they are equal (run in this review). The same holds for two different recipient names.
- Business impact: after "ignore" for the first change, the second is not shown, against T03-AC1. The accountant also cannot see that pallets changed, which is a column of the statement.
- Technical impact: an open row keeps its `version`, so `VERSION_CONFLICT` does not protect the accountant who saw the older change.
- Why MINOR: `StopTaskCompleted` is published once per task (`DriverStopActions.java:549`, `ReturnCargo.java:310`), and a correction of a closed trip is refused. No present flow was found that changes the same stop twice after closing.
- Correction: add pallets, result and number of proofs to the summary of a stop, and store a hash of the rebuilt line (or of the hidden values) that the recorder compares as well.

**EP-013-R02 · MINOR · OPEN** – Volume is rounded to two decimals.

- Place: `ChangeList.tsx`, `valueText`, `formatNumber(Number(value))`; the column is `numeric(12,3)`.
- Reproduce: a volume that changes from 1.231 to 1.234 is shown as `1,23 → 1,23` (run in this review).
- Business impact: the accountant sees a change without a difference. This also affects the comparison of versions, which showed the full value before.
- Technical impact: none on stored data.
- Correction: three decimals for `volumeM3`, as `formatVolumeM3` does, with a test.

**EP-013-R03 · MINOR · OPEN** – Raw codes on the screen.

- Place: `ChangeList.tsx`, cases `stops` and `default`.
- Reproduce: a late change of a stop shows `người bốc dỡ WAREHOUSE`; `factFlags` shows `odometer_from_device`; `cancelReasonCode` shows the code of the reason.
- Business impact: hard to read for the accountant. `CLAUDE.md` asks for labels from `packages/domain`.
- Technical impact: none.
- Correction: use `HANDLED_BY` for the handler, and labels for fact flags and cancel reasons.

**EP-013-R04 · MINOR · OPEN** – The guide for the accountant does not mention discrepancies.

- Place: `docs/huong-dan/ke-toan.md`, section "Chốt kỳ".
- Scenario: the accountant sees the number on the tab "Sai lệch sau chốt" and finds nothing about "Bỏ qua". It is not obvious that an ignored change still comes back when the period is reopened (Đ-68, point 5).
- Business impact: "ignore" can be understood as a final refusal.
- Technical impact: none.
- Correction: a short paragraph with both ways to resolve, and this effect.

**EP-013-R05 · INFO · OPEN** – The list looks up the customer name once per row (`SettlementViews.toDiscrepancyView`), at most 50 rows from the web, every 30 seconds while the page is open. With 7 trucks and few open rows this is not a problem.

### Findings of the verification

V13 is confirmed by `DR09_twoRedeliveredPointsAtOneStopDoNotBlockTheFacts`, V14 by `BR24_renamedPlaceAndVehicleTypeAreNotLateChanges`. Both are closed.

### Conditions

- CI is green, including `e2e/settlement.spec.ts` (TC-402-E1).
- R01 to R04 are corrected, or the project owner accepts them.

### Not reviewed

- TC-402-E1 in a browser; the screens were read as code and through component tests only.
- Integration tests outside settlement, notification, reporting, execution, `CorrectionIT`, permissions and OpenAPI export.
- Behaviour with a large number of discrepancies.

## Round 2 · 2026-12-25 · APPROVED_WITH_CONDITIONS · uncommitted work on `feat/ENG-107-late-changes-after-closing`, base 2fae69a

Subject: the corrections of R01 to R04 (batch 3 of the [implementation report](../reports/EP-013-implementation.md)), and the backend and web diff read again as a whole. The review ran in a new session. No PR exists, so there are no CI results.

Not part of it, changes of others in the working tree: plans EP-008 and EP-009, `EP-008-review.md`, `EP-009-verification.md`, `docs/improvement-plan/03` and `05`. Files outside the lists of the tasks: `useOrderCatalogs.ts`, `Checksum.java`, `docs/huong-dan/ke-toan.md`. All three come from the corrections of round 1, so this is not a finding.

### Findings of round 1

| Finding | State | Evidence |
| --- | --- | --- |
| R01 | CLOSED | The recorder compares the checksum of the rebuilt line, for the open and for the ignored row (`PeriodDiscrepancyRecorder.java:48`, `:55`). The summary of a stop names trip, result, pallets and number of proofs (`VersionDiff.java:351`). `LateChangesTest` and `PeriodDiscrepancyRecorderTest` cover two different hidden values |
| R02 | CLOSED | Three decimals (`ChangeList.tsx:55`); test with 1.231 and 1.234 |
| R03 | CLOSED | Labels for handler, fact flags and cancel reason. The three codes of `BillableFactsCalculator.java:21-23` are in `FACT_FLAG`. `GET /reason-codes` is open to every logged-in user and also returns archived reasons |
| R04 | CLOSED | `docs/huong-dan/ke-toan.md`, "Thay đổi đến sau khi chốt": both ways to resolve, and that an ignored change comes back on reopening |
| R05 | OPEN (INFO) | Unchanged, no action needed |

The checksum is not in the API. It covers the recipient name only as part of the whole line.

EP-013-T03-AC1 is confirmed: every listener passes its event to the one place that compares, the early return is gone, and different hidden values are now told apart.

### New finding

**EP-013-R06 · MINOR · OPEN** – An ignored redelivery comes back when its place or vehicle type is renamed.

- Place: `VersionDiff.java:177-201` (`withNamesOf`). The old name is taken only for a point or trip that the closed line already holds. A redelivery adds a new point and a new trip, so their names come from `masterdata` on every comparison and are part of the summary and of `lineChecksum`.
- Reproduce: `lateChanges` for a closed line against the same line with one more stop and trip. Two calls with equal names give the same checksum; a new `placeName` of the added stop, or a new `vehicleTypeName` of the added trip, gives another one (run in this review with a temporary program outside the repository). In the application: close, finish the redelivery, ignore the row, rename the place, then let the office receive the paperwork. `PaperworkStatusChanged` starts a new comparison and a second row opens.
- Business impact: the accountant decides again about a change already ignored. If the row is still open, its `version` rises and "ignore" answers `VERSION_CONFLICT` once. Nothing is lost and no closed version changes. Rare, because it needs a rename in this time. It differs from Đ-68 point 3 (a rename is not a discrepancy).
- Technical impact: none on stored statement data. The behaviour is older than the correction of R01; round 1 did not see it.
- Correction: leave `placeName` and `vehicleTypeName` of points and trips that the closed line does not hold out of the checksum, and add this case to `LateChangesTest`. Or the project owner accepts it.

### Tests

The logs of the last full runs are newer than the last change of the code they cover: unit 1170, integration 51 and 952, `pnpm verify` with admin 130 and driver 293, 0 failures. The generated `openapi.yaml` equals the one in the repository. Run again in this review: 24 unit tests and 9 component tests, all passed.

### Conditions

- CI is green, including `e2e/settlement.spec.ts` (TC-402-E1).
- R06 is corrected, or the project owner accepts it.

### Not reviewed or not proven

- TC-402-E1 has never run. EP-013-T04-AC1 stays open until then: the reload every 30 seconds is confirmed in the code only (`DiscrepanciesPanel.tsx:21`), and it works only while the settlement page is open.
- The complete `*IT` suite in one run.
- "Specification matches the code" in section 13 of the plan stays open because of R06.

## Round 3 · 2026-12-25 · APPROVED · commit 78fd665, PR https://github.com/anhduc3820/an-logistics/pull/120

Subject: the correction of R06 (batch 4 of the implementation report) and the CI results. The review ran in the session that made the correction, so it is not independent for R06. Changes of others in the working tree are the same as in round 2; none of them is in the PR. No application code changed after 78fd665.

### Findings

| Finding | State | Evidence |
| --- | --- | --- |
| R06 | CLOSED | The checksum is calculated without names of places and vehicle types (`VersionDiff.java`, `withoutNames`); the IDs of points and trips stay in it, so a redelivery on another trip is still a new change. `BR24_checksumIgnoresRenamedPlaceAndVehicleTypeOfARedelivery` failed before the correction and passes now. Đ-68 point 4 describes it |
| R05 | OPEN (INFO) | Unchanged, no action needed |

No new finding.

### CI, [run 51805822654](https://github.com/anhduc3820/an-logistics/actions/runs/51805822654)

| Job | Result |
| --- | --- |
| backend (a), (b) | 1171 unit tests, 168 and 1127 integration tests, 0 failures; coverage of `domain/` met; `openapi.yaml` equals the repository; oasdiff passed |
| frontend | admin 130, driver 293, other packages 17 passed |
| e2e | 23 passed without a retry, including TC-402-E1 |
| security, containers | Passed |
| terraform, postgres-image | Skipped: nothing in their area changed |

The logs show that the new test classes ran, not only that the jobs are green.

EP-013-T04-AC1 is confirmed: in TC-402-E1 the accountant sees the late redelivery in the browser within seconds. The page is opened after the change there, so the reload every 30 seconds itself is confirmed by code only (`DiscrepanciesPanel.tsx:21`).

### Not reviewed

- Behaviour with a large number of discrepancies.
- A trial by the accountant on staging; no staging exists yet.
