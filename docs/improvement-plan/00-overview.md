# 00 · Improvement Plan Overview

This plan turns the findings of [docs/project-audit](../project-audit/00-executive-summary.md) into 99 engineering tasks. It was written on 2026-12-22 against commit `b7704bb`. No source code was changed.

## Summary

- **The application is largely built, but has never run on real infrastructure or real phones.** The plan therefore starts with proof and with data loss, not with new functions.
- **Start with [ENG-001](03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production).** On AWS, delivery photos would be stored inside the container and lost at the next deployment.
- **Three groups of defects matter most:** a phone queue that can jam or lose events, orders that get stuck after a skipped stop, and late changes that disappear after a period is closed.
- **19 tasks wait for a decision or an outside contribution.** 40 tasks can start today without any dependency.
- **No new technology is needed.** The architecture stays as it is. The audit found no reason for a rewrite, a message broker or more servers.

| Priority | Tasks | | Size | Tasks | | Gate | Tasks |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P0 | 6 | | S | 45 | | G0 | 2 |
| P1 | 35 | | M | 48 | | G1 | 38 |
| P2 | 35 | | L | 6 | | G2 | 18 |
| P3 | 23 | | | | | G3 / G4 | 18 / 23 |

## Files

| File | Content |
| --- | --- |
| [01-priority-matrix.md](01-priority-matrix.md) | Check of every proposed improvement, and the order of the tasks |
| [02-implementation-phases.md](02-implementation-phases.md) | Phases, release gates, parallel work |
| [03-engineering-backlog.md](03-engineering-backlog.md) | All tasks in full detail |
| [04-testing-strategy.md](04-testing-strategy.md) | Test levels, environments, critical scenarios |
| [05-acceptance-criteria.md](05-acceptance-criteria.md) | Definition of Done, gate criteria, evidence register |
| [06-dependency-map.md](06-dependency-map.md) | Dependencies, conflicts between tasks, traceability |

## Phases

| Phase | Name | Tasks | P0 / P1 / P2 / P3 | Waiting for a decision |
| --- | --- | --- | --- | --- |
| 0 | Critical defects and production blockers | 15 | 6 / 8 / 1 / 0 | 2 |
| 1 | Business correctness and data integrity | 17 | 0 / 8 / 5 / 4 | 0 |
| 2 | Core logistics workflows | 11 | 0 / 5 / 5 / 1 | 3 |
| 3 | Dispatch and real-time | 11 | 0 / 3 / 5 / 3 | 2 |
| 4 | Settlement and financial consistency | 19 | 0 / 6 / 11 / 2 | 6 |
| 5 | Security and operational reliability | 15 | 0 / 4 / 6 / 5 | 2 |
| 6 | Performance and scalability | 7 | 0 / 1 / 2 / 4 | 0 |
| 7 | Advanced logistics capabilities | 4 | 0 / 0 / 0 / 4 | 4 |

A phase groups tasks by subject. A **gate** says when a task must be finished. Work from several phases runs at the same time; see [02](02-implementation-phases.md).

## Decisions taken

The project owner answered these questions on 2026-12-22. Decisions marked "still to confirm" belong to the client's side. The owner has settled them for now, so work can start; the named role must confirm them in writing ([ENG-004](03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions)) before the gate of the task.

The answers are not yet in the specification. Each task writes its decision into the affected tab and a new Đ entry in its own PR.

