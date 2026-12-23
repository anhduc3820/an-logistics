# 11 · Production Readiness Checklist

**Current verdict: NOT READY.** State at revision `b7704bb`.

| Mark | Meaning |
| --- | --- |
| ✅ | Present in code or documents, by inspection |
| ⚠️ | Partly present or unproven |
| ❌ | Missing or defective |

**Must** = go-live gate. **Should** = fix soon, or accept in writing.

## 1. Business

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Scope and provisional decisions confirmed in writing | Must | ❌ | `docs/khao-sat/2026-12-quyet-dinh.md`, IMP-018 |
| Decision on pricing | Must | ❌ | AUD-09, IMP-018 |
| Licence rules and waybill checked against the law | Must | ❌ | AUD-10, IMP-020 |
| Consent to host data in Singapore | Must | ❌ | AUD-10, IMP-020 |
| Night SOS duty assigned and rehearsed | Must | ❌ | AUD-11, IMP-021 |
| Statement template approved | Must | ⚠️ | `docs/mau-bang-ke/` holds samples |
| User guides per role | Must | ✅ | `docs/huong-dan/` |
| Parallel run on one full period | Must | ❌ | IMP-045 |
| Real master data imported and checked | Must | ❌ | GAP-25, IMP-044 |

## 2. Backend

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| State machines and rules enforced on the server | Must | ✅ | [04](04-software-architecture-audit.md) |
| One bad driver event cannot block a batch | Must | ❌ | AUD-03, IMP-007 |
| Closing checks unfinished data | Must | ❌ | AUD-05, IMP-011, IMP-012 |
| Production refuses unsafe configuration | Must | ❌ | AUD-01, AUD-06, IMP-001, IMP-013 |
| Failed events can be replayed | Should | ❌ | AUD-18, IMP-028 |
| Resource locks in dispatch | Should | ❌ | AUD-13, AUD-14, IMP-022, IMP-024 |
| Timeouts on external calls | Should | ⚠️ | AUD-17, IMP-027 |

## 3. Frontend

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Driver queue survives permanent failures | Must | ❌ | AUD-03, IMP-008, IMP-009 |
| Queued events belong to their author | Must | ❌ | AUD-04, IMP-010 |
| Camera works on every driver's phone | Must | ⚠️ | AUD-12, IMP-006 |
| Driver can change the password | Must | ❌ | AUD-07, IMP-016 |
| Admin app handles conflicts and lost connection | Must | ✅ | `frontend/apps/admin/src/lib/liveStream.ts` |
| Trips without a planned start can be corrected | Should | ❌ | AUD-22, IMP-032 |

## 4. Database

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Constraints for the main rules | Must | ✅ | [05](05-database-and-data-integrity-audit.md) |
| Append-only tables protected | Must | ✅ | AUD-20 limits this |
| Migrations tested on production-size data | Should | ❌ | IMP-005 |
| Slow queries examined | Should | ❌ | `ops/perf/explain.sql`, IMP-005 |
| Owner password separate from the app | Should | ❌ | AUD-20, IMP-030 |

## 5. Security

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Permissions on every operation, tested per role | Must | ✅ | `backend/src/test/java/vn/anlogistics/tms/EndpointPermissionIT.java` |
| First password must be changed | Must | ❌ | AUD-07, IMP-015 |
| Secrets outside the repository | Must | ✅ | SSM; gitleaks in CI |
| Transport and browser security headers | Must | ✅ | `infra/Caddyfile` |
| Location consent and retention | Must | ✅ | Periods need legal confirmation |
| Protection against login lock-out abuse | Should | ❌ | AUD-19, IMP-029 |
| Independent penetration test | Should | ❌ | None found |

## 6. Infrastructure

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Staging and production created | Must | ❌ | AUD-02, IMP-003 |
| Object storage in use | Must | ❌ | AUD-01, IMP-001 |
| Repeatable deployment with rollback | Must | ⚠️ | Scripts exist, never run on AWS |
| Domain, TLS and email identity | Must | ❌ | `docs/runbooks/aws-first-apply.md` |
| Map tiles published | Must | ❌ | Open item in `docs/plan/README.md` |
| Capacity measured | Should | ❌ | IMP-005 |

## 7. Monitoring

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Alarms defined | Must | ✅ | `infra/terraform/modules/tms-env/alarms.tf` |
| Alarms reach a named person, tested | Must | ❌ | IMP-003 |
| Integration state visible | Must | ❌ | AUD-06, IMP-013 |
| Quarantined driver events visible | Must | ❌ | IMP-010 |

## 8. Testing

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Unit, integration and end-to-end suites | Must | ✅ | Pass state documented, not re-run |
| Production configuration tested | Must | ❌ | T-01 in [08](08-testing-and-quality-audit.md) |
| Permanent sync failures tested | Must | ❌ | T-02, T-03, T-04 |
| Race tests | Must | ❌ | AUD-08, IMP-017 |
| Real phone trials | Must | ❌ | IMP-006 |
| Load test | Should | ❌ | IMP-005 |

## 9. Operations

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Runbooks for deployment, restore and security incidents | Must | ✅ | `docs/runbooks/` |
| Named person for incidents, with a substitute | Must | ❌ | Not found in the documents |
| Paper procedure when the system is down | Must | ❌ | Not found; later entry of trip data exists in the app |
| Maintenance window agreed | Should | ✅ | 03:00–06:00, provisional |

## 10. Disaster recovery

| Item | Level | State | Reference |
| --- | --- | --- | --- |
| Backups configured | Must | ⚠️ | Designed, never run |
| Restore rehearsed within RTO and RPO | Must | ❌ | AUD-02, IMP-004 |
| Recovery of the host from code | Must | ❌ | Only described in runbooks |
| Backup copy outside the account | Should | ❌ | AUD-21, IMP-031 |
| Photos recoverable after a mistaken deletion | Should | ⚠️ | Versioning keeps old versions for 30 days |

## 11. Go/no-go rule

Go live only if every **Must** item is ✅, or the owner has accepted the exception in writing with an end date. AUD-01, the restore rehearsal and the SOS duty should not be accepted as exceptions.
