# EP-028 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

T02, T03 and the first half of T04 can start. T01 needs numbers from staging.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as the source | Backlog |
| 2 Existing implementation | True; sizes measured | Section 3 of the plan |
| 3 Reuse | `lazy` is already used once | `ReportsPage.tsx:14` |
| 4 Feasibility, architecture | Classes stay in the same package | `dispatch/infrastructure` |
| 5 Database | None | - |
| 6 API | None | - |
| 7 Security | Not affected in T02 to T04 | - |
| 8 Transactions, concurrency | Code is moved only; `MANDATORY` and lock order stay | T02-AC1 |
| 9 Tests | Existing tests stay unchanged | Section 8 |
| 10 Criteria | Observable; T03-AC1 is a line count | Section 7 |
| 11 Tasks | Independent; T01 waits (V01) | Section 7 |

### Findings

**EP-028-V01 · MAJOR · OPEN** – The task may turn out as not needed; only the numbers decide.

**EP-028-V02 · MAJOR · OPEN** – Compressed with gzip from the local build of 2026-12-25: `index-*.js` of the admin app 845,493 bytes, of the driver app 145,598 bytes, JavaScript only. Charts are already loaded on demand (`ReportsPage.tsx:14`). The first half, printing the size in CI, needs no limit. Proposed limit for the admin app: 500 KB. Condition: the owner decides before routes are split.

**EP-028-V03 · MINOR · CLOSED** – Dialogs that move out of `DriversPage.tsx` and `VehiclesPage.tsx` would leave the coverage measurement. Config added to the files.

**EP-028-V04 · MINOR · CLOSED** – Changes planned in the same files: `TripStore` in EP-015-T03 and EP-026-T01, `DriversPage` in EP-018-T03. The source wants the split just before such a change, one part per PR. Written into the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- The sizes come from an existing local build, not from CI.
- T01 was not checked in depth.
