# Migration report

Import of `docs/improvement-plan` on 2026-12-22, commit `b7704bb`. All plans are `DRAFT` and `NOT_VERIFIED`. No task was implemented, and no source document was changed.

## Numbers

| | |
| --- | --- |
| Source documents read | 7 |
| Expected documents missing | none |
| Tasks discovered | 99 |
| Tasks imported | 99 |
| Duplicated tasks | 0 |
| Incomplete tasks | 0 |
| Ambiguous tasks | 8 |
| Blocked tasks | 19 |
| Generated plans | 30 |

Documents: `00-overview.md`, `01-priority-matrix.md`, `02-implementation-phases.md`, `03-engineering-backlog.md`, `04-testing-strategy.md`, `05-acceptance-criteria.md`, `06-dependency-map.md`.

## Generated plans, in the recommended order

| Plan | Title | Tasks | Gates | Blocked | After |
| --- | --- | --- | --- | --- | --- |
| [EP-001](../plans/EP-001-production-storage-and-integration-settings.md) | Production storage and explicit integration settings | ENG-001, ENG-002, ENG-003, ENG-504 | G0, G1 | – | – |
| [EP-002](../plans/EP-002-decisions-and-guidance.md) | Written decisions and truthful guidance | ENG-004, ENG-514 | G1 | – | – |
| [EP-003](../plans/EP-003-driver-sync-reliability.md) | Reliable upload queue between phone and server | ENG-008, ENG-009, ENG-010, ENG-105, ENG-602, ENG-606 | G1 | – | – |
| [EP-004](../plans/EP-004-driver-event-handover.md) | Ownership and handover of undelivered driver events | ENG-101, ENG-102, ENG-103, ENG-104 | G1 | – | EP-003 |
| [EP-005](../plans/EP-005-orders-always-have-a-next-step.md) | Orders always have a next step after exceptions | ENG-011, ENG-012, ENG-202, ENG-203, ENG-204, ENG-205 | G1, G3 | – | – |
| [EP-006](../plans/EP-006-planning-integrity.md) | Planning integrity under parallel work | ENG-106, ENG-108, ENG-109, ENG-301, ENG-111 | G1 | – | – |
| [EP-007](../plans/EP-007-sos-always-available.md) | SOS is always available to the driver | ENG-013, ENG-014 | G1 | – | – |
| [EP-008](../plans/EP-008-password-change-and-login.md) | Forced password change and safe login | ENG-201, ENG-501, ENG-502 | G1 | – | – |
| [EP-009](../plans/EP-009-first-staging-and-recovery-proof.md) | First staging environment, recovery and load proof | ENG-005, ENG-006, ENG-007, ENG-601 | G1 | ENG-005 | EP-001 |
| [EP-010](../plans/EP-010-legal-review-and-licence-data.md) | Legal review and licence data of the company | ENG-512, ENG-513 | G1, G2 | ENG-512 | – |
| [EP-011](../plans/EP-011-initial-data-import.md) | Import of the initial master data | ENG-210, ENG-211 | G1 | ENG-210, ENG-211 | – |
| [EP-012](../plans/EP-012-field-readiness.md) | Field readiness on real phones | ENG-206, ENG-207, ENG-015 | G1 | ENG-015 | EP-003, EP-004, EP-007, EP-008, EP-009 |
| [EP-013](../plans/EP-013-late-changes-after-closing.md) | Late changes after a closed period | ENG-107, ENG-110, ENG-401, ENG-402 | G2 | – | EP-006 |
| [EP-014](../plans/EP-014-period-closing-readiness.md) | Readiness check before closing a period | ENG-403, ENG-404, ENG-405, ENG-406, ENG-407 | G2 | – | EP-013 |
| [EP-015](../plans/EP-015-corrections-and-statement-clarity.md) | Correction rules and clear statements | ENG-409, ENG-410, ENG-411, ENG-412, ENG-116, ENG-413 | G2, G4 | – | – |
| [EP-016](../plans/EP-016-real-gps-provider.md) | Real GPS provider and proven distance | ENG-307, ENG-308, ENG-309 | G2 | ENG-307, ENG-308 | EP-001, EP-009 |
| [EP-017](../plans/EP-017-pilot.md) | Pilot beside the present process | ENG-515 | G3 | – | EP-001, EP-003, EP-005, EP-006, EP-007, EP-008, EP-009, EP-010, EP-011, EP-012, EP-014 |
| [EP-018](../plans/EP-018-dispatcher-alerts.md) | Early alerts for the dispatcher | ENG-302, ENG-303, ENG-304, ENG-112 | G3, G4 | – | EP-006 |
| [EP-019](../plans/EP-019-conflict-resolution.md) | Resolve sync conflicts in both directions | ENG-305, ENG-306 | G3 | – | EP-004, EP-006 |
| [EP-020](../plans/EP-020-supplementary-statement-line.md) | Supplementary statement line for work after closing | ENG-408 | G3 | – | EP-013, EP-014 |
| [EP-021](../plans/EP-021-map-pin-for-one-off-addresses.md) | Map pin for one-off addresses | ENG-208, ENG-209 | G3 | ENG-209 | – |
| [EP-022](../plans/EP-022-operations-visibility-and-event-replay.md) | Visible integrations, event replay and separate migrations | ENG-505, ENG-506, ENG-507 | G3 | – | EP-001, EP-009 |
| [EP-023](../plans/EP-023-backup-outside-the-account.md) | Backup copy outside the account | ENG-508 | G3 | ENG-508 | EP-009 |
| [EP-024](../plans/EP-024-billable-rules.md) | Billable rules and quantities | ENG-414, ENG-415 | G3 | ENG-414, ENG-415 | EP-015 |
| [EP-025](../plans/EP-025-pricing-and-accounting-export.md) | Pricing and export to accounting | ENG-416, ENG-417, ENG-418, ENG-419 | G4 | ENG-416, ENG-417, ENG-418, ENG-419 | EP-014, EP-024 |
| [EP-026](../plans/EP-026-small-dispatch-and-execution-rules.md) | Small corrections of dispatch and execution rules | ENG-113, ENG-114, ENG-115, ENG-117, ENG-310, ENG-311 | G3, G4 | – | EP-006, EP-007 |
| [EP-027](../plans/EP-027-access-hardening.md) | Additional protection of access and requests | ENG-503, ENG-509, ENG-510, ENG-511 | G4 | – | – |
| [EP-028](../plans/EP-028-performance-and-maintainability.md) | Performance and maintainability after measurement | ENG-603, ENG-604, ENG-605, ENG-607 | G4 | – | EP-003, EP-006, EP-009 |
| [EP-029](../plans/EP-029-branch-scope.md) | Data scope per branch | ENG-701, ENG-702 | G4 | ENG-701, ENG-702 | – |
| [EP-030](../plans/EP-030-options-after-the-pilot.md) | Options after the pilot | ENG-703, ENG-704 | G4 | ENG-703, ENG-704 | EP-017 |

