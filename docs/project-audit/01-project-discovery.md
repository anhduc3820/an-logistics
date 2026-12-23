# 01 · Project Discovery

Everything here is a **verified fact** at revision `b7704bb` unless labelled otherwise. Counts come from the file system and `git`; tests were counted, not run.

## 1. Repository structure

| Path | Purpose |
| --- | --- |
| `backend/` | Single Maven module: Java 25, Spring Boot 4.1, Spring Modulith 2.1 |
| `frontend/` | pnpm workspace: `apps/admin`, `apps/driver`, `packages/api-client`, `packages/domain`, `packages/ui`, `e2e/` |
| `api/openapi.yaml` | Generated REST contract, 154 operations |
| `infra/` | Terraform, Docker Compose, Caddyfile, deployment scripts, container and script tests |
| `ops/` | Seed data, `restore-check`, `perf` (k6 and `explain.sql`), `audit` |
| `mobile/android/` | Trusted Web Activity template for the driver app |
| `docs/` | Specification (tabs 00–11), decisions, plan, runbooks, QA reports, user guides |
| `.github/workflows/` | `pr.yml`, `main.yml`, `deploy-prod.yml`, `android-release.yml` |

The repository has 461 commits and 1,556 tracked files.

## 2. Technology stack

| Layer | Technology | Source |
| --- | --- | --- |
| Runtime | Java 25 (Corretto), virtual threads enabled | `backend/src/main/resources/application.yaml` |
| Persistence | PostgreSQL 18 with PostGIS 3.6, Flyway, `JdbcClient` | `backend/src/main/resources/db/migration/` |
| Authorization | jCasbin with a custom JDBC adapter | `docs/adr/`, `backend/src/main/java/vn/anlogistics/tms/identity/` |
| Cache and pub/sub | Redis, never a source of truth | ADR-20 |
| Events | Modulith outbox, `shared.event_publication` | `backend/src/main/resources/db/migration/V202612011200__shared_create_event_publication_processed_events.sql` |
| Admin UI | React 19, Vite 8, antd 6, TanStack Query and Router | `frontend/apps/admin/` |
| Driver app | React PWA, Workbox, Dexie (IndexedDB) | `frontend/apps/driver/` |
| Hosting (designed) | One EC2 instance with Docker Compose, plus S3 and Caddy | `infra/compose.yaml`, `infra/terraform/` |

## 3. Backend modules

| Module | Java files | Lines | Responsibility |
| --- | --- | --- | --- |
| `shared` | 128 | 4,391 | Events, outbox, idempotency, storage, SSE, errors |
| `identity` | 63 | 4,331 | Login, users, roles, consent, push subscriptions |
| `audit` | 10 | 387 | Append-only audit log |
| `settings` | 18 | 1,246 | Business parameters and reason codes |
| `notification` | 58 | 3,361 | In-app, push and email messages, customer tracking page |
| `masterdata` | 60 | 5,035 | Customers, contracts, locations, carriers, vehicle types |
| `fleet` | 52 | 4,272 | Vehicles, drivers, licences, compliance documents, leave |
| `order` | 50 | 6,021 | Orders, points, recurring orders, returns |
| `dispatch` | 85 | 10,102 | Trips, assignment, work items, corrections, transfers |
| `execution` | 57 | 5,373 | Driver events, shifts, proofs, issues, incidents, billable facts |
| `tracking` | 24 | 1,560 | Positions, distance, device mapping |
| `documents` | 13 | 861 | Return of original paperwork |
| `settlement` | 46 | 4,646 | Statement lines, periods, versions, exports |
| `reporting` | 18 | 1,427 | Operations and KPI reports |

Each module has the same layout: a public `<Module>Api`, then internal `web/`, `application/`, `domain/` and `infrastructure/`. The build checks the boundaries.

