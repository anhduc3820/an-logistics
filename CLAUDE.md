# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Current state

As of 2026-12-14 the code for P00…P17 and P19 is merged into `master` (last: PR #90, all CI jobs green). P19's 04:00 business-day cutoff is provisional. The per-phase status and what is left for each lives in `docs/plan/README.md`; the Playwright flows run on a real stack in the PR CI job `e2e` (`infra/ci/e2e-stack.sh`, PR #87). Most open items need staging or devices (device trials, `ops/perf` measurements, k6, the restore drill, the production release). P03 is blocked: nothing has been planned or applied against AWS; the owner follows `docs/runbooks/aws-first-apply.md`. Per-customer photo retention is specified in Đ-51 (not built). The post-survey spec (Đ-46…Đ-51, ADR-27/28) rests on provisional decisions the client has not confirmed (`docs/khao-sat/2026-12-quyet-dinh.md`).

The dev machine has no Docker and no Terraform, so integration tests (`*IT`), Playwright and Terraform checks run only on CI, and the local compose stack has only been tried there. For the `tms-postgres` image only, Trivy blocks just the vulnerabilities that have a fix (owner, 2026-12-02; tab 7, Đ-33).

The repo holds the project specification in `docs/`, all written in Vietnamese, and the phased implementation plan in `docs/plan/` (see "Implementation plan and how to work" below):

- `docs/00-tong-quan.md` … `docs/11-adr.md` are the 11 spec tabs plus the overview, exported to Markdown on 2026-11-26 with every errata item merged in. They are **the source of truth for coding phase 1**. If something is unclear, look it up there; don't guess the business logic. Ask the user about open business points.
- `AGENTS.md` at the root is the short rule sheet for coding agents (tab 9 text, updated for Casbin and Maven).
- `docs/Bộ tài liệu phát triển – Hệ thống Quản lý & Điều phối Vận tải.pdf` is the original 91-page spec. It is now reference only; where it differs from the Markdown tabs, the tabs win.
- `docs/ke-hoach-phat-trien-du-an.pdf` is the 30-page client-facing plan (scope, the 71 feature codes across 3 phases, permission matrix, timeline, AWS cost).
- `docs/Bảng câu hỏi khảo sát … .xlsx` is the survey questionnaire for the client (68 questions, none answered yet as of 2026-11-26).
- `docs/bao-cao-cong-nghe.md` is the technology report: the stack per layer and, for each of the 40 features, the libraries and techniques that implement it. `docs/adr/` holds one file per ADR (ADR-01…ADR-28, all in the same template; process, statuses and template in `docs/adr/README.md`; index in `docs/11-adr.md`). ADR-01…17 come from the original spec; the owner decided 13 of them on 2026-11-27, and 4 still await trials (ADR-08 GPS API, ADR-15 geocoding provider, ADR-16 Web Push library, ADR-17 PDF library). ADR-18…21 are the owner's decisions (jCasbin, Maven + static frontend, Redis, Casbin JDBC adapter + Redis watcher). ADR-22 (cross-module data via copy or event), ADR-23 (four use-case markers) and ADR-24 (cross-module events live in `shared.events`) record Đ-24, Đ-25 and Đ-28. ADR-25 (owner, 2026-12-01) replaces the jCasbin `jdbc-adapter` of ADR-21 with an own `JdbcClient` adapter, because the library commits on its own. Never rewrite an ADR: add a new one, then mark the old one with `> Thay bởi …` and a history line.
- `docs/dinh-chinh-dac-ta.md` is the errata log (Đ-01…Đ-51; Đ-46…Đ-51 specify post-survey work not built yet, phases P19…P26). It records why each change was made, and it is still the only place for:
  - the DDL of the secondary tables (tab 3 links to it);
  - the default roles/permissions, reason codes and settings keys.
  When a decision changes, edit the tab and, if the reason is worth keeping, add a new Đ-xx entry.

The project is a Transport Management & Dispatch System (TMS) for An Logistics Vina, a fleet of 7 trucks (design headroom 20–30; Đ-46). Phase 1 covers 40 features (plus 4 pulled forward after the client survey, Đ-46) and 5 roles: Admin, Dispatcher, Accountant/Settlement, Directors and Driver.

Spec tabs: `00-tong-quan` Overview · `01-kien-truc` Architecture · `02-nghiep-vu` Domain, glossary & BR rules · `03-co-so-du-lieu` Database · `04-api-su-kien` API & events · `05-ung-dung-tai-xe` Driver PWA & sync · `06-tich-hop-ben-ngoai` External integrations · `07-bao-mat` Security & personal data · `08-ha-tang-van-hanh` Infra & ops · `09-quy-chuan-phat-trien` Dev standards & testing · `10-ke-hoach-dot` Sprint plan & traceability · `11-adr` ADRs.

If you ever need the PDF on Windows: `pdftotext` can't open the Unicode filename and outputs Latin-1 by default. Copy the PDF to an ASCII name first, then run `pdftotext -enc UTF-8 -layout in.pdf out.txt`.

## Implementation plan and how to work

The build-out is split into 18 phases, `P00`…`P17`, in `docs/plan/` (Vietnamese). `docs/plan/README.md` holds the status board, the dependency graph, the BR → phase map and every decision still waiting on the owner. Each phase file lists the doc sections to read first, the tasks (`Pxx-Tyy`, one PR each), the mandatory tests and the exit criteria.

- Start or resume work with `/tms-phase Pxx` (or `Pxx-Tyy`). The skill reads the plan and the listed docs, writes the detailed TDD plan into `docs/plan/chi-tiet/` once per phase, then runs task by task.
- Before writing any migration, entity, endpoint, event, permission marker or setting key, look it up again in `docs/` with the `tms-spec` skill (it maps each kind of fact to its tab and gives grep patterns). For questions that span several tabs, use the `spec-navigator` subagent, which answers with `docs/<file>.md:<line>` citations.
- Before each commit: run the `spec-reviewer` subagent on the branch diff and the `tms-done-check` skill.
- The plan only orders the work. If it disagrees with `docs/`, the docs win: stop, tell the user, then fix the plan. If the docs are silent, ask the user; once they decide, update the tab and add a new Đ-xx (or ADR) in the same PR.

## Commands (tab 9 as changed by ADR-19 / Đ-21 / Đ-30: Maven, not Gradle)

Toolchain: Corretto 25, Node ≥ 22.22.2, pnpm 12.23.0, Docker. See `README.md`.

```
cd backend && ./mvnw verify                 # compile, unit (Surefire), integration *IT (Failsafe, needs Docker), spotless:check, JaCoCo domain/ ≥90%
cd backend && ./mvnw verify -DskipITs       # same without Docker
./mvnw spotless:apply                       # format Java (LF line endings, .gitattributes)
cd frontend && pnpm i && pnpm verify        # pnpm verify = pnpm -r lint, typecheck, test, build in turn (Đ-30)
cd frontend && pnpm dev:admin               # or: pnpm dev:driver (base /driver/)
docker compose -f infra/compose.local.yaml --env-file infra/.env up -d   # PostGIS, Redis, RustFS (S3); copy infra/.env.example first
cd backend && ./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"  # needs the infra/.env variables in the shell
cd backend && ./mvnw verify && cd ../frontend && pnpm verify             # pre-done check
bash infra/tests/terraform-check.sh         # fmt, validate, terraform test with mock providers; no AWS account. Never terraform apply
```

Verified: `./mvnw verify -DskipITs` and `pnpm verify` pass locally (2026-11-28); the PR CI (`./mvnw -B verify` including `TmsApplicationIT` on real PostGIS + Redis, `pnpm verify`, gitleaks, Semgrep, Trivy) passed on PR #8 (2026-11-29) and on PR #24 (2026-12-02: 278 unit tests, 104 integration tests). Not yet verified: `infra/compose.local.yaml` and `spring-boot:run` with profile `local` (no Docker on the dev machine yet). `pnpm gen:api` regenerates `packages/api-client/src/generated/schema.d.ts`; CI fails if it differs. `api/openapi.yaml` is generated by `OpenApiExportIT`; without Docker, open a PR into `master` (CI runs only for those) and, when `./mvnw -B verify` passes there but the step "api/openapi.yaml khớp bản trong repo" fails, copy the file that step prints in the backend log. The four use-case markers live in `shared.security` since P02-T03a (see the Java conventions below).

## Planned architecture

- **Stack:** Java 25 (Corretto) with Spring Boot 4.1 and Spring Modulith 2.1. PostgreSQL 18 + PostGIS 3.6. Spring Data JPA for writes, JdbcClient/SQL for reads and reports, Flyway for migrations. The frontend is TypeScript, React 19, Vite 8 and antd 6. The driver PWA uses vite-plugin-pwa/Workbox and Dexie (IndexedDB). Maps use MapLibre GL with Vietnam PMTiles on S3; never use tile.openstreetmap.org. Infra is one EC2 t4g.medium (ARM) running Docker Compose with Caddy, the app, PostgreSQL + pgBackRest and Redis (cache only, ADR-20), plus S3, and GitHub Actions → ECR. Caddy routes `/api/*` and `/p/*` (plus `/t/*` from P22) to the app and serves the two SPAs.
- **Build:** the backend is a single Maven module (`pom.xml`, `./mvnw`, `spring-boot-starter-parent`). **Don't use Gradle** (ADR-19). Library versions are pinned in `pom.xml`. The frontend apps are React SPAs built to static files by Vite (no SSR, no Next.js) and served by Caddy (`/` admin, `/driver/` PWA); they are never embedded in the JAR.
- **Repo layout:** `backend/` (Maven), `frontend/` (pnpm workspace: `apps/admin`, `apps/driver`, `packages/api-client`, `packages/ui`, `packages/domain`), `api/openapi.yaml`, `infra/` (Terraform, compose, Caddyfile), `ops/` (seed, monthly-report, restore-check).
- **Modular monolith:** one JAR made of 14 modules (the PDF says 12 by mistake, see Đ-01) under `vn.anlogistics.tms.<module>`: shared, identity, audit, settings, notification, masterdata, fleet, order, dispatch, execution, tracking, documents, settlement, reporting. The allowed direct calls are the dependency table in `docs/01-kien-truc.md` (from Đ-24). Every module may read `settings`; `fleet → identity` is read-only. Anything else talks only through events. When a module needs another module's data that it may not call, copy the data at the time it happens or carry it in an event. Examples: customer proof rules are copied onto `StopTask` at dispatch time; trip distance comes from `tracking` via `TripDistanceMeasured`; consent reaches `execution` and `tracking` via `ConsentGranted`/`ConsentWithdrawn`. Never add a call or JOIN to get the data. `ApplicationModules.verify()` fails the build on a boundary violation.
  - Each module has the same layout: only `<Module>Api.java` is public. Events that cross modules are plain records in `vn.anlogistics.tms.shared.events.<publishing module>` (ADR-24), because Modulith counts listening to an event as a dependency and forbids cycles; only the owning module may create and publish them (ArchUnit). `web/`, `application/` (one use-case class per action, one transaction each, `@Transactional` only here), `domain/` (entities, state machines and BR rules, with no Spring imports) and `infrastructure/` are internal.
  - `settlement` never calls order/dispatch. It keeps its own copy of statement lines, built from the `OrderCompleted`, `StopTaskCompleted`, `TripCompleted`, `BillableFactsRecorded` and `CorrectionApplied` events, so a closed statement can't drift. Because settlement may not call back, these events carry a full snapshot of the statement data (Đ-07, Đ-08).
- **Events:** Spring Modulith outbox (`event_publication`), written in the same transaction as the change. Listeners use `@ApplicationModuleListener` and must be idempotent. The dispatcher screen gets live updates over SSE.
- **Driver data is append-only:** driver actions are immutable `DriverEvent`s with phone-generated UUIDv7 `eventId`s, and stop and trip state is derived from them. The offline-first PWA queues events and photos locally. Photos go straight to S3 via presigned PUT with SHA-256. Events are sent in batches of ≤50 ordered by `deviceTime`. A conflict becomes a `WorkItem`; it never overwrites.
- **Stateless app:** sessions (Spring Session JDBC), job locks (ShedLock + `@Scheduled`), events, rate-limit counters and authorization policy all live in PostgreSQL, so scaling out only needs configuration.
- **Redis (ADR-20):**
  - It is the main cache: Spring Cache + `RedisCacheManager` (Lettuce), `transactionAware()`, keys `tms:{env}:cache:{name}::{companyId}:{key}`. System-wide catalogs use `global` instead of `{companyId}`.
  - It is also the pub/sub channel between instances: `tms:{env}:authz:policy-changed` for the Casbin watcher and `tms:{env}:sse` for SSE fan-out. This replaces LISTEN/NOTIFY.
  - Redis runs without persistence and must never hold durable data, so the app must stay correct if Redis is flushed or down: fall back to PostgreSQL.
  - Never cache personal data (names, phones, driver locations) or fast-changing data (dispatch board, vehicle positions).
- **External systems go through adapters with fakes:** GPS tracker provider, geocoding (Google/Vietmap/Goong, not chosen yet), Web Push, storage.
- **Config:** environment variables for infra. Business parameters (radii, thresholds, time windows) and reason catalogs live in the settings tables. Never hardcode them.

## Conventions that must be followed

- **Naming:** the English names from the tab 2 glossary are mandatory in code, tables and APIs (e.g. Order, OrderPoint, Trip, Stop, StopTask, WorkItem, Shift, DriverEvent, Proof, StopIssue, Incident, BillableFact, Carrier, Party, Location). Don't invent synonyms. Docs are in Vietnamese; code is in English.
- **IDs:** use the feature codes (PLT-01, ORD-01, DSP-02…), business rules (BR-xx), NFR-xx and ADR-xx in branches, commits and test names. Branches look like `feat/DSP-02-assign-checks`. Commits follow Conventional Commits and include the code, e.g. `feat(dispatch): DSP-02 … (BR-07)`. Keep PRs to one purpose and under ~400 changed lines. Changing a technical decision needs a new ADR, and adding new infra also needs an ADR.
- **Java:** records for DTOs, commands, events and VOs. Sealed interfaces for multi-shape results. No Lombok. JSpecify `@NullMarked`. Classes are package-private by default. Use constructor injection. Get time from an injected `Clock` (never `Instant.now()`); store UTC; business dates use `Asia/Ho_Chi_Minh`. Raise `BusinessRuleViolation(code, details)`, which becomes RFC 9457 Problem Details. Spotless enforces palantir-java-format. Authorization uses **jCasbin** (ADR-18, Đ-20), not `@PreAuthorize`.
  - Policy is stored in `identity.casbin_rule`, the single source of truth (ADR-21, Đ-23), read and written through an own `JdbcClient` adapter so writes join the use case transaction (ADR-25; never add `org.casbin:jdbc-adapter`). There are no `role_permissions` or `user_roles` tables.
  - Only `identity` use cases write the policy, in the same transaction as the audit log and the `authz_policy_version` bump.
  - Never mutate the in-memory enforcer before commit. After commit, reload and publish via the Redis watcher; every instance also re-checks `authz_policy_version` every 60 s.
  - Every use case carries exactly one of four markers, checked by ArchUnit (Đ-25):
    - `@RequiresPermission(Permission.X)` or `anyOf = {…}`: Casbin decides, by permission code, never by role name;
    - `@AuthenticatedOnly`: any logged-in user;
    - `@PublicEndpoint`: no login, must be rate-limited;
    - `@SystemOnly`: background jobs and event listeners only.
  - What ArchUnit treats as a use case (`UseCaseRules`, Đ-32): every `@Scheduled` and `@ApplicationModuleListener` method (these must be `@SystemOnly`; the thread runs as `Actor.system()` when nobody is logged in), and every non-private method in `..application..` that is public in a `*UseCase` class or opens a transaction. Exempt: `MANDATORY` transactions and the technical services in `shared`. ArchUnit also blocks every way around the proxy: marked methods are concrete, non-private, non-static, non-final and never called from their own class; background methods are never called directly; `web/` calls application beans only through marked methods, never `@SystemOnly`, and never touches `infrastructure/` or JDBC.
  - `SYSTEM` is not a Casbin role and has no rows in `casbin_rule`.
  - Every REST handler declares the use case it calls with `@UseCaseEndpoint(XxxUseCase.class)` (`shared.security`); springdoc publishes that use case's marker as `x-permission` in `api/openapi.yaml` (`public`, `authenticated` or `{allOf, anyOf}`).
  - Spring Security only authenticates. Row visibility (BR-19 driver's own trips → 404, branch scope) is enforced in SQL via `AccessScope`, not in Casbin.
- **DB:** one schema per module (`order` uses schema `ordering`). Tables are plural snake_case. PKs are app-generated `uuid` v7. Every editable business table has `company_id`, `created_*`, `updated_*` and `version` (optimistic lock → 409 `VERSION_CONFLICT`). Library tables are the exception: `casbin_rule`, `shedlock`, `spring_session*`, `event_publication`, `flyway_schema_history`. Use `timestamptz`. Enums are `text` + CHECK, never PG enums. Measures are `numeric`, never float. Coordinates are `geography(Point,4326)`. Catalogs are archived via `archived_at`, and transactional rows are never deleted. No cross-schema FKs or JOINs; the only exception is reporting reading through read-only views. Never edit a committed migration; split breaking changes into two steps. Never UPDATE/DELETE `driver_events`, `audit_log` or `statement_versions`.
- **API:** REST at `/api/v1`, with plural kebab-case paths. The only paths outside `/api` are the public statement photo link `/p/{code}` (Đ-25) and the order tracking page `/t/{code}` (Đ-47, not built yet). State changes are `POST /…/{verb}` (e.g. `/cancel`, `/dispatch`), not PATCH. Driver endpoints live under `/api/v1/driver/`. Fields are camelCase and enums UPPER_SNAKE. Creating POSTs take an `Idempotency-Key`. v1 changes are additive only, and oasdiff runs in CI. `api/openapi.yaml` is generated by springdoc and must be committed with the change. The frontend calls the API only through `packages/api-client` (openapi-typescript + openapi-fetch).
- **Frontend:** strict TS, no `any`, no `dangerouslySetInnerHTML`. Server data goes through TanStack Query, not copied into local state. Forms use React Hook Form + Zod. UI strings go in each feature's `vi.ts` and status labels come from `packages/domain`, never hardcoded in JSX. Format dates as `dd/MM/yyyy HH:mm` in Vietnam time, and numbers the Vietnamese way (`8.450,5 kg`).
- **Never log** phone numbers, coordinates, passwords or tokens.
- **Tests:** every BR has at least one passing and one violating test, with the code in the name (`BR07_blocksOverCapacity`). `domain/` line coverage must be ≥90%. Use jqwik property tests for the execution sync/state machine. Integration tests run on real PostGIS (Testcontainers `postgis/postgis:18-3.6`, `ddl-auto=validate`) and a real Redis container. The multi-instance Casbin tests in ADR-21 are mandatory. Every endpoint gets a permission test for every role (5 roles × 32 permission codes). Playwright covers the 10 mandatory end-to-end flows listed in tab 9.
- **Done means:** the openapi.yaml, the migration and the related docs tab are updated in the same PR, and every BR and every permission is tested.
