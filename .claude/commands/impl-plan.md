---
description: Implement an approved engineering plan task by task, with tests, evidence and checkpoints.
argument-hint: <file.md | EP-NNN> [task or number of tasks]
disable-model-invocation: true
allowed-tools: Bash(node .claude/scripts/engineering-plan.mjs *) Bash(git status *) Bash(git diff *) Bash(git log *) Bash(git rev-parse *)
---

# /impl-plan

Input: $ARGUMENTS (the first word is the plan; an optional rest limits the run, for example `T03` or `2 tasks`)

Read `.claude/rules/engineering-workflow.md` unless it is already in context, then the plan.

## Gate

1. Run `check <plan> --for impl`. If it is not OK, change nothing. Explain what is missing and which command solves it. Do not edit the plan to pass the gate.
2. Status BLOCKED: continue only if the blocker is resolved. Record the evidence, restore the previous status, and run the check again.
3. `git status --short` and the branch. On `master`, create the task branch from the current commit; if that is not possible without touching changes of others, ask. Note changes that are not yours and leave them alone.
4. `git diff --stat <base commit> -- <affected files>`. If affected code changed since the verification, compare it with the plan. If the design no longer fits: NEEDS_REVISION and stop.
5. Resume at "Next action" if the plan is IN_PROGRESS. A task left in IN_PROGRESS, IMPLEMENTED or TESTING comes first: compare its real diff with its description before continuing.

Then set the plan to IN_PROGRESS and `Implementation: IN_PROGRESS`.

## Per task

Order: open findings of the review, then ready tasks by dependency and priority. One task at a time.

1. Read the task, its criteria and conditions from the verification. Confirm that its dependencies are finished. Set `IN_PROGRESS`.
2. Read the code that it touches. Tell the user in a few lines: what, why, files, tests.
3. Write the test first and see it fail for the expected reason. Then make the smallest change that passes. Follow `CLAUDE.md` and the style around the code.
4. Set `IMPLEMENTED`. Update the specification tab, Đ entry and `api/openapi.yaml`, if the task changes them.
5. Set `TESTING`. Run the narrow tests, for example `./mvnw test -Dtest=<Class>` in `backend`, or the Vitest file in `frontend`. Read the output.
6. Read the actual diff of the task. Remove what does not belong to it. Check that no test was weakened, and no secret or personal data was added.
7. Add rows in section 11 with the exact command and result. Tests that run only in CI get `CI_PENDING`.
8. All that can run here passes: `REVIEW_REQUIRED`. Otherwise `FAILED` with the cause. Never `ACCEPTED`, and do not tick criteria; the review does that.
9. Write the checkpoint (rules, section 8) and report what changed, passed, failed and is open.

A failing test gets a search for its cause. After two unsuccessful attempts at the same cause, set `FAILED`, record what you tried, and stop.

## Stop at once

- A new BLOCKER or CRITICAL problem, or a needed decision: task and plan `BLOCKED`.
- The approved design, schema, API or scope does not work: plan `NEEDS_REVISION`. Small details inside a task may differ; write the reason in the report.
- A new library, infrastructure or production configuration is needed that the plan does not contain.

## Batch

A batch is up to three tasks of one vertical slice, or what the user asked for. At its end run the suites of the changed parts once: `cd backend && ./mvnw verify -DskipITs`, `cd frontend && pnpm verify`. Add a section to `docs/engineering/reports/EP-NNN-implementation.md`:

```markdown
## Batch N · YYYY-MM-DD · T01, T02 · commit or "not committed"
| Task | Files changed | Tests (command, result line) |
Deviations from the plan:
Open issues:
Next task:
```

Continue with the next batch if tasks remain and nothing forces a stop. When context gets short, finish or safely park the current task, write the checkpoint and stop. The user continues with `/impl-plan EP-NNN` in a new session.

## End

When every task is REVIEW_REQUIRED or ACCEPTED: `Status: IMPLEMENTED`, `Implementation: DONE`, next action `/review-plan EP-NNN`. Run `check <plan> --for review`. Say clearly which results still wait for CI. Do not commit, push or open a PR unless the user asked.
