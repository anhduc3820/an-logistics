---
paths:
  - "docs/engineering/**"
---

# Engineering workflow rules

Shared by `/import-plan`, `/init-plan`, `/verify-plan`, `/impl-plan`, `/review-plan` and `/workflow-status`. `CLAUDE.md` and the specification in `docs/` win over this file. If they name a skill, agent or file that no longer exists, say so once and go on without it.

## 1. Files and IDs

| What | Where / form |
| --- | --- |
| Plan, the single source of truth | `docs/engineering/plans/EP-NNN-<slug>.md` |
| Verification report | `docs/engineering/reports/EP-NNN-verification.md` |
| Implementation report | `docs/engineering/reports/EP-NNN-implementation.md` |
| Review report | `docs/engineering/reviews/EP-NNN-review.md` |
| Template | `docs/engineering/templates/plan.md` |
| Checker, called "the checker" below | `node .claude/scripts/engineering-plan.mjs` |
| Import of a backlog | `docs/engineering/migration/source-mapping.md`, `migration-report.md`, `grouping.json` |
| Task / criterion | `EP-NNN-T01` / `EP-NNN-T01-AC1` |
| Finding of verification / of review | `EP-NNN-V01` / `EP-NNN-R01` |

- One plan per coherent piece of work. One report of each kind per plan: a later round adds a dated section, it does not create a new file.
- IDs never change and are never reused. A task that is no longer wanted stays, with the line `- Dropped: <reason, who agreed>`.
- An imported task has the line `- Source: <original ID>`. Never change the original ID, priority or gate. The mapping says which plan holds an original task; the source document keeps its text and gets no progress notes before acceptance.
- `Depends on` may name a task of another plan (`EP-002-T03`). It counts as done when that plan says so.
- Status and progress live only in the plan. Reports hold evidence and detail, and never a second task list.
- A file argument may be a path, a file name or just `EP-NNN`. No match, or several: list the candidates and stop.
- Write plans and reports in English with the terms of the glossary (`docs/02-nghiep-vu.md`). Keep headings, field names and status words exactly as in the template, because the checker reads them. Reply to the user in the user's language.

## 2. Plan states

```
DRAFT -> VERIFIED -> IN_PROGRESS -> IMPLEMENTED -> REVIEWED -> ACCEPTED
```

| From | To | Who | Condition |
| --- | --- | --- | --- |
| – | DRAFT | `/init-plan`, `/import-plan` | Plan written. An import is never VERIFIED, whatever the source says |
| DRAFT, NEEDS_REVISION | VERIFIED | `/verify-plan` | Result APPROVED or APPROVED_WITH_CONDITIONS |
| DRAFT, NEEDS_REVISION | NEEDS_REVISION / REJECTED | `/verify-plan` | Result of the same name |
| VERIFIED, REVIEWED | IN_PROGRESS | `/impl-plan` | `check --for impl` passes and work starts |
| IN_PROGRESS | IMPLEMENTED | `/impl-plan` | Every task is REVIEW_REQUIRED or ACCEPTED |
| IMPLEMENTED, REVIEWED | REVIEWED | `/review-plan` | APPROVED or APPROVED_WITH_CONDITIONS; again when CI results arrive |
| IMPLEMENTED, REVIEWED | IN_PROGRESS | `/review-plan` | CHANGES_REQUIRED |
| IMPLEMENTED, REVIEWED | NEEDS_REVISION / REJECTED | `/review-plan` | The design itself is wrong / the work is refused |
| REVIEWED | ACCEPTED | User says so in chat | `check --for accept` passes |
| any open state | BLOCKED | any command | Reason and previous state written to "Next action" |
| BLOCKED | previous state | any command | The blocker is resolved, with evidence |
| any after DRAFT | NEEDS_REVISION | any command | Requirement, design or task scope changed |

DRAFT, NEEDS_REVISION, BLOCKED and REJECTED plans are never implemented. REJECTED and ACCEPTED are final: further work gets a new plan.

**Fixed design.** `/verify-plan` stores a hash of sections 1–6 and 8 and of the task definitions. Later edits of those parts make the checker fail. Never repair this by writing a new hash: set NEEDS_REVISION and verify again. Progress, evidence, findings and task status may change freely.