"After" names plans that hold a needed task. Usually single tasks are needed, not the whole plan; the plan names them.

**Why this order.** Plans 001 to 008 have no blocked task and can start now; 004 follows 003. Plan 002 runs beside the others. Plans 009 to 012 need outside contributions and complete the preparation of the pilot. Plans 013 to 016 are needed before the first closing. 017 is the pilot. 018 to 024 are needed before go-live, and the rest follows later or on demand. Two tasks are due earlier than their neighbours in the source phases: ENG-504 moved forward beside the storage settings, and ENG-601 beside the staging environment.

The release orders of the source are kept: ENG-009 before ENG-010, ENG-102 before ENG-103, ENG-201 before ENG-501, ENG-405 together with ENG-406, ENG-106 before the locks.

## Dependencies

- **Circular dependencies:** none
- **Unknown dependencies:** none
- **Tasks without a dependency:** 45
- **Tasks with a dependency:** 54
- **Critical path:** ENG-008 (EP-003-T01) → ENG-009 (EP-003-T02) → ENG-101 (EP-004-T01) → ENG-103 (EP-004-T03) → ENG-207 (EP-012-T02) → ENG-515 (EP-017-T01) → ENG-703 (EP-030-T01)
- **Needed by most tasks:** ENG-001 (18), ENG-002 (13), ENG-005 (12), ENG-401 (12), ENG-402 (11), ENG-403 (11), ENG-008 (10), ENG-404 (10)

**Phase order corrected.** These tasks need a task of a later source phase. The plan order follows the dependency:

- ENG-308 (phase 3) needs ENG-504 (phase 5)
- ENG-515 (phase 5) needs ENG-601 (phase 6)

**Gate conflicts.** A task needs a task with a later gate:

None.

**Possible missing dependencies.** The text mentions another task, but declares no dependency. The import added none; `/verify-plan` has to decide:

