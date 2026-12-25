# EP-021 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

T01 is a pure move of code and can start. T02 waits for DEC-21.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-208 and 209 | Backlog |
| 2 Existing implementation | True: 713 lines | `OrderFormPage.tsx` |
| 3 Reuse | Same form fields and schema | `orderForm.ts` |
| 4 Feasibility, architecture | OK | - |
| 5 Database | None | - |
| 6 API | None; body unchanged | T01-AC1 |
| 7 Security | No public tile server; nothing changes in T01 | ADR on maps |
| 8 Transactions, concurrency | Not affected | - |
| 9 Tests | "Move" removed (V02) | Section 8 |
| 10 Criteria | Observable | Section 7 |
| 11 Tasks | T02 follows T01 | Section 7 |

### Findings

**EP-021-V01 · MAJOR · OPEN** – Condition: EP-021-T02 stays BLOCKED until the owner has answered DEC-21.

**EP-021-V02 · MINOR · CLOSED** – `OrderFormPage.tsx` only adds and removes points (line 419); there is no reordering. Correction: the test covers add and remove. A "move" would be new behaviour, against T01-AC1.

**EP-021-V03 · MINOR · CLOSED** – `vite.config.ts` names the files with a coverage threshold. Code that moves out of `OrderFormPage.tsx` would leave the measurement without notice. Correction: config added to the files.

### Not checked

- No build and no test was run: this round reads code and specification only.
- T02 was not checked in depth, because DEC-21 is open.
