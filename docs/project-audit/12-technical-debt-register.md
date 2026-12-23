# 12 · Technical Debt Register

Debt here means a choice that makes future work slower or riskier. Defects are in [07](07-security-and-reliability-audit.md#master-findings-register); when an item is both, the finding is named.

Severity: **High** hurts now or at go-live · **Medium** grows with each change · **Low** acceptable for a long time.

| ID | Debt | Severity | Location | Impact | Remediation | Task |
| --- | --- | --- | --- | --- | --- | --- |
| TD-01 | Very large SQL and use-case classes | Medium | `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java` (1,245 lines), `backend/src/main/java/vn/anlogistics/tms/order/infrastructure/OrderStore.java` (837), `backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java` (627), `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java` (611) | Hard to review; unrelated changes meet in one file | Split by table group when next changed; no behaviour change (AUD-25) | IMP-034 |
| TD-02 | Very large admin pages | Medium | `frontend/apps/admin/src/features/fleet/VehiclesPage.tsx` (777), `frontend/apps/admin/src/features/orders/OrderFormPage.tsx` (713), `frontend/apps/admin/src/features/fleet/DriversPage.tsx` (704) | Slow to change and to test | Extract forms and dialogs (AUD-25) | IMP-034 |
| TD-03 | Configuration defaults meant for development | High | `backend/src/main/resources/application.yaml:65-101` | Production can run in the wrong mode without an error (AUD-01, AUD-06) | Explicit values and startup checks | IMP-001, IMP-013 |
| TD-04 | Unused or ignored storage settings | Low | `bucket-static` in `backend/src/main/resources/application-aws.yaml` has no field in `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageProperties.java`; no code uses the `DOCUMENTS` bucket | Misleads the reader; hid AUD-01 | Remove, or use | IMP-001 |
| TD-05 | Tests start the app differently from production | High | `infra/ci/e2e-stack.sh:81-91`, `infra/tests/app-smoke.test.sh:38-46` | Configuration errors pass CI | Start one test from the output of `render-env.sh` | IMP-002 |
| TD-06 | No concurrency tests | High | `backend/src/test/java/vn/anlogistics/tms/` | Locks can be removed unnoticed (AUD-08) | Small deterministic suite | IMP-017 |
| TD-07 | Migrations run inside the app | Medium | `infra/bin/render-env.sh:82`, `backend/src/main/resources/application-aws.yaml` | Owner password in the app; longer downtime (AUD-20) | One-shot migration job | IMP-030 |
| TD-08 | Storage access inside transactions | Medium | `backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/ProofObjectVerifier.java:40-51` | Connections depend on S3 speed (AUD-17) | Check before the transaction | IMP-027 |
| TD-09 | Queue schema without owner or failure state | High | `frontend/apps/driver/src/db/driverDb.ts:40-54` | No recovery, wrong attribution (AUD-04) | IndexedDB version 2 | IMP-010 |
| TD-10 | `retryCount` is written but never used | Low | `frontend/apps/driver/src/sync/syncEngine.ts:237` | Suggests a protection that does not exist (AUD-03) | Use it for back-off and quarantine | IMP-008 |
| TD-11 | Period lock is eventually consistent | Medium | `backend/src/main/java/vn/anlogistics/tms/order/application/OrderPeriodLockListener.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchPeriodLockListener.java` | Short window for edits after closing (AUD-05) | Accept, and record discrepancies | IMP-012 |
| TD-12 | No frontend coverage gate | Low | `frontend/` | Coverage can fall unnoticed (AUD-27) | Threshold at the current level for sync and forms | IMP-036 |
| TD-13 | Very large PRs | Medium | Recorded in `docs/danh-gia/2026-12-13-danh-gia-tong-the.md` | Superficial review (AUD-27) | One task per PR, as the project's rule says | IMP-036 |
| TD-14 | Guidance out of date | Low | `CLAUDE.md` | Agents act on wrong facts (AUD-26) | Update with the next change; add to the done check | IMP-035 |
| TD-15 | Provisional business decisions in code | Medium | `docs/khao-sat/2026-12-quyet-dinh.md`, for example the 04:00 cutoff in `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java:78` | Rework if the client disagrees | Written confirmation; keep values as settings | IMP-018 |
| TD-16 | Branch scope deferred | Low | `backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java:46` | Wider change later (AUD-24) | Before the second branch | IMP-037 |
| TD-17 | All admin pages in the first load | Low | `frontend/apps/admin/src/router.tsx:1-34` | Slower first load; not measured | Measure, then split by route | IMP-036 |
| TD-18 | Idempotency records without a lease | Low | `backend/src/main/java/vn/anlogistics/tms/shared/web/IdempotencyFilter.java:82-125` | Rare stuck request (AUD-23) | Short lease for work in progress | IMP-033 |
| TD-19 | Session identifiers in clear text | Low | `backend/src/main/resources/db/migration/V202612040900__shared_create_session_and_rate_limit.sql:33` | Exposure through a backup (AUD-28) | Store a hash | IMP-038 |

## Order of repayment

1. **Before go-live:** TD-03, TD-05, TD-06, TD-09, TD-10, TD-11, TD-15.
2. **With the first production release:** TD-04, TD-07.
3. **When the code is touched:** TD-01, TD-02, TD-08, TD-12, TD-13, TD-14.
4. **When the trigger occurs:** TD-16, TD-17, TD-18, TD-19.

## Not debt

These choices may look like shortcuts but are deliberate and suitable:

- one application and one database instead of services;
- no foreign keys between modules, replaced by events and snapshots;
- one server at the current size;
- schedule overlap as a warning, not a block;
- hand-written SQL with `JdbcClient`.
