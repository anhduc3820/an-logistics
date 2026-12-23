---
description: Check an engineering plan against the specification and the real code before implementation.
argument-hint: <file.md | EP-NNN>
disable-model-invocation: true
allowed-tools: Bash(node .claude/scripts/engineering-plan.mjs *) Bash(git diff *) Bash(git log *) Bash(git rev-parse *)
---

# /verify-plan

Plan: $ARGUMENTS

Read `.claude/rules/engineering-workflow.md` unless it is already in context, then the plan. Change no application code. Try to prove the plan wrong; do not defend it, even if it was written in this session.

## Before the start

- Run `check <plan>`. Structural errors are findings.
- Allowed states: DRAFT, NEEDS_REVISION. For VERIFIED or IN_PROGRESS, continue only if the user wants a new verification. Otherwise stop and say why.
- On a second round, check open findings, changed sections and changed code (`git diff --stat <base commit> -- <affected files>`). Do not repeat the rest.

## Check

Open the source only to confirm or refute a statement of the plan. For each point note the evidence.

1. **Requirements:** complete, and equal to the BR and Đ entries that they cite. Compare with the original wording of the source.
2. **Existing implementation:** cited files, lines and behaviour are true. Named files, modules, events, permissions and settings exist, or are clearly marked as new.
3. **Reuse:** no second version of something that exists. Search for it.
4. **Feasibility and architecture:** allowed module calls, events in `shared.events`, one permission marker per use case, no JOIN across schemas, ADRs respected.
5. **Database:** each change is needed; constraints and indexes fit; no merged migration is edited; the previous version runs on the new schema.
6. **API:** additive, correct verbs, errors and permission; `api/openapi.yaml` is part of the work.
7. **Security:** permission test for every role, visibility of rows, personal data, input checks.
8. **Transactions and concurrency:** limits, lock order (trip, then orders by ID, then resources by ID), idempotency, duplicate and late events, partial failure.
9. **Tests:** they would fail without the change, on the right level; every criterion is covered.
10. **Criteria:** observable and complete for the requirement.
11. **Tasks:** small, correct dependencies, no two parallel tasks on the same files.

## Findings and result

Record each finding as `EP-NNN-Vnn` with a severity. Correct the plan where the evidence gives a clear answer, and mark the correction with `(corrected: EP-NNN-Vnn)`. Never change the original requirement: if it is wrong or unclear, leave it and ask the user.

| Result | When | New plan status |
| --- | --- | --- |
| APPROVED | Every check done, nothing above INFO is open | VERIFIED |
| APPROVED_WITH_CONDITIONS | Only MAJOR or MINOR findings are open, each with a condition that names the task in which it must be met | VERIFIED |
| NEEDS_REVISION | A BLOCKER or CRITICAL finding exists, even if you corrected it now, or a needed answer is missing | NEEDS_REVISION |
| REJECTED | The work is not needed, or contradicts the specification or an owner decision | REJECTED |

A task that is `BLOCKED` by a named open decision, or marked as uncertain in section 9, does not prevent approval of the rest: record it as MAJOR with the decision as condition, and choose APPROVED_WITH_CONDITIONS. If all tasks are blocked, the result is NEEDS_REVISION. For imported plans, confirm the facts labelled OBSERVED in the code and raise their label.

A check that you could not do is a finding with NEEDS_VERIFICATION, not a pass. A serious finding that you corrected yourself stays `FIXED` until a second run confirms it.

## Write

1. Plan: status, `Verification`, `Updated`, findings in section 12, next action. If approved: set `Base commit` to the current commit, tasks without open dependencies to `READY`, and **last** set `Verified design` to the output of `hash <plan>`.
2. Report `docs/engineering/reports/EP-NNN-verification.md`, one dated section per round:

```markdown
## Round N · YYYY-MM-DD · <RESULT> · commit <hash>
| Check | Result | Evidence |
### Findings
**EP-NNN-V01 · SEVERITY · STATE** – description; evidence `file:line`; effect; correction or condition
### Not checked
```

3. If approved, run `check <plan> --for impl`. It must say OK; otherwise correct the record, not the rule.

Reply briefly: result, findings by severity, what you corrected, open questions, next step.
