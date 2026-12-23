# 10 · Implementation Roadmap

Task details are in [13-implementation-backlog.md](13-implementation-backlog.md).

## 1. Assumptions

- One engineer works on the code, with AI assistance. The owner alone applies AWS changes.
- **No calendar dates are given.** Duration depends on external answers: AWS account, GPS provider, legal review, client decisions and phones. Sizes S, M and L are relative.
- The current end-to-end suite stays green throughout.
- Phases R0 to R4 lead to go-live. R5 follows real use.

## 2. Overview

```mermaid
flowchart LR
  R0[R0 Correct configuration<br/>and request decisions] --> R1[R1 Prove the platform]
  R0 --> R2[R2 Reliable field data]
  R0 --> R3[R3 Dispatch and<br/>settlement integrity]
  R1 --> R4[R4 Pilot and go-live]
  R2 --> R4
  R3 --> R4
  R4 --> R5[R5 Extend with evidence]
```

R2 and R3 can run while waiting for AWS. The device trials in R2 need R1.

| Phase | Tasks |
| --- | --- |
| R0 | IMP-001, IMP-002, IMP-013, IMP-018, IMP-020, IMP-021 |
| R1 | IMP-003, IMP-004, IMP-005, IMP-030, IMP-031 |
| R2 | IMP-006, IMP-007, IMP-008, IMP-009, IMP-010, IMP-015, IMP-016 |
| R3 | IMP-011, IMP-012, IMP-017, IMP-022, IMP-023, IMP-024, IMP-025, IMP-026, IMP-028, IMP-029, IMP-032 |
| R4 | IMP-014, IMP-027, IMP-041, IMP-044, IMP-045 |
| R5 | IMP-019, IMP-033, IMP-034, IMP-035, IMP-036, IMP-037, IMP-038, IMP-039, IMP-040, IMP-042, IMP-043 |

## 3. Phases

### R0 · Correct configuration and request decisions

| | |
| --- | --- |
| Objective | The production configuration is right by construction, and slow external decisions are under way |
| Business justification | Without storage there is no proof of delivery. Legal and client answers take the longest |
| Technical scope | Storage mode and buckets, startup checks, post-deployment upload check |
| Affected modules | `shared`, `notification`, `tracking`, `masterdata`, `infra/bin`, `infra/tests` |
| Dependencies | None |
| Database changes | None |
| API changes | Read-only integration status |
| Testing | Startup tests with the generated server settings; script tests |
| Documentation | Runbook for deployment, tab 8, decision log |
| Acceptance criteria | 1. `prod` refuses to start with local storage. 2. A container started from the generated settings uploads and downloads a file. 3. Questions on pricing, legal fields, data location and SOS duty are sent, each with an owner |
| Definition of done | Merged with CI green; decisions tracked in `docs/plan/README.md` |

### R1 · Prove the platform

| | |
| --- | --- |
| Objective | A staging system that has been deployed, restored and loaded |
| Business justification | The client cannot rely on a recovery promise that was never tested |
| Technical scope | First AWS apply, deployment, restore drill, load test, migration job, second backup copy |
| Affected modules | `infra/`, `ops/`, `.github/workflows/` |
| Dependencies | R0; AWS account, domain and owner's time |
| Database changes | None; migrations move to their own job |
| API changes | None |
| Testing | Smoke test, restore check, k6, query plans on one year of data, rollback after a migration |
| Documentation | Results in `docs/runbooks/restore.md` and a load report |
| Acceptance criteria | 1. Staging runs a release from CI. 2. A restore is recorded with duration and data age, compared with RPO 15 minutes and RTO 4 hours. 3. Memory and response times are recorded under the expected load. 4. The app container has no owner password |
| Definition of done | All results are committed, and each deviation has a task |

### R2 · Reliable field data

| | |
| --- | --- |
| Objective | A driver's phone never blocks, and every record belongs to the right person |
| Business justification | Field data is the source of every status and statement |
| Technical scope | Per-event isolation, batch splitting, quarantine, queue owner, recovery, password screen, camera |
| Affected modules | `execution`, `dispatch`, `identity`, `apps/driver`, `apps/admin` |
| Dependencies | R0. Device trials also need R1 |
| Database changes | IndexedDB version 2; possibly one table for quarantined events |
| API changes | New reason code; reporting of quarantined events |
| Testing | T-02, T-03, T-04, T-09, T-10 and T-13 in [08](08-testing-and-quality-audit.md) |
| Documentation | Tab 5 (driver app), driver and dispatcher guides |
| Acceptance criteria | 1. With one permanently failing event among 50, the other 49 are processed. 2. A failing photo does not stop the following stops. 3. Events are never sent under another user. 4. A driver can always reach a state in which logout is possible. 5. Every driver's phone passes the trial list |
| Definition of done | Merged, deployed to staging, trial results recorded per phone |

