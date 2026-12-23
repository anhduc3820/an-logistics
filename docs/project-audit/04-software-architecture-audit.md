# 04 · Software Architecture Audit

## 1. Verdict

**Observation:** a modular monolith on one PostgreSQL database is the right architecture for this business, and it is implemented with more discipline than most. The weaknesses are in failure handling at the edges (phone, storage, deployment configuration), not in the structure.

| Quality | Assessment |
| --- | --- |
| Separation of concerns | Strong: domain code has no framework imports, and use cases are one class each |
| Modularity and dependency direction | Strong: checked by the build |
| Consistency under failure | Strong inside the server, weaker between phone and server |
| Maintainability | Good; a few very large classes |
| Scalability | Far above current need; unmeasured |
| Operability | Designed, not proven |

## 2. Backend

### 2.1 Structure

```mermaid
flowchart TB
  web[web: controllers] --> app[application: use cases, transactions]
  app --> dom[domain: rules, state machines]
  app --> inf[infrastructure: SQL, adapters]
  app -- writes in the same transaction --> ob[(outbox)]
  ob --> lis[listeners in other modules]
```

| Practice | Evidence | Assessment |
| --- | --- | --- |
| Modules expose one API class | `backend/src/main/java/vn/anlogistics/tms/order/OrderApi.java`, `backend/src/main/java/vn/anlogistics/tms/dispatch/DispatchApi.java` | Preserve |
| Cross-module data travels in events | `backend/src/main/java/vn/anlogistics/tms/shared/events/` | Preserve; it keeps settlement independent |
| One transaction per use case | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java:69` | Preserve |
| Explicit authorization marker on every use case | `@RequiresPermission`, checked by ArchUnit | Preserve |
| Time from an injected `Clock` | `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java:83` | Preserve |

### 2.2 Transactions and consistency

- Writers lock the aggregate row and check its version: `backend/src/main/java/vn/anlogistics/tms/dispatch/application/TripSupport.java:19-25`.
- Events are stored in the same transaction, delivered after commit, and retried up to ten times.
- Listeners record each processed event, so redelivery is harmless.
- **Weak point 1:** rules that span aggregates (a truck on two trips, an order being cancelled while planned) are checked without a shared lock ([AUD-13](07-security-and-reliability-audit.md#aud-13), [AUD-14](07-security-and-reliability-audit.md#aud-14)).
- **Weak point 2:** the period lock reaches other modules asynchronously, and events arriving in the meantime are dropped ([AUD-05](07-security-and-reliability-audit.md#aud-05)).
- **Weak point 3:** storage calls happen inside a transaction ([AUD-17](07-security-and-reliability-audit.md#aud-17)).

### 2.3 Errors, validation and logging

- Business errors are raised as `BusinessRuleViolation` and returned as RFC 9457 Problem Details with a stable code.
- Unknown JSON fields are refused. This is good for the admin API, but too strict for a batch from a phone, where one field fails 50 events ([AUD-03](07-security-and-reliability-audit.md#aud-03)).
- Logs are structured JSON with masking, and request identifiers are passed through.

### 2.4 Background jobs and caching

- Jobs use ShedLock, so several instances would not run them twice.
- The cache is optional: Redis timeouts are 500 ms and reads fall back to PostgreSQL (`backend/src/main/resources/application.yaml`).
- Personal and fast-changing data is not cached, by project rule.

### 2.5 Maintainability

`backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java` (1,245 lines) mixes trips, stops, tasks, assignments and period locks. **Recommendation:** split by table group when the file is next changed, not as a separate project ([TD-01](12-technical-debt-register.md)).

## 3. Frontend

### 3.1 Admin

| Aspect | Assessment |
| --- | --- |
| Structure | One folder per feature with its own texts |
| Server data | TanStack Query with narrow invalidation; no duplicate store |
| Types | Generated from the contract, so drift fails CI |
| Errors | Problem Details are mapped to messages; warnings can be acknowledged |
| Live updates | SSE is used only as a hint to refetch: `frontend/apps/admin/src/lib/liveStream.ts` |
| Routing | All pages are imported eagerly in `frontend/apps/admin/src/router.tsx:1-34`, so the first load contains every feature |
| Component size | `VehiclesPage.tsx`, `OrderFormPage.tsx` and `DriversPage.tsx` exceed 700 lines |

**Recommendation (P3):** measure the bundle first. If it is slow on the office connection, load feature pages on demand.

### 3.2 Driver

| Aspect | Assessment |
| --- | --- |
| Offline model | Correct: the event and its local effect are written in one IndexedDB transaction (`frontend/apps/driver/src/db/driverDb.ts:138-150`) |
| Concurrency between tabs | Web Locks with a fallback |
| Ordering | By device time, with SOS and location allowed to overtake |
| Failure handling | The main weakness: AUD-03 and AUD-04 |
| Privacy | Trips and contacts are cleared at logout and when another user logs in |
| Session expiry | A 401 returns to login and keeps the queue; the queue has no owner |

### 3.3 Accessibility and responsiveness

`docs/qa/` and `docs/kiem-thu/` contain manual reviews. No automated accessibility check was found. For office software with five users this is P3. In the driver app, large targets and readable text matter more and belong in the device trials (IMP-006).

## 4. Real-time architecture

| Channel | Use | Guarantee |
| --- | --- | --- |
| SSE `/api/v1/stream` | Admin screens | At most once; a hint only |
| Redis pub/sub | Fan-out between instances | At most once; local fallback |
| Driver event batch | Phone to server | At least once, idempotent, ordered per phone |
| Web Push, APNs | Server to phone | Best effort |
| Outbox | Between modules | At least once with idempotent listeners |

```mermaid
sequenceDiagram
  participant Phone
  participant API
  participant DB
  participant SSE as SSE hub
  participant Admin
  Phone->>API: events:batch (≤ 50, ordered)
  loop each event, own transaction
    API->>DB: insert event if new, apply to trip, write outbox
  end
  API-->>Phone: result per event
  API->>SSE: hint "trip changed"
  SSE-->>Admin: trip
  Admin->>API: refetch through REST
