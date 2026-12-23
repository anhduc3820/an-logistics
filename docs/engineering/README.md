# Engineering workflow

Six commands take a piece of work from the requirement to acceptance. The plan file holds the state, so any session can continue. The binding rules are in [.claude/rules/engineering-workflow.md](../../.claude/rules/engineering-workflow.md); this page only shows how to use them.

| Command | What it does | Writes |
| --- | --- | --- |
| `/import-plan <directory>` | Turns an existing backlog into `DRAFT` plans, with mapping and report | `plans/`, `migration/` |
| `/init-plan <description>` | Analyses a new requirement, writes a plan (`DRAFT`) | `plans/` |
| `/verify-plan <plan>` | Checks the plan against specification and code | plan, `reports/` |
| `/impl-plan <plan> [T03 or "2 tasks"]` | Implements approved tasks one by one | code, tests, plan, `reports/` |
| `/review-plan <plan>` | Independent review of the real diff and evidence | plan, `reviews/` |
| `/workflow-status` | Short overview and next action | nothing |

`<plan>` is a path, a file name, or just `EP-001`.

## Example

```
/workflow-status
/verify-plan EP-001
/impl-plan EP-001
```

Start a new session, so that the review is independent:

```
/review-plan EP-001
```

Then confirm in the chat, for example "accept EP-001". To continue after a break, open a new session and run `/workflow-status`, then the command that it recommends.

## Imported backlog

The tasks `ENG-xxx` of [improvement-plan](../improvement-plan/00-overview.md) were imported on 2026-12-22. [source-mapping.md](migration/source-mapping.md) shows the plan of each task, [migration-report.md](migration/migration-report.md) the order, blockers and open questions. Use `/init-plan` only for work that is not in the mapping.

`node .claude/scripts/import-backlog.mjs validate docs/improvement-plan` checks that source, plans and mapping still agree.

## Lifecycle

```mermaid
stateDiagram-v2
  [*] --> DRAFT: init-plan or import-plan
  DRAFT --> VERIFIED: verify-plan
  DRAFT --> NEEDS_REVISION: verify-plan
  NEEDS_REVISION --> VERIFIED: verify-plan
  VERIFIED --> IN_PROGRESS: impl-plan
  IN_PROGRESS --> IMPLEMENTED: all tasks tested
  IMPLEMENTED --> REVIEWED: review-plan
  IMPLEMENTED --> IN_PROGRESS: changes required
  REVIEWED --> IN_PROGRESS: open conditions
  REVIEWED --> ACCEPTED: user confirms
  IN_PROGRESS --> NEEDS_REVISION: design changed
```

`BLOCKED` and `REJECTED` can follow from any open state.

## Checker

`node .claude/scripts/engineering-plan.mjs` reads plans and never writes. It has no dependencies.

| Call | Use |
| --- | --- |
| `status` | Overview of all plans |
| `check EP-001` | Structure, IDs, dependencies, contradictions |
| `check EP-001 --for impl` | Gate before implementation; also `review` and `accept` |
| `hash EP-001` | Fingerprint of the approved design |
| `next-id` | Next free plan ID |

The fingerprint covers requirements, design, test strategy and task definitions. If someone changes them after the verification, the gate closes until the plan is verified again.

## Limits

- The checker confirms that the record is complete and consistent. It cannot know whether a written test result is true; the review does that.
- The commands are instructions for Claude, not a technical lock. Branch protection and CI stay the real barrier before `master`.
- Integration tests, Playwright and Terraform checks need CI, so a plan cannot be accepted before a PR has run.
- Two branches can take the same plan ID. Rename the later one before the merge.
- The commands start only when a person types them. New command files are visible after a new session or a reload.
