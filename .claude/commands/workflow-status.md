---
description: Short overview of all engineering plans, blockers and the next action.
disable-model-invocation: true
allowed-tools: Bash(node .claude/scripts/engineering-plan.mjs *)
---

# /workflow-status

1. Run `node .claude/scripts/engineering-plan.mjs status` from the repository root. Do not open source code, plans or reports: the output is enough.
2. If it reports "Inconsistent", run `check EP-NNN` for that plan and name the reason. Do not repair it here.
3. If Node is missing, search the plans for `^- (Status|Verification|Review|Next action):` instead.

Reply in at most 15 lines, in the user's language: plans by status, tasks (total, done, in progress, blocked), failed tests, open BLOCKER and CRITICAL findings, active plan, and one recommended next action. Leave out lines with nothing to report. "Done" means REVIEW_REQUIRED or ACCEPTED; say how many are truly accepted.

If there are only drafts, recommend `/verify-plan` for the first one. If there is no plan yet, recommend `/import-plan <directory>` for an existing backlog, or `/init-plan` for a single requirement.