| ID | Question | Decision | State | Tasks |
| --- | --- | --- | --- | --- |
| DEC-02 | What happens to a skipped stop when the trip ends? | Back to planning, with a work item. Not counted as a failed attempt | Final | [ENG-011](03-engineering-backlog.md#eng-011--return-skipped-stops-to-planning-when-a-trip-completes) |
| DEC-03 | May an SOS be sent outside a shift? | Always accepted, marked as outside a shift, without a location | Final | [ENG-013](03-engineering-backlog.md#eng-013--server-accept-sos-outside-an-open-shift) |
| DEC-04 | Which findings block closing, and which only need acknowledgement? | Only unprocessed events block closing. Every other kind of finding is acknowledged separately and written to the audit log | Accountant still to confirm | [ENG-403](03-engineering-backlog.md#eng-403--track-pending-corrections-in-settlement-allow-rejection-after-closing), [ENG-404](03-engineering-backlog.md#eng-404--readiness-report-for-a-period), [ENG-405](03-engineering-backlog.md#eng-405--closing-requires-acknowledgement-of-the-findings), [ENG-406](03-engineering-backlog.md#eng-406--closing-dialog-in-the-office) |
| DEC-05 | Where is a redelivery billed when the first period is closed? | Supplementary line in the next period. The closed period stays unchanged | Accountant still to confirm | [ENG-407](03-engineering-backlog.md#eng-407--readiness-unfinished-redeliveries-and-data-anomalies), [ENG-408](03-engineering-backlog.md#eng-408--supplementary-line-for-work-finished-after-closing) |
| DEC-06 | Base for the correction threshold, and approval of changed delivery dates | Changes add up from the original value, or from the last approved one. A new time that moves the order to another business date always needs approval | Accountant still to confirm | [ENG-409](03-engineering-backlog.md#eng-409--measure-corrections-from-the-original-value), [ENG-410](03-engineering-backlog.md#eng-410--approval-when-a-corrected-time-changes-the-business-date) |
| DEC-07 | May a trip with goods on board be cancelled? | Allowed after a warning that recommends a transfer. One work item per loaded order | Dispatcher still to confirm | [ENG-202](03-engineering-backlog.md#eng-202--follow-up-when-a-trip-with-goods-on-board-is-cancelled) |
| DEC-08 | Result and charge of "goods not ready" | Failed pickup, caused by the customer; a new pickup can be planned. The vain journey is recorded; its charge stays open (DEC-13) | Client still to confirm | [ENG-203](03-engineering-backlog.md#eng-203--goods-not-ready-counts-as-a-failed-pickup) |
| DEC-09 | What happens to running trips when a driver is suspended? | Suspension takes effect at once. One work item per open trip | Final | [ENG-304](03-engineering-backlog.md#eng-304--tell-the-office-when-a-driver-with-open-trips-is-suspended) |
| DEC-10 | When is a trip "not accepted", "not started" or "late"? | Start values: not accepted 60 minutes before the planned start; not started 15 minutes after it; late when 30 minutes of the time window are left without an arrival. All three are settings | Dispatcher still to confirm | [ENG-302](03-engineering-backlog.md#eng-302--alert-for-trips-that-are-not-accepted-or-not-started), [ENG-303](03-engineering-backlog.md#eng-303--alert-for-stops-that-will-miss-their-time-window) |
| DEC-12 | Pricing inside or outside the first release | Outside the first release. The system shows quantities only | Client still to confirm | [ENG-416](03-engineering-backlog.md#eng-416--price-lists-with-validity-dates-only-if-approved), [ENG-417](03-engineering-backlog.md#eng-417--calculate-amounts-when-closing-only-if-approved), [ENG-418](03-engineering-backlog.md#eng-418--manual-price-adjustments-with-approval-only-if-approved), [ENG-515](03-engineering-backlog.md#eng-515--pilot-beside-the-present-process) |
| DEC-19 | End of a shift that closed automatically | Last recorded activity | Final | [ENG-115](03-engineering-backlog.md#eng-115--record-the-real-end-of-a-shift) |

The minutes in DEC-10 are estimates without measured data. Check them after the first weeks of the pilot. DEC-19 can leave out the drive back to the yard when the driver records nothing after the last stop.

## Open decisions

These need a document, an account or an answer from outside. The tasks stay `BLOCKED` until then. For DEC-15 the owner wants to see the cost first.

| ID | Who | Question or contribution | Proposed default | Blocks |
| --- | --- | --- | --- | --- |
| DEC-01 | Owner | AWS account, domain, budget; permission to apply | No default. The owner acts, following `docs/runbooks/aws-first-apply.md` | [ENG-005](03-engineering-backlog.md#eng-005--first-staging-environment-and-deployment) |
| DEC-11 | Client | Who is on duty for SOS, who is the substitute, which hotline? | No default | [ENG-015](03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) |
| DEC-13 | Client | Free waiting time, late cancellation, vain journeys, km shared between orders | No default. Until answered, statements show raw values | [ENG-414](03-engineering-backlog.md#eng-414--billable-rules-on-the-contract), [ENG-415](03-engineering-backlog.md#eng-415--raw-and-billable-quantities-in-the-statement) |
| DEC-14 | Client | GPS provider, its interface and credentials | No default | [ENG-307](03-engineering-backlog.md#eng-307--choose-the-gps-provider-interface), [ENG-308](03-engineering-backlog.md#eng-308--adapter-for-the-real-gps-provider) |
| DEC-15 | Owner | Cost of a backup copy outside the account | Second bucket with object lock, if a second account is too expensive | [ENG-508](03-engineering-backlog.md#eng-508--backup-copy-outside-the-account) |
| DEC-16 | Adviser | Licence table, waybill fields, retention, hosting place | No default. Needs a professional answer | [ENG-512](03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) |
| DEC-17 | Client | Import template of Misa AMIS | No default | [ENG-419](03-engineering-backlog.md#eng-419--export-for-misa-amis) |
| DEC-18 | Client | Files with customers, locations, trucks, drivers and routes | No default | [ENG-210](03-engineering-backlog.md#eng-210--import-tool-for-customers-parties-and-locations), [ENG-211](03-engineering-backlog.md#eng-211--import-of-trucks-drivers-and-recurring-orders) |
| DEC-20 | Client | Second branch, claims record, assignment suggestions: needed, and when? | Not needed now | [ENG-701](03-engineering-backlog.md#eng-701--branch-scope-for-orders-and-trips), [ENG-702](03-engineering-backlog.md#eng-702--branch-scope-for-board-map-reports-and-exports), [ENG-703](03-engineering-backlog.md#eng-703--ranked-suggestions-for-truck-and-driver), [ENG-704](03-engineering-backlog.md#eng-704--record-of-damage-claims) |
| DEC-21 | Owner | Vietmap key and published map tiles | No default | [ENG-209](03-engineering-backlog.md#eng-209--map-pin-for-one-off-addresses) |

## Boundaries

**Findings without a task**

| Finding | Reason |
| --- | --- |
| GAP-17 Customer portal and public API | The audit advises no work now: three regular customers. Reopen if the largest customer asks |
| GAP-23 Maintenance and fuel | Outside phase 1 of the product. Belongs to the client's phase 2 list |
| GAP-24 Targets per driver and per contract | Needs contract terms that nobody has provided. `NEEDS_VERIFICATION` |

**Suspicions that the deep review refuted.** Do not plan work for them: changing the driver of a running trip, trips without times that avoid the overlap check, a failing SOS during a running trip, one order point on two active trips, two open shifts for one driver.

**Not applicable:** online payment, wallets and refunds. The system produces statements; payment happens outside. Phase 4 is therefore about settlement.

**Not verified**

- The test suites were not run for this plan. The development machine has no Docker, so integration tests run in CI.
- AWS, real phones, the GPS provider and the accounting product were not available.
- The Mermaid diagrams passed a syntax check, but were not looked at as pictures.

## How to work with this plan

1. Take the first `TODO` task of the nearest gate whose dependencies are `DONE`.
2. Compare the task with the current code. Line numbers may have moved.
3. Look up names and rules in `docs/` (tabs listed in `CLAUDE.md`). The specification wins over this plan.
4. Implement with tests first, run the checks of [05](05-acceptance-criteria.md#definition-of-done), open one PR.
5. After the merge, fill in the [evidence register](05-acceptance-criteria.md#evidence-register) and set the status in [03](03-engineering-backlog.md).

For each task, use the workflow in [docs/engineering](../engineering/README.md): `/init-plan ENG-xxx` starts it. The older phase plans (P00 to P26) were removed on 2026-12-22 and are only in the git history.
