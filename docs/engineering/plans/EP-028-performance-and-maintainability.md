# EP-028 - Performance and maintainability after measurement

## Metadata

- ID: EP-028
- Status: IN_PROGRESS
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-603, ENG-604, ENG-605, ENG-607)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 89600a4881b1
- Implementation: IN_PROGRESS
- Review: NOT_REVIEWED

## 1. Objective

Improve speed and structure only where a measurement or a coming change shows the need.

Out of scope: rewriting of modules that work.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Verify photos before opening the transaction | [ENG-603](../../improvement-plan/03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction): IMP-027, AUD-17, TD-08 |
| BRQ2 | Split the largest backend classes | [ENG-604](../../improvement-plan/03-engineering-backlog.md#eng-604--split-the-largest-backend-classes): IMP-034, AUD-25, TD-01 |
| BRQ3 | Split the largest admin pages | [ENG-605](../../improvement-plan/03-engineering-backlog.md#eng-605--split-the-largest-admin-pages): IMP-034, AUD-25, TD-02 |
| BRQ4 | Measure the first load and split routes if needed | [ENG-607](../../improvement-plan/03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed): IMP-036, AUD-27, TD-17 |

## 3. Existing Implementation

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `ProofObjectVerifier.verify` calls `headObject` and `getObject` inside the transaction of the event. | ENG-603; `ProofObjectVerifier.java:40`, `:51` | VERIFIED |
| One class holds trips, stops, tasks, assignments and overlap queries. | ENG-604; `TripStore.java` 1,324 lines, `OrderStore.java` 881 | VERIFIED |
| Table, dialogs and forms are in one file. | ENG-605; `VehiclesPage.tsx` 777 lines, `DriversPage.tsx` 704 | VERIFIED |
| `frontend/apps/admin/src/router.tsx:1-34` imports every page directly. | ENG-607; only `ReportChart` is loaded on demand | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Each photo is downloaded from S3 while a database connection is held. |
| BRQ2 | `TripStore` has over 1,200 lines, which makes reviews slow and errors likely. |
| BRQ3 | `VehiclesPage.tsx` and `DriversPage.tsx` have over 700 lines each. |
| BRQ4 | All admin pages are in the first load; the size is not known. |

## 5. Proposed Solution

Decide with the numbers of the load test and of the build. Split large files without changing behaviour.

- **Needs these plans first:** EP-003 (EP-003-T03, EP-003-T05, EP-003-T06); EP-006 (EP-006-T02, EP-006-T03); EP-009 (EP-009-T04)
- **Why these tasks belong together:** All depend on measured need, and none changes a business rule.

## 6. Technical Design

### Architecture

- **EP-028-T01:** execution
- **EP-028-T02:** dispatch, order
- **EP-028-T03:** admin
- **EP-028-T04:** admin, CI

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-028-T01:** Same reason codes for refused proofs.
- **EP-028-T03:** Same interface.
- **EP-028-T04:** Same pages.

### Transactions, concurrency and failure

- **EP-028-T01:** Object deleted between check and commit: the same small window as today. A duplicate event must not download photos again.
- **EP-028-T02:** Conflicts with open branches: agree on the moment.
- **EP-028-T03:** State shared between table and dialog.
- **EP-028-T04:** A page file is missing after a deployment while the tab is open: reload once.

### Security

- **EP-028-T01:** Keys of other companies are refused before any storage call.

## 7. Implementation Tasks

### EP-028-T01 · Verify photos before opening the transaction

- Status: PENDING
- Source: [ENG-603](../../improvement-plan/03-engineering-backlog.md#eng-603--verify-photos-before-opening-the-transaction) · Execution · size M · gate G4
- Priority: P2
- Depends on: EP-003-T03, EP-009-T04, EP-003-T05
- Files: `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/ProofCollector.java`, `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ProofObjectVerifier.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/DriverEventContext.java`, `backend/src/main/java/vn/anlogistics/tms/execution/application/BackfillEventsUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/execution/TaskCompletedIT.java`
- Description: Each photo is downloaded from S3 while a database connection is held.
- Implementation: Before the transaction of an event, verify the keys from its payload and pass the results through `DriverEventContext`. The handler uses the result and calls no storage. Do this only if the report of ENG-601 shows waiting connections; otherwise close it as `NOT_NEEDED`, with the numbers.
- Tests: TC-603-U1, TC-603-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-028-T01-AC1: No storage request happens while a connection is held in the driver event path

### EP-028-T02 · Split the largest backend classes

- Status: REVIEW_REQUIRED
- Source: [ENG-604](../../improvement-plan/03-engineering-backlog.md#eng-604--split-the-largest-backend-classes) · Dispatch, order · size M · gate G4
- Priority: P3
- Depends on: EP-006-T02, EP-006-T03
- Files: `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java`, `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java`
- Description: `TripStore` has over 1,200 lines, which makes reviews slow and errors likely.
- Implementation: Move code only, one table group per PR: stops and tasks, assignments, then `OrderStore`. Do it just before the next change in the same place, never as a large project. Next changes in `TripStore`: EP-015-T03 and EP-026-T01 (corrected: EP-028-V04).
- Tests: TC-604-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-028-T02-AC1: The diff contains moved code and new constructors only
  - [ ] EP-028-T02-AC2: Each new class has one stated purpose

### EP-028-T03 · Split the largest admin pages

- Status: REVIEW_REQUIRED
- Source: [ENG-605](../../improvement-plan/03-engineering-backlog.md#eng-605--split-the-largest-admin-pages) · Fleet, admin · size M · gate G4
- Priority: P3
- Depends on: EP-003-T06
- Files: `frontend/apps/admin/src/features/fleet/VehiclesPage.tsx`, `frontend/apps/admin/src/features/fleet/DriversPage.tsx`, `frontend/apps/admin/vite.config.ts`
- Description: `VehiclesPage.tsx` and `DriversPage.tsx` have over 700 lines each.
- Implementation: Move dialogs into their own files, one page per PR, just before the next change there. New files join the coverage list (corrected: EP-028-V03). Next change in `DriversPage.tsx`: EP-018-T03 (corrected: EP-028-V04).
- Tests: TC-605-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-028-T03-AC1: No page file has more than 400 lines after its PR

### EP-028-T04 · Measure the first load and split routes if needed

- Status: REVIEW_REQUIRED
- Source: [ENG-607](../../improvement-plan/03-engineering-backlog.md#eng-607--measure-the-first-load-and-split-routes-if-needed) · Frontend · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `frontend/apps/admin/src/router.tsx`, `frontend/apps/admin/vite.config.ts`, `.github/workflows/pr.yml`
- Description: All admin pages are in the first load; the size is not known.
- Implementation: Print the compressed size of the first load for both apps in CI. If the admin app is above the limit chosen by the owner, load map, reports and settlement on demand.
- Tests: TC-607-U1, TC-607-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-028-T04-AC1: The size is printed in every PR that changes the frontend

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-603-U1` No storage call inside the transaction (test double that checks `TransactionSynchronizationManager`) | unit | EP-028-T01 | here |
| `TC-603-I1` Existing proof tests stay unchanged | integration | EP-028-T01 | CI |
| `TC-604-I1` All existing tests stay unchanged and pass | integration | EP-028-T02 | CI |
| `TC-605-U1` Existing tests unchanged; one component test per moved dialog | unit | EP-028-T03 | here |
| `TC-607-U1` Loading state and reload on a missing file | unit | EP-028-T04 | here |
| `TC-607-E1` Existing flows pass unchanged | e2e or manual | EP-028-T04 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| EP-028-T01: Only if the load test shows waiting connections. Otherwise closed as NOT_NEEDED | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |
| EP-028-T04: The second half depends on a size limit that the owner has not set | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |

## 10. Implementation Progress

- Branch: `refactor/EP-028-first-load-and-stores`, on top of `feat/EP-021-map-pin` (the first batch was merged with PR 129)
- Changed files: see the report
- Blockers: T01 waits for the load test (EP-009-T04)
- Next action: CI of the PR. After EP-009-T04 decide on EP-028-T01: do it only if the report shows waiting connections, otherwise close it as NOT_NEEDED with the numbers. Then `/review-plan EP-028`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-028-T04 | `node infra/ci/first-load-size.mjs` after `pnpm -r build` | PASS | admin 843 KB, driver 145 KB, gzip, 2 files each |
| 2026-12-26 | EP-028-T04 | PR CI: step that prints the size (AC1) | CI_PENDING | the PR of this branch |
| 2026-12-26 | EP-028-T03 | `npx vitest run src/features/fleet` before the split | PASS | 13 tests, 10 of them new in `fleetDialogs.test.tsx`, on the old pages |
| 2026-12-26 | EP-028-T03 | `pnpm verify` | PASS | after the split, `fleetDialogs.test.tsx` unchanged: admin 157, driver 295 (TC-605-U1) |
| 2026-12-26 | EP-028-T02 | `./mvnw verify -DskipITs` | PASS | 1234 tests, 0 failures |
| 2026-12-26 | EP-028-T02 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | 34 tests: `PlanningRaceIT` 10, `TripDispatchIT` 6, `TripTransferIT` 6, `DispatchBoardIT` 6, `TripAlertsIT` 5, `OpenApiExportIT` 1 |
| 2026-12-26 | EP-028-T02 | PR CI: full `./mvnw -B verify`, Playwright (TC-604-I1) | CI_PENDING | the PR of this branch |
| 2026-12-26 | EP-028-T04 | PR CI: step that prints the size (AC1) | PASS | [PR 129](https://github.com/anhduc3820/an-logistics/pull/129), all checks |
| 2026-12-26 | EP-028-T02 | PR CI: full `./mvnw -B verify`, Playwright (TC-604-I1) | PASS | [PR 129](https://github.com/anhduc3820/an-logistics/pull/129), first group |
| 2026-12-26 | EP-028-T04 | `node infra/ci/first-load-size.mjs` | PASS | admin 516 KB (limit 600), driver 145 KB; the script ends with 1 when the limit is lower than the size |
| 2026-12-26 | EP-028-T04 | `pnpm verify` | PASS | admin 166, driver 295; `lazyPages.test.tsx` 2 (TC-607-U1) |
| 2026-12-26 | EP-028-T04 | Built admin app in Edge, API answers simulated | PASS | map, settlement, reports and shift hours open; a missing page file reloads once, then shows the message with a reload button |
| 2026-12-26 | EP-028-T04 | PR CI: Playwright, existing flows (TC-607-E1) | CI_PENDING | the PR of this branch |
| 2026-12-26 | EP-028-T02 | `./mvnw verify -DskipITs`, groups two and three | PASS | 1234 tests, 0 failures |
| 2026-12-26 | EP-028-T02 | all `*IT` in WSL (Failsafe, real PostGIS and Redis), both halves of `pr.yml` | PASS | 178 + 1164 tests, 0 failures; `api/openapi.yaml` unchanged |
| 2026-12-26 | EP-028-T02 | PR CI: full `./mvnw -B verify`, groups two and three (TC-604-I1) | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-028-V01 | MAJOR | OPEN | T01 waits for the load test on staging (EP-009-T04). Condition: not started before |
| EP-028-V02 | MAJOR | FIXED | T04: the size limit is missing. Measured today: about 845 KB (admin) and 146 KB (driver) compressed. Condition: owner sets the limit before the second half . Owner, 2026-12-26: 600 KB for the admin app |
| EP-028-V03 | MINOR | CLOSED | T03: `vite.config.ts` lists the page files for coverage and must follow the move |
| EP-028-V04 | MINOR | CLOSED | T02 and T03 are meant for the moment before the next change of the same place; order written down |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
