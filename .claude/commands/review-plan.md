---
description: Independent engineering review of an implemented plan. Changes no application code.
argument-hint: <file.md | EP-NNN>
disable-model-invocation: true
allowed-tools: Bash(node .claude/scripts/engineering-plan.mjs *) Bash(git status *) Bash(git diff *) Bash(git log *) Bash(git show *)
---

# /review-plan

Plan: $ARGUMENTS

Read `.claude/rules/engineering-workflow.md` unless it is already in context, then the plan. Best run in a new session, so that the reviewer does not know the reasoning of the author. The implementation report is a claim, not proof. Change no application code, not even for a small finding.

## Before the start

- `check <plan> --for review` must be OK. Otherwise stop and explain.
- Fix the subject of the review: `git diff <base commit> -- <changed files>` for tracked files, and the content of new files from `git status --short`. Files changed outside the plan are a finding. Changes of others in the working tree are not part of the review; name them.
- Second round: check the open and `FIXED` findings and the changes since the last round.

## Review

Start from the requirements, then read the diff, then the surrounding code that the diff relies on.

1. Business correctness: each requirement and BR, with the edge cases of the specification.
2. Architecture and code quality: approved design, module boundaries, markers, naming, no unrelated change.
3. Database integrity: constraints, migration, previous version on the new schema.
4. Transactions and concurrency: what happens when two users or two events arrive at the same time, twice, or in the wrong order.
5. Failure handling: partial failure, timeout, retry, offline phone.
6. Security: permission, 404 for data of others, personal data in log and answer.
7. API compatibility, performance (queries in loops, missing index), risk of regressions.
8. Tests: would they fail without the change? Is something mocked that should be real? Is an assertion missing?

**Logistics points**, where the diff touches them:

| Area | Ask |
| --- | --- |
| Order and trip states | Only allowed transitions? Can an order get stuck without a next step? |
| Assignment and dispatch | Can one truck or driver be used twice at the same time? Is the lock order kept? |
| Driver events and GPS | Append-only, idempotent, late or wrong clock, plausible position, consent |
| Proof of delivery | Photo and checksum stored before "done"? Can it get lost? |
| Cancellation | What happens to goods on board, to later stops and to the statement? |
| Settlement and prices | Closed versions unchanged, nothing counted twice, exact `numeric` values |
| Payment, wallet, refund | Not part of this system today. If added: idempotency key, double entry, no lost update |

Run a test again only if its evidence is missing, old, or doubtful. For every `CI_PENDING` row look for the CI run (`gh run view`, `gh pr checks`). With a green result add a new row with the same command text, `PASS` and the link. Without it, the row stays.

## Findings and decision

Each finding: ID `EP-NNN-Rnn`, severity, description, `file:line`, how to reproduce it, business impact, technical impact, recommended correction. No finding without a concrete place and scenario; a mere suspicion is INFO with NEEDS_VERIFICATION.

| Decision | When | New plan status |
| --- | --- | --- |
| APPROVED | No finding above INFO is open | REVIEWED |
| APPROVED_WITH_CONDITIONS | Only MINOR findings or `CI_PENDING` rows are open | REVIEWED |
| CHANGES_REQUIRED | A BLOCKER, CRITICAL or MAJOR finding is open | IN_PROGRESS |
| REJECTED | The result must not be used | REJECTED |

If the design is the cause, decide CHANGES_REQUIRED and set the plan to NEEDS_REVISION instead.

## Write

1. Report `docs/engineering/reviews/EP-NNN-review.md`, one dated section per round: decision, reviewed commit or diff, findings in full, what was not reviewed.
2. Plan: `Review`, status, `Updated`, findings in section 12, next action. Tick each criterion that you confirmed yourself. Tasks with all criteria confirmed, no `CI_PENDING` and no open finding above MINOR become `ACCEPTED`. Tasks that need a correction go back to `READY`.
3. Section 13: tick only what is proven. Run `check <plan>`.

## Final acceptance

REVIEWED is not ACCEPTED. When `check <plan> --for accept` is OK, ask the user for acceptance. Only after a clear yes in the chat: write the date and "project owner" in section 13 and set `Status: ACCEPTED`. If the source is an `ENG-xxx` task, also set its status in `docs/improvement-plan/03-engineering-backlog.md` and add the evidence links in the register of `05-acceptance-criteria.md`.

Reply briefly: decision, findings by severity, what is unproven, next step.
