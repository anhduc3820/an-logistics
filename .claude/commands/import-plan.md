---
description: Import an existing backlog or roadmap folder into DRAFT engineering plans, with full traceability.
argument-hint: <directory>
disable-model-invocation: true
allowed-tools: Bash(node .claude/scripts/import-backlog.mjs *) Bash(node .claude/scripts/engineering-plan.mjs *) Bash(git status *)
---

# /import-plan

Source folder: $ARGUMENTS

If it is empty, use `docs/improvement-plan` and say so. Read `.claude/rules/engineering-workflow.md` unless it is already in context. "The importer" is `node .claude/scripts/import-backlog.mjs`. Write only below `docs/engineering/`. Never change the source documents or application code, and implement nothing.

## Steps

1. **Discover.** Run `inventory <dir>`. It lists files, missing documents, every task, and problems in the graph. For the reasons behind priorities, phases and decisions read only the prose of the overview, phases and dependency documents, once. Do not read the whole backlog: open a single task when the inventory is not enough to group it.
2. **Other formats.** If the importer finds no tasks, or fewer than the document shows, do not guess. Show the user the form that you found, and suggest either a converted copy below `docs/engineering/migration/` or a small change of the importer.
3. **Judge the tasks.** Look for duplicated, conflicting, incomplete and ambiguous tasks. Every one is imported and reported; none is merged or dropped without the user. Repeated IDs, cycles and unknown dependencies stop the import until the user has decided.
4. **Check the order.** Compare the source phases with the dependencies. Correct the order of the plans where they disagree and give the reason. Never change a priority or gate, and never add a dependency that the source does not state: report a suspected one.
5. **Group** into plans of about 2 to 7 tasks:
   - same business workflow, or the same central files;
   - an order in which every plan needs only earlier plans;
   - work that is due early is not mixed with work that is due much later or blocked, because a plan is reviewed only when all its tasks are done;
   - a single-task plan is fine for a large or truly separate task.
6. **Write** `docs/engineering/migration/grouping.json`:

   ```json
   {
     "plans": [{ "slug": "", "title": "", "objective": "", "outOfScope": "", "solution": "", "why": "", "tasks": ["ABC-001"],
                 "risks": [{ "item": "", "label": "ASSUMED", "effect": "", "from": "" }] }],
     "ambiguous": { "ABC-001": "reason" },
     "orderNotes": "", "overlapNotes": "", "assumptions": [""]
   }
   ```

   Every statement comes from the source, or has the label ASSUMED or NEEDS_VERIFICATION. If the source leaves something open, write that.
7. **Generate** with `generate <dir>`. It writes the plans, `source-mapping.md` and `migration-report.md`. It refuses to overwrite plans. For a later import of new tasks, put only the new ones into `grouping.json`.
8. **Validate** with `validate <dir>`: every source task has exactly one destination; title, priority, dependencies and criteria are the same; IDs are unique; every plan passes the checker. Correct the grouping, not the check. Then read one generated plan completely, as a developer without this conversation, and run `git status --short` to prove that the source is unchanged.

## Finish

All plans stay `DRAFT` and `NOT_VERIFIED`, also when the source called itself verified. Reply briefly: number of tasks, plans, blocked and ambiguous tasks; corrections of the order; what needs a decision; links to the report and mapping. Then stop and wait until the user approves the imported plans. Do not start `/verify-plan` or `/impl-plan`.