### R3 · Dispatch and settlement integrity

| | |
| --- | --- |
| Objective | No silent disagreement between orders, trips and statements |
| Business justification | Statements are the client's income |
| Technical scope | Concurrency tests, locks, readiness check, discrepancies, correction rule, event replay, login protection |
| Affected modules | `dispatch`, `order`, `settlement`, `shared`, `identity`, `apps/admin` |
| Dependencies | IMP-017 first; the owner's answers on trip cancellation and corrections |
| Database changes | `settlement.period_discrepancies`, pending-correction projection |
| API changes | Readiness check, discrepancy list, event replay |
| Testing | T-05 to T-08 |
| Documentation | Tab 2 (rules), tab 3 (tables), tab 4 (events), decision log |
| Acceptance criteria | 1. Two parallel assignments of one truck always produce a warning for one of them. 2. A cancelled order never has an active task. 3. Closing with a pending correction needs an acknowledgement. 4. Data that arrives after closing creates a visible discrepancy. 5. An exhausted event can be replayed without SQL |
| Definition of done | Merged; each race test fails when its protection is removed |

### R4 · Pilot and go-live

| | |
| --- | --- |
| Objective | The company works with the system, first beside the current process, then alone |
| Business justification | Trust is built by comparing real statements |
| Technical scope | Data import, GPS adapter if available, map pin, production environment, pilot |
| Affected modules | `tracking`, `order`, `masterdata`, `infra/` |
| Dependencies | R1, R2 and R3; the decisions from R0 |
| Database changes | None expected |
| API changes | Only if the import needs one |
| Testing | A complete business cycle on staging, then a parallel run |
| Documentation | User guides, support contacts, incident runbook |
| Acceptance criteria | 1. Every must-have item in [11](11-production-readiness-checklist.md) is met or accepted in writing by the owner. 2. At least one full statement period matches the manual statement, or every difference is explained. 3. The SOS rehearsal reached the person on duty |
| Definition of done | The client confirms acceptance in writing |

### R5 · Extend with evidence

| | |
| --- | --- |
| Objective | Add what real use shows to be valuable |
| Business justification | Avoids building on assumptions |
| Technical scope | Pricing if approved, billable rules, accounting export, scope by branch, smaller improvements |
| Affected modules | `settlement`, `masterdata`, `identity`, others |
| Dependencies | R4; decision IMP-018 |
| Database changes | Price lists and amounts, only if pricing is approved |
| API changes | Additions only |
| Testing | Calculation tests with real contracts; comparison with past invoices |
| Documentation | New decisions and updated tabs |
| Acceptance criteria | Defined for each feature when it is approved. For pricing: a past period is reproduced to the exact amount |
| Definition of done | As in the project's own standard |

## 4. Critical path

```mermaid
flowchart LR
  I1[IMP-001 storage] --> I3[IMP-003 staging]
  I3 --> I4[IMP-004 restore]
  I3 --> I6[IMP-006 phones]
  I8[IMP-008 client queue] --> I7[IMP-007 server isolation]
  I7 --> I6
  I16[IMP-016 driver password screen] --> I15[IMP-015 server rule]
  I17[IMP-017 race tests] --> I22[IMP-022, IMP-024 locks]
  I4 & I6 & I22 & I12[IMP-011, IMP-012 closing] --> I45[IMP-045 pilot]
```

## 5. Risks to the plan

| Risk | Response |
| --- | --- |
| AWS account is delayed | Do R2 and R3 first; they do not need it |
| GPS provider gives no API | Go live with phone positions; accept in writing |
| Client insists on pricing before go-live | Keep R0–R3 unchanged and add pricing before R4; do not skip closing controls |
| Trials find unsupported phones | Replace the phone or speed up the store app (GAP-18) |
| A single engineer is unavailable | Runbooks and results from R1 let someone else operate the system |
