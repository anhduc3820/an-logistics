---
description: Turn a requirement into an engineering plan (DRAFT). Changes no application code.
argument-hint: <description | ENG-xxx>
disable-model-invocation: true
allowed-tools: Bash(node .claude/scripts/engineering-plan.mjs *) Bash(git rev-parse *) Bash(git log *)
---

# /init-plan

Requirement: $ARGUMENTS

If the requirement is empty, ask for it and stop. Read `.claude/rules/engineering-workflow.md` unless it is already in context. Write only below `docs/engineering/plans/`.

## Steps

1. **Understand.** State the requirement in one or two sentences. If it names a task `ENG-xxx`, search for its heading in `docs/improvement-plan/03-engineering-backlog.md` and read only that section, plus its row in "Decisions taken" or "Open decisions" of `00-overview.md`. Use it as the starting point, and check its facts against the current code. An open decision there is a question for the user.
2. **Look for an existing plan** with `status`. For an `ENG-xxx` search its ID in `docs/engineering/migration/source-mapping.md`: if it is there, name the plan and stop, because a second plan would duplicate it. If one covers the same work, name it and ask whether to continue it.
3. **Read the specification** for the rules, names, tables, endpoints, events and permissions involved. Search the tabs listed in `CLAUDE.md`; do not read whole tabs.
4. **Inspect the code**, only the affected modules: existing implementation, its tests, callers, and migrations of the tables. Record each fact with `file:line` and a label. A thing that you did not find is written as "not found by searching for …".
5. **Design.** Prefer reuse and the smallest change that meets the requirement. Cover module boundaries, database, API, transactions and concurrency, failure, security, and how the previous version keeps working. Write "None" where a part does not apply, with a short reason.
6. **Split into tasks.** One task is one reviewable change of at most about 400 lines, testable alone, in dependency order, preferably one vertical slice at a time. Each business rule gets one passing and one violating test with its code in the name. Criteria are observable; "works correctly" is not a criterion.
7. **Ask** when a business rule is unclear and the answer changes the design. Otherwise record it in section 9 as ASSUMED or NEEDS_VERIFICATION, with the effect if it is wrong.
8. **Write the plan.** Run `next-id`, copy the structure of `docs/engineering/templates/plan.md`, and save `docs/engineering/plans/EP-NNN-<slug>.md` with a descriptive English slug. Fill in every section and remove all placeholders in `<…>`. Set `Base commit` from `git rev-parse --short HEAD`. A developer without this conversation must be able to carry it out.
9. **Check** with `check EP-NNN` and correct what it reports.

## Finish

Keep `Status: DRAFT` and `Verification: NOT_VERIFIED`. Reply briefly: link to the plan, goal, number of tasks, largest risks, open questions, and the next step `/verify-plan EP-NNN`. Do not start verification or implementation.