- ENG-107 (EP-013-T01) mentions ENG-401 (EP-013-T03)
- ENG-107 (EP-013-T01) mentions ENG-403 (EP-014-T01)
- ENG-203 (EP-005-T04) mentions ENG-011 (EP-005-T01)
- ENG-304 (EP-018-T03) mentions ENG-302 (EP-018-T01)
- ENG-311 (EP-026-T06) mentions ENG-512 (EP-010-T01)
- ENG-405 (EP-014-T03) mentions ENG-406 (EP-014-T04)
- ENG-406 (EP-014-T04) mentions ENG-405 (EP-014-T03)
- ENG-411 (EP-015-T03) mentions ENG-601 (EP-009-T04)
- ENG-419 (EP-025-T04) mentions ENG-417 (EP-025-T02)
- ENG-501 (EP-008-T02) mentions ENG-102 (EP-004-T02)
- ENG-508 (EP-023-T01) mentions ENG-512 (EP-010-T01)
- ENG-511 (EP-027-T04) mentions ENG-008 (EP-003-T01)
- ENG-602 (EP-003-T05) mentions ENG-010 (EP-003-T03)

## Duplicated, conflicting and ambiguous tasks

No ID or title is used twice.

Two tasks are close to others, but not duplicates: ENG-112 opens work items for what ENG-111 finds, and ENG-408 bills what ENG-401 records. ENG-003, ENG-015 and ENG-505 all extend `infra/bin/smoke.sh`, so do them one after another. One statement needs attention: ENG-515 lists ENG-405 and ENG-406 as dependencies, while its text says that the pilot may start before them.

| Ambiguous task | Reason |
| --- | --- |
| ENG-416 (EP-025-T01) | Only if pricing is approved. Must be split after the specification exists |
| ENG-417 (EP-025-T02) | Only if pricing is approved |
| ENG-418 (EP-025-T03) | Only if pricing is approved |
| ENG-509 (EP-027-T02) | It is not known whether the stored value can be used to take over a session. If not, the source wants the task closed as NOT_NEEDED |
| ENG-603 (EP-028-T01) | Only if the load test shows waiting connections. Otherwise closed as NOT_NEEDED |
| ENG-607 (EP-028-T04) | The second half depends on a size limit that the owner has not set |
| ENG-703 (EP-030-T01) | Only with about 20 trucks and several months of data |
| ENG-704 (EP-030-T02) | Module, states and permission are not specified |

## Blocked tasks

| Decision | Waiting for | Tasks |
| --- | --- | --- |
| DEC-01: AWS account, domain, budget; permission to apply | Owner | ENG-005 (EP-009-T01) |
| DEC-11: Who is on duty for SOS, who is the substitute, which hotline? | Client | ENG-015 (EP-012-T03) |
| DEC-12: Pricing inside or outside the first release | Client still to confirm | ENG-416 (EP-025-T01), ENG-417 (EP-025-T02), ENG-418 (EP-025-T03) |
| DEC-13: Free waiting time, late cancellation, vain journeys, km shared between orders | Client | ENG-414 (EP-024-T01), ENG-415 (EP-024-T02) |
| DEC-14: GPS provider, its interface and credentials | Client | ENG-307 (EP-016-T01), ENG-308 (EP-016-T02) |
| DEC-15: Cost of a backup copy outside the account | Owner | ENG-508 (EP-023-T01) |
| DEC-16: Licence table, waybill fields, retention, hosting place | Adviser | ENG-512 (EP-010-T01) |
| DEC-17: Import template of Misa AMIS | Client | ENG-419 (EP-025-T04) |
| DEC-18: Files with customers, locations, trucks, drivers and routes | Client | ENG-210 (EP-011-T01), ENG-211 (EP-011-T02) |
| DEC-20: Second branch, claims record, assignment suggestions: needed, and when? | Client | ENG-701 (EP-029-T01), ENG-702 (EP-029-T02), ENG-703 (EP-030-T01), ENG-704 (EP-030-T02) |
| DEC-21: Vietmap key and published map tiles | Owner | ENG-209 (EP-021-T02) |

## Unresolved assumptions

- The facts about the code were taken from the source, which was checked at commit `b7704bb`. The import did not read application code.
- Decisions marked "still to confirm" are used as they are, until the client answers (ENG-004).
- All undeclared references are met by the order of the plans, except ENG-107, which only names the tasks where a found defect would be corrected (ENG-401, ENG-403). ENG-602 is placed after ENG-010 for this reason, although no dependency is declared.
- The source status `NOT_NEEDED` has no equivalent for a task in the workflow. Use `Dropped` with the reason and the consent of the user.
- Blocked tasks do not stop the verification of a plan, but the plan cannot be finished before the answer exists.

## Next step

Review the plans, then verify them one by one, starting with `/verify-plan EP-001`. The source keeps the original description; the plan holds progress.
