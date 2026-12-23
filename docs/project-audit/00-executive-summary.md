# 00 · Executive Summary

| | |
| --- | --- |
| Project | An Logistics TMS (Transport Management & Dispatch System) |
| Audited revision | `b7704bb9d3a42171a3de9c5d0bdb5cc60130a6e3` on `master`, 2026-12-22 |
| Method | Read-only inspection of code, migrations, infrastructure, CI and project documents |
| Not done | No build, test, load test, deployment or device trial was run for this audit (see [Limitations](#limitations)) |

## How to read these reports

| File | Content |
| --- | --- |
| [01-project-discovery.md](01-project-discovery.md) | What exists: modules, stack, sizes, integrations, deployment |
| [02-business-domain-audit.md](02-business-domain-audit.md) | Each business domain against what the code does |
| [03-feature-gap-analysis.md](03-feature-gap-analysis.md) | Status of every feature and gap details (`GAP-xx`) |
| [04-software-architecture-audit.md](04-software-architecture-audit.md) | Backend, frontend, real-time, infrastructure |
| [05-database-and-data-integrity-audit.md](05-database-and-data-integrity-audit.md) | Schema, transactions, race conditions |
| [06-api-and-integration-audit.md](06-api-and-integration-audit.md) | REST contract, sync protocol, external systems |
| [07-security-and-reliability-audit.md](07-security-and-reliability-audit.md) | **Master register of findings (`AUD-xx`)**, security, failure modes |
| [08-testing-and-quality-audit.md](08-testing-and-quality-audit.md) | Tests that exist, critical scenarios that are not tested |
| [09-target-architecture.md](09-target-architecture.md) | Target state and incremental migration |
| [10-implementation-roadmap.md](10-implementation-roadmap.md) | Phases R0–R5 |
| [11-production-readiness-checklist.md](11-production-readiness-checklist.md) | Go-live checklist |
| [12-technical-debt-register.md](12-technical-debt-register.md) | Debt items (`TD-xx`) |
| [13-implementation-backlog.md](13-implementation-backlog.md) | Tasks (`IMP-xxx`) |
| [14-business-scenario-validation.md](14-business-scenario-validation.md) | Second pass: real situations end to end, **register of new findings (`DR-xx`)** |
| [15-state-machine-review.md](15-state-machine-review.md) | Second pass: states, transitions, inconsistent combinations |
| [16-concurrency-and-consistency-review.md](16-concurrency-and-consistency-review.md) | Second pass: races, with SQL-level reproduction |
| [17-business-rules-review.md](17-business-rules-review.md) | Second pass: missing, duplicated and hardcoded rules |

Statements are labelled where it matters: **Verified fact** (read in code or config at the audited revision), **Observation** (architectural judgement), **Potential risk** (plausible, not reproduced), **Recommendation**, **Assumption**. `NEEDS_VERIFICATION` marks anything that static reading cannot settle.

Priorities: **P0** blocks production or carries severe risk · **P1** fix before production or scaling · **P2** efficiency, maintainability, less likely failures · **P3** optimisation.

## What the project actually is

The audit brief describes a "Lalamove-like" on-demand platform. **The repository is not that, and should not become that.** It is a private-fleet TMS for one Vietnamese transport company: 7 trucks (design headroom 20–30), one dispatcher, one yard, 12–20 trips a day, three regular customers, and five office and driver roles (`docs/00-tong-quan.md`, `docs/khao-sat/2026-12-quyet-dinh.md`).

There is no public sign-up, driver marketplace, wallet, commission, promotion or online payment, in code or in the specification. These capabilities are assessed as requested, but classed `NOT_APPLICABLE` when the business has no use for them, not counted as defects.

## Overall assessment

The engineering base is strong for a system of this size: enforced module boundaries, an outbox, append-only driver events, idempotent sync, immutable settlement versions, deny-by-default authorization, and a CI pipeline that runs end-to-end flows on a real stack. **The code is well ahead of the operational evidence.** Nothing has been deployed, no backup has been restored, and one configuration defect would stop photo proof from working on the first deployment.

| Area | Maturity | Why |
| --- | --- | --- |
| Domain model and business rules | High | 33 business rules, each with tests named after it ([08](08-testing-and-quality-audit.md)) |
| Architecture and modularity | High | 14 modules with build-time boundary checks ([04](04-software-architecture-audit.md)) |
| Order, dispatch and trip execution | High in code, unproven in the field | Real-device trials are still open |
| Offline synchronisation | Medium | Idempotent and ordered, but one bad item can block the queue |
| Settlement | Medium | Immutable versions, but closing does not check for unfinished work |
| Pricing and invoicing | Absent | Set aside by the owner; the client asked for it |
| Security | Medium–high | Good controls; password lifecycle and login hardening are incomplete |
| Infrastructure | Written, never applied | Terraform, runbooks and alarms exist; AWS has not been touched |
| Operations and recovery | Low | The restore drill table is empty (`docs/runbooks/restore.md`) |

**Production readiness: NOT READY.** The path is short and mostly concerns configuration, proof and a limited set of fixes, not a rewrite.

## Major risks and critical gaps

| ID | Priority | Finding | Consequence |
| --- | --- | --- | --- |
| [AUD-01](07-security-and-reliability-audit.md#aud-01) | **P0** | The AWS deployment never selects S3: storage defaults to the container's temporary directory | Phones cannot upload proof photos; exported files disappear with the container |
| [AUD-02](07-security-and-reliability-audit.md#aud-02) | **P0** | No environment has been deployed; no restore, load or device trial has been recorded | Recovery targets and field behaviour are unknown |
| [AUD-03](07-security-and-reliability-audit.md#aud-03) | P1 | One failing event or photo blocks every later event on that phone | Trips look frozen; milestones and proof do not reach the office |
| [AUD-04](07-security-and-reliability-audit.md#aud-04) | P1 | Rejected driver events have no way forward, and the queue does not record its owner | The driver cannot log out; events may be sent under another driver's account |
| [AUD-05](07-security-and-reliability-audit.md#aud-05) | P1 | A period can be closed over unfinished data, and late events are only logged | The closed statement and the trip data can disagree without anyone being told |
| [AUD-06](07-security-and-reliability-audit.md#aud-06) | P1 | Production can start with push, email, GPS and geocoding switched off, silently | Drivers get no trip alerts; the map shows no device positions |
| [AUD-07](07-security-and-reliability-audit.md#aud-07) | P1 | "Must change password" is only enforced by the admin screen; the driver app has no such screen | Drivers keep a password that an administrator knows |
| [AUD-08](07-security-and-reliability-audit.md#aud-08) | P1 | Races in assignment, closing and cancellation have no tests | Regressions in the most sensitive paths would go unnoticed |
| [AUD-09](07-security-and-reliability-audit.md#aud-09) | P1 | No pricing or invoicing, though the client expects it | Acceptance and adoption risk |
| [AUD-10](07-security-and-reliability-audit.md#aud-10) | P1 | Licence rules, waybill fields and data location are not legally confirmed | Wrong eligibility decisions or non-compliant documents |

The remaining findings, AUD-11 to AUD-28, are in [07](07-security-and-reliability-audit.md#master-findings-register).

The second pass added 22 findings. Three are P1: skipped stops strand their orders ([DR-01](14-business-scenario-validation.md#dr-01)), SOS outside a shift is discarded ([DR-02](14-business-scenario-validation.md#dr-02)), and a redelivery finished after closing never reaches the statement ([DR-03](14-business-scenario-validation.md#dr-03)).

## Top recommendations

1. **Fix the storage configuration first** (IMP-001, IMP-002). It is a few lines and makes every later trial meaningful.
2. **Apply staging and restore one backup** (IMP-003, IMP-004) before adding features.
3. **Make the driver queue impossible to jam** (IMP-007 to IMP-010).
4. **Add controls to period closing** (IMP-011, IMP-012), because statements are the financial output.
5. **Fail loudly when an integration is off** (IMP-013), and finish the password lifecycle (IMP-015, IMP-016).
6. **Test the races** (IMP-017), then close the two known windows (IMP-022, IMP-024).
7. **Get the client's written decisions** on pricing, data location, legal fields and night SOS duty (IMP-018, IMP-020, IMP-021).
8. **Keep the modular monolith.** At 12–20 trips a day there is no case for microservices, Kafka or Kubernetes ([09](09-target-architecture.md)).

## Limitations

- **Static audit.** No test was run. Statements that CI is green come from `docs/plan/README.md` and were not re-checked.
- **Races were found by reading** in the first pass. The second pass reproduced AUD-13, AUD-14 and the AUD-05 window at SQL level ([16](16-concurrency-and-consistency-review.md#reproduction-results)); IMP-017 still has to prove them in the application.
- **AWS behaviour is inferred** from Terraform, scripts and configuration, because no environment exists.
- **Every backend module was inspected, but not every line.** Depth was greatest in `dispatch`, `execution`, `settlement`, `identity` and `shared`; `masterdata`, `fleet`, `documents`, `audit` and `reporting` were reviewed more selectively. In the frontend, the sync engine, session handling, API client and routing were read closely; most admin screens were not.
- **Legal questions are flagged, not answered.** They need a qualified adviser.