```mermaid
flowchart LR
  subgraph Clients
    A[Admin SPA]
    D[Driver PWA]
    C[Customer tracking page]
  end
  A & D & C --> CA[Caddy]
  CA --> APP[Spring Boot modular monolith]
  APP --> PG[(PostgreSQL + PostGIS)]
  APP --> R[(Redis: cache, pub/sub)]
  APP --> S3[(S3: proofs, exports)]
  D -- presigned PUT --> S3
  APP -. adapter .-> P[Web Push / APNs]
  APP -. adapter .-> M[SES email]
  APP -. adapter .-> G[Vietmap geocoding]
  APP -. no real adapter .-> T[GPS tracker provider]
```

## 4. Applications and users

| Application | Users | Evidence |
| --- | --- | --- |
| Admin web | Admin, Dispatcher, Accountant, Director | `frontend/apps/admin/src/router.tsx` |
| Driver PWA | Driver | `frontend/apps/driver/src/App.tsx` |
| Public tracking page `/t/{code}` | Consignee or customer, no login | `backend/src/main/java/vn/anlogistics/tms/notification/application/TrackingLinkResolver.java` |
| Public statement photo link `/p/{code}` | Customer accountant, no login | `backend/src/main/java/vn/anlogistics/tms/settlement/application/ResolvePhotoLinkUseCase.java` |

There is no customer application and no merchant portal.

## 5. Existing capabilities

- **Master data and fleet:** customers, consignees, contracts, locations, carriers, vehicle types, vehicles, drivers, leave, expiring documents.
- **Orders:** create, update, split, cancel, reschedule, return, recurring orders, Excel export.
- **Dispatch:** board, eligible vehicles and drivers, capacity and licence checks, dispatch, recall, transfer after a breakdown, outsourced trips, work items.
- **Driver:** offline trips, milestones, photos, signature, shortfall and failure, pallets, SOS, shifts, consent for location sharing.
- **Tracking:** last positions, phone samples, simulated tracker source, distance measurement.
- **Settlement:** statement lines, corrections with approval, close and reopen, version comparison, Excel and PDF export.
- **Notifications:** in-app, Web Push, APNs and email adapters, customer tracking link.
- **Platform:** 32 permission codes, five default roles, audit log, settings, reason codes.

[03-feature-gap-analysis.md](03-feature-gap-analysis.md) states how complete each one is.

## 6. External integrations

| Integration | Adapters in code | Default | State |
| --- | --- | --- | --- |
| Object storage | S3, local disk | **`local`** | See [AUD-01](07-security-and-reliability-audit.md#aud-01) |
| Geocoding | Vietmap, fake, none | `none` | API key outstanding |
| Push | Web Push, APNs, in-memory, none | `none` | Device trials outstanding |
| Email | SES, in-memory, none | `none` | Not run on AWS |
| GPS tracker | Simulated only | `none` | Provider API not available yet |
| Zalo ZNS | None | – | Waiting for the client's official account |
| Accounting (Misa AMIS) | None | – | Waiting for the import template |

Defaults: `backend/src/main/resources/application.yaml:65`, `:68`, `:73`, `:79`, `:94`.

## 7. Database

- One schema per module. The migration folder holds 59 entries, including repeatable `R__` files.
- `execution.event_locations` and `tracking.location_points` are partitioned by month.
- Triggers block changes to `driver_events`, `audit_log` and `statement_versions`.
- Details: [05](05-database-and-data-integrity-audit.md).

## 8. Deployment and pipeline

- **Design:** VPC with one public subnet, one EC2 instance with an Elastic IP, four containers (Caddy, app, PostgreSQL, Redis), three S3 buckets, SSM parameters, CloudWatch alarms.
- **PR pipeline** (`.github/workflows/pr.yml`): backend verify in two shards, contract check, frontend verify, secret and vulnerability scans, Terraform tests, container tests and Playwright on a real stack.
- **State:** `docs/plan/README.md` marks P03 as blocked. No AWS resource has been created.

## 9. Existing project documentation

The documentation is unusually complete, and the specification is treated as the source of truth. This audit reuses and does not replace the earlier reviews in `docs/danh-gia/` and `docs/qa/`. One drift was found: `CLAUDE.md` still says `/t/{code}` is not built, while the code exists ([AUD-26](07-security-and-reliability-audit.md#aud-26)).