## 3. Task states

```
PENDING -> READY -> IN_PROGRESS -> IMPLEMENTED -> TESTING -> REVIEW_REQUIRED -> ACCEPTED
```

- `READY`: all dependencies are REVIEW_REQUIRED or ACCEPTED.
- `IMPLEMENTED`: code and tests written. `TESTING`: tests are running, or something other than CI is awaited.
- `REVIEW_REQUIRED`: the tests that can run here passed; the rest are recorded as `CI_PENDING`.
- `FAILED`: a test fails and the cause is not solved. `BLOCKED`: an answer or outside event is missing. Both return to `IN_PROGRESS`; a task that was blocked before it started returns to `PENDING`.
- A task that waits for an open decision may be `BLOCKED` in a DRAFT. It does not stop the other tasks, but the plan is IMPLEMENTED only when every task is done or dropped.
- `ACCEPTED`: only `/review-plan` sets it, when every criterion is VERIFIED and no `CI_PENDING` is left.

## 4. Evidence

| Label | Meaning |
| --- | --- |
| VERIFIED | Confirmed by source code (`file:line`) or an executed test |
| OBSERVED | Seen, but not fully checked |
| ASSUMED | Rests on an assumption that is written down |
| NEEDS_VERIFICATION | Not enough evidence |

- Label statements about existing code, and every criterion. Only new evidence raises a label.
- "Passed" needs the command and its result line from this work. Never write it from memory or expectation.
- Test results in section 11: `PASS`, `FAIL`, `CI_PENDING`. Add rows; do not edit old ones. The last row for the same task and command counts.
- No Docker on this machine: `*IT`, Playwright and Terraform checks run in CI. Record them as `CI_PENDING`, and later add a row with the CI link.
- Unclear business rule: look it up in `docs/`, then ask the user. Do not guess.

## 5. Findings

Severity: `BLOCKER` work cannot go on · `CRITICAL` wrong data, money, safety or security · `MAJOR` a requirement or rule is not met · `MINOR` small defect · `INFO` note.

State: `OPEN`, `FIXED` (corrected, not yet checked again), `CLOSED` (checked), `ACCEPTED_RISK` (the user agreed; write when and why). The register is section 12 of the plan, one line each; details are in the report. A command never closes a finding that it corrected in the same run, except MINOR and INFO.

An open BLOCKER or CRITICAL finding of the verification stops implementation. Open findings of the review are corrected first in the next `/impl-plan` run. An open or fixed-but-unchecked BLOCKER, CRITICAL or MAJOR finding stops acceptance.

## 6. Saving tokens

1. Read these rules once per session, then the plan. Read a report only for a finding or evidence that you need.
2. Use the checker for state, next task and counts. Do not read all plans.
3. Search first, then read the part you need with offset and limit. Do not read whole large files, generated files or lock files.
4. Do not read again what the plan marks as VERIFIED, unless `git diff --stat <base commit> -- <affected files>` shows a change.
5. Run the narrowest test while working, and the full suite once per batch. Quote only result lines and failures, not whole logs.
6. No subagents, unless the user asks for them.
7. Link to the specification or a report instead of copying it.

## 7. Safe work

- Only `/impl-plan` changes application code. The other commands write only below `docs/engineering/`.
- Before a significant change say in a few lines: what, why, which files, which tests. Afterwards: what changed, what passed, what failed, what is open.
- Changes that others left in the working tree stay untouched. Never use `git add -A`, `git stash`, `git restore`, `git clean` or `git reset` on them. If they touch the files of the task, ask.
- Not on `master`: use a branch named as in `CLAUDE.md`. Commit, push and open a PR only when the user asks.
- Never silently: delete unrelated files, change the architecture, go beyond the approved schema or API, change production configuration, weaken or remove a test, or ignore a failure. If one is needed, stop and ask.
- No secrets, phone numbers, coordinates or names of real people in plans and reports.

## 8. Checkpoint

Write a checkpoint after every task, before a long test run, and when context gets short: task states, changed files, test rows, blockers, and in "Next action" one exact instruction that a new session can follow without this conversation. Leave the code compiling, or write down exactly what is unfinished. Update `Updated` in the metadata.