```

**Assessment**

- **Losing a hint is harmless.** The browser refetches everything after it reconnects.
- **Duplicates are harmless.** `eventId` is unique.
- **Order is kept per phone**, not between phones, which matches the domain.
- **Reconnection:** the emitter lives 30 minutes (`backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/SseHub.java:27`), after which the browser reconnects by itself.
- **WebSocket is not needed.** Traffic from the server is one-way.
- **Customer tracking** is a page that is refreshed, which is enough for this use.
- **Consumer of location data:** phone samples and device polling share the same tables and carry their source, so quality can be judged.

## 5. Infrastructure and scalability

| Topic | Assessment |
| --- | --- |
| Containers | Pinned images, memory limits, health checks: `infra/compose.yaml` |
| Configuration | Generated from SSM, but nothing checks that the result is complete ([AUD-01](07-security-and-reliability-audit.md#aud-01)) |
| Network | Only ports 80 and 443; shell access through Session Manager |
| Load balancing | None: one host. The app keeps no state, except for local storage in the faulty configuration |
| Releases | Checksummed bundle, health check, previous version kept |
| Downtime | A short interruption at each deployment; acceptable in the agreed 03:00–06:00 window |
| Backup | pgBackRest to S3, WAL archiving, disk snapshots; never restored ([AUD-02](07-security-and-reliability-audit.md#aud-02)) |
| Alarms | Disk, memory, failed events, Redis, rejected driver events, 5xx, WAL age, backup, GPS silence, health check: `infra/terraform/modules/tms-env/alarms.tf` |
| Tracing | Request identifiers in logs; no distributed tracing, and none is needed |

### Capacity (assumption, not measured)

At 20 trips a day and a phone sample at most once a minute from 7 to 30 phones, the load is below one request per second on average. **Potential risk:** the real limit is memory on a 4 GB machine shared by PostgreSQL, the app, Redis and Caddy, whose limits add up to about 3.1 GB. IMP-005 must confirm it.

### Scaling path

1. Move PostgreSQL to a managed service (a configuration change: `DB_URL`).
2. Run two app instances behind a load balancer. Sessions, job locks, rate limits and event fan-out already allow it.
3. Consider extracting a module only when a measured need or a separate team exists.

## 6. Decisions to preserve

- Modular monolith with verified boundaries.
- Outbox in PostgreSQL instead of a message broker.
- Append-only driver events, with state derived from them.
- Settlement with its own snapshots.
- Redis as an optional cache.
- Adapters with fakes for every external system.

## 7. Main recommendations

| Recommendation | Finding | Tasks |
| --- | --- | --- |
| Validate configuration at startup in production | AUD-01, AUD-06 | IMP-001, IMP-013 |
| Isolate failures per event, on both sides | AUD-03 | IMP-007, IMP-008, IMP-009 |
| Lock shared resources during planning | AUD-13, AUD-14 | IMP-022, IMP-024 |
| Make late data after closing visible | AUD-05 | IMP-012 |
| Move storage calls out of transactions | AUD-17 | IMP-027 |
