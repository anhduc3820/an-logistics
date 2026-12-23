# 16 · Concurrency and Consistency Review

Second-pass review of revision `b7704bb`. The first pass found races by reading ([05](05-database-and-data-integrity-audit.md), AUD-08, AUD-13, AUD-14). This pass ran the most important ones. Finding IDs `DR-xx` are registered in [14](14-business-scenario-validation.md#register-of-new-findings).

## Summary

- The core is well protected: trip rows are locked, driver events are idempotent, period changes are serialised, and unique indexes back the key rules.
- Three races were **reproduced at SQL level**: double assignment (AUD-13), cancel during planning (AUD-14) and lost recalculation (DR-09).
- All three have small fixes inside PostgreSQL. No new technology is needed.
- At one dispatcher and 12–20 trips a day these races are rare. They matter because nothing reports them when they happen.

## Reproduction results

**Setup.** A throwaway PostgreSQL 18 + PostGIS container was loaded with the repository's own migrations, without errors. Parallel `psql` sessions ran the statements used by the code, or reduced equivalents, with pauses to force the overlap. The container was then removed.

**Limits.** This proves what the database allows. It does not run the Java code, and the pauses make rare timings certain. IMP-017 should turn these cases into application tests.

| Run | Situation | Observed | Meaning |
| --- | --- | --- | --- |
| R1 | Two draft trips with overlapping hours take the same truck and driver | Both busy checks returned `none`; two open trips hold the truck | AUD-13 confirmed |
| R1b | Same, with an advisory lock before the check | The second session saw the truck and driver as busy | The fix makes the conflict visible |
| R2 | Order cancelled while a trip is being planned | The cancel search found 0 open trips; final state: order `CANCELLED`, task `PENDING`, trip `DRAFT` | AUD-14 confirmed |
| R3 | Trip completed with a skipped stop | 1 active task, 0 open trips; a new plan failed on `uq_stop_tasks_active` | DR-01, database part |
| R4a | Two recalculations of one trip; the first commits first | Trip 108 km, execution 108 km, **statement 105 km** | DR-09 |
| R4b | Same; the second commits first | Trip 108 km, **execution 105 km**, statement 108 km | DR-09 |
| R4c | Same, with a lock on the trip row | All three show 108 km, revisions 2 then 3 | The fix works |
| R5 | Period closed, lock event not yet processed | Period `CLOSED`, trip not locked | AUD-05 window confirmed |
| R6 | Four parallel shift openings | One open shift | Protection works |

R1b shows only that the second session sees the conflict. The script did not act on it; whether to warn or refuse is a business decision (IMP-023).

## What protects the data today

| Mechanism | Where | Assessment |
| --- | --- | --- |
| Isolation | PostgreSQL default, `READ COMMITTED`; no override found | Right choice, but every "check, then write" needs a lock or constraint |
| Pessimistic lock on the trip | Driver events and office commands (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/DriverStopActions.java:582-593`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripSupport.java`) | Strong; also serialises duplicate task results |
| Pessimistic lock on the order | Cancel, reschedule, status updates | Strong inside `order`; planning does not take it (AUD-14) |
| Optimistic lock | `version` on office edits → 409 | Strong; protects one row, not a rule across rows |
| Advisory lock per company | Period changes (`backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java:95-96`) | Strong and simple |
| Unique indexes | Active task per point, open shift per driver, line per order, event ID | Strong; the last line of defence |
| Scheduled jobs | ShedLock | Strong |
| Module events | Outbox plus `ProcessedEventRegistry` | At-least-once, processed once per listener. **Order between events is not guaranteed** |

## Requested topics

| Topic | Verdict |
| --- | --- |
| Race conditions | Three open: AUD-13, AUD-14, DR-09, plus the closing window in AUD-05 |
| Duplicate requests | Safe for driver events. Office creation uses `Idempotency-Key` (AUD-23 for the stuck key) |
| Concurrent updates | Safe on one trip or order |
| Duplicate dispatch assignment | One order twice: blocked by index. One truck twice: possible, AUD-13 |
| Duplicate payment processing | `NOT_APPLICABLE`: no payment ([15](15-state-machine-review.md#payment-refund-and-wallet)) |
| Wallet balance consistency | `NOT_APPLICABLE`: no balance. Statement totals are the closest figure: DR-09, DR-03 |
| Event processing consistency | Safe for repeats; not for two different events that rebuild the same data (DR-09) |

## Findings

### DR-09
**Two recalculations of one trip lose a result (P2)**

**Evidence.** `CorrectionAppliedListener` and `TripDistanceListener` both read the highest revision, add one and write (`backend/src/main/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListener.java:68-102`, `backend/src/main/java/vn/anlogistics/tms/execution/application/TripDistanceListener.java:73-91`). Neither locks. `upsert` overwrites whatever is there (`backend/src/main/java/vn/anlogistics/tms/execution/infrastructure/BillableFactStore.java:57-64`). Settlement ignores an equal revision (`backend/src/main/java/vn/anlogistics/tms/settlement/infrastructure/StatementStore.java:462-480`).

**Reproducible scenario**

1. A completed trip has facts at revision 1: 100 km.
2. The dispatcher corrects the end km twice in quick succession, or corrects it while the GPS distance is arriving.
3. Both listeners read revision 1 and both compute revision 2.
4. Settlement accepts whichever arrives first and discards the other as a repeat.

Result: trip, billable facts and statement disagree, with no error. The next correction of that trip repairs it by accident.

**Mitigation**

1. At the start of both listeners, take a transaction lock on the trip, **before** reading the trip and its facts. `pg_advisory_xact_lock` on a trip-based key fits the module boundary, because `execution` may not lock a `dispatch` table. It is the pattern already used for periods.
2. Move the shared "read, calculate, write, publish" steps into one component. The two copies are also DR-21.
3. As a safety net, add `where execution.billable_facts.revision < excluded.revision` to the upsert and fail when nothing was updated, so the outbox retries.
4. Integration test with two parallel listeners, asserting equal km in all three places.

Size: S–M.

### AUD-13 · Double assignment (P2, now reproduced)

**Reproducible scenario.** Two browser tabs assign truck A to trips with overlapping hours. Each transaction locks only its own trip. `busyResources` reads committed rows (`backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java:563-580`), so neither sees the other.

**Mitigation (IMP-022).** As planned in [13](13-implementation-backlog.md): transaction advisory locks for the vehicle, trailer and driver, in sorted order, before `busyResources`. Run R1b used one shared lock. One lock per company would also be enough for a single dispatcher, and it cannot deadlock. Then show the warning at dispatch too (IMP-023).

A database exclusion constraint would be stronger, but BR-09 deliberately allows overlaps with a warning, so it would break the rule.

### AUD-14 · Cancel during planning (P2, now reproduced)

**Reproducible scenario**

1. The dispatcher saves a trip with order X. Planning reads X as `UNASSIGNED` (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java:62-89`).
2. X is cancelled and committed. The cancel listener finds no open trip.
3. The trip commits with an active task for a cancelled order.

The first pass rated this a potential risk. The database permits it, and dispatch does not stop it: neither the eligibility check nor the copying of proof rules reads the order status (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignmentCheck.java:121-164`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripPlanning.java:136-166`). The truck can be sent for a cancelled order.

**Mitigation (IMP-024).** Through `OrderApi`, lock the selected order rows with `for share`, in ID order, and check the status after locking. Cancel already uses `for update`, so the two then wait for each other: either planning sees `CANCELLED`, or the listener finds the trip. As a second guard, re-check order status when dispatching.

### AUD-05 · Correction inside the closing window (P1, window confirmed)

**Reproducible scenario.** Closing commits, and the trip lock follows through an event (`backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchPeriodLockListener.java:29-36`). Until it runs, normally well under a second but longer when the outbox retries, a correction is accepted. Settlement then skips it, because the period is closed.

**Mitigation.** The delay is a consequence of the module boundary and need not be removed. Handle the late arrival visibly instead: IMP-012 should also cover corrections, opening a work item for the accountant. A synchronous call from `settlement` to `dispatch` would break the architecture rule for little gain.

### DR-14
**Concurrent duplicate SOS (P3, potential risk)**

The incident handler publishes `SosRaised` with a new incident ID, while the incident row is written only if the driver event was newly inserted (`backend/src/main/java/vn/anlogistics/tms/execution/application/IncidentEventHandler.java:101-136`). Sequential repeats are caught earlier by the event ID. If the same event is sent twice **at the same moment**, both may pass that check; the loser would then publish an alert for an incident that does not exist.

**Reproducible scenario (not run).** Send one SOS batch from two connections in parallel, as a phone may do after a timeout. Expected: one incident. Risk: two alerts, one with a dead link.

**Mitigation.** Publish the event inside the "after persist" step, next to the insert. A duplicate alert is far less harmful than a missing one, hence P3. Size: S.

## Consistency between modules

Each module keeps its own copy of shared facts, by design (ADR-22). A copy can fall behind, so the useful question is who notices.

| Copy | Kept by | If it falls behind |
| --- | --- | --- |
| Order point status | `StopTaskChanged` | Older events are ignored by time; DR-01 shows a missing event |
| Statement line | Snapshot events | After closing: log only (AUD-05, DR-03) |
| Trip facts | `BillableFactsRecorded` | DR-09, silent |
| Period lock on trips | `PeriodClosed` | R5, short |

**Recommendation: one nightly consistency check.** A read-only job that reports, through a work item:

1. `PENDING` tasks on `COMPLETED` or `CANCELLED` trips;
2. `CANCELLED` orders with an active task;
3. unfinished orders on no open trip, not waiting, and with no open work item;
4. trips whose km differs between dispatch, execution and an open statement;
5. open trips that share a truck or driver at the same time.

It covers every finding above, including causes not yet known. Modules may not join each other's tables, so place it in `reporting`, which may read through views. Size: M.

## Priorities

| Order | Work | Reason |
| --- | --- | --- |
| 1 | IMP-017 with R1, R2, R4 and R5 as application tests | Proves the fixes |
| 2 | IMP-022, IMP-024, DR-09 | Three small locks |
| 3 | IMP-012, including late corrections | Makes unavoidable delay visible |
| 4 | Nightly consistency check | Catches the rest |
| 5 | DR-14 | Low harm |

**Not recommended:** `SERIALIZABLE` isolation everywhere (needs retry logic in every use case), Redis locks (Redis may be flushed at any time, ADR-20), or a message broker (would not solve any case above).
