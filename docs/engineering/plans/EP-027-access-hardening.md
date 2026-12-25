# EP-027 - Additional protection of access and requests

## Metadata

- ID: EP-027
- Status: IMPLEMENTED
- Created: 2026-12-22
- Updated: 2026-12-26
- Source: import of docs/improvement-plan (ENG-503, ENG-509, ENG-510, ENG-511)
- Base commit: c066c00
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 8b123c66fab3
- Implementation: DONE
- Review: NOT_REVIEWED

## 1. Objective

Nobody can lock the account of another person on purpose, and sessions, repeated requests and very large requests are handled safely.

Out of scope: the forced password change.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Count failed logins per source before locking the account | [ENG-503](../../improvement-plan/03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account): IMP-029, AUD-19 |
| BRQ2 | Store session identifiers as hashes | [ENG-509](../../improvement-plan/03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes): IMP-038, AUD-28, TD-19 |
| BRQ3 | Release idempotency keys after a crash | [ENG-510](../../improvement-plan/03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash): IMP-033, AUD-23, TD-18 |
| BRQ4 | Limit the request size at the proxy | [ENG-511](../../improvement-plan/03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy): IMP-033, AUD-23 |

## 3. Existing Implementation

Checked against the code of commit c066c00 on 2026-12-25.

| Fact | Evidence | Label |
| --- | --- | --- |
| `failed_login_count` counts for the account, whatever the source. `LoginRateLimiter` counts per address. | ENG-503; `LoginUseCase.java`, `LoginRateLimiter.java` | VERIFIED |
| The primary key is `session_primary_id`. | ENG-509; filled with `session.getId()`, `AuthController.java:65` | VERIFIED |
| `IdempotencyStore.claim` returns `Conflict` while `response_status` is empty. | ENG-510; `IdempotencyStore.java` | VERIFIED |
| `infra/Caddyfile` sets no `request_body` limit. | ENG-511; no match for `request_body` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Anyone who knows a phone number can lock that user out with a few wrong attempts, also at night during a trip. |
| BRQ2 | `identity.user_sessions` holds session identifiers in clear text, which can leak through a backup. |
| BRQ3 | If the server stops during a request, the key stays taken for the full retention time and the user gets 409. |
| BRQ4 | Request bodies have no limit at the proxy. |

## 5. Proposed Solution

Four separate changes at login, session storage, the store for repeated requests and the proxy.

- **Needs these plans first:** none
- **Why these tasks belong together:** Protection that is useful after go-live, close to the entry point of every request.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-027-T04 | ENG-008 | EP-003-T01 |

## 6. Technical Design

### Architecture

- **EP-027-T01:** identity, notification through an event in `shared.events.identity` (corrected: EP-027-V06)
- **EP-027-T02:** identity
- **EP-027-T03:** shared
- **EP-027-T04:** infrastructure

### Database changes

- **EP-027-T01:** None; the bucket table is generic.
- **EP-027-T02:** Only if needed: nullable column with a unique index, then change of the key, then removal, each in its own release.
- **EP-027-T03:** None; `created_at` exists.

### API changes

- **EP-027-T02:** `GET /api/v1/users/{id}/sessions` and the revoke address carry a hash instead of the session ID; same type (corrected: EP-027-V01).

### Compatibility

- **EP-027-T01:** Same error answers.
- **EP-027-T02:** Sessions stay valid through each step.
- **EP-027-T03:** Same contract.
- **EP-027-T04:** Valid requests are far below the limit.

### Transactions, concurrency and failure

- **EP-027-T01:** Address changes during attempts; attack from many addresses reaches the account limit.
- **EP-027-T02:** Closing a session finds the row of `shared.spring_session` by the hash of its ID (corrected: EP-027-V02).
- **EP-027-T03:** The first request was finished, but the answer was not stored: the repeated request can create a second object. Unique codes protect most objects; name the rest in the PR.
- **EP-027-T04:** The phone must treat 413 as `REFUSED` (ENG-008), so that it splits the batch.

### Security

- **EP-027-T01:** Many drivers may share one mobile operator address: limits per pair, not per address only.
- **EP-027-T02:** Administrators and logs no longer see usable session IDs. A leaked backup still holds them in `shared.spring_session` (corrected: EP-027-V02).
- **EP-027-T04:** Protects memory of the small server.

## 7. Implementation Tasks

### EP-027-T01 · Count failed logins per source before locking the account

- Status: REVIEW_REQUIRED
- Source: [ENG-503](../../improvement-plan/03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) · Identity · size M · gate G4
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/LoginRateLimiter.java`, `backend/src/test/java/vn/anlogistics/tms/AuthFlowIT.java`, `docs/07-bao-mat.md`, `backend/src/main/java/vn/anlogistics/tms/shared/events/identity`, `backend/src/main/java/vn/anlogistics/tms/notification/application`, `backend/src/main/resources/application.yaml`, `docs/04-api-su-kien.md`, `docs/dinh-chinh-dac-ta.md`
- Description: Anyone who knows a phone number can lock that user out with a few wrong attempts, also at night during a trip.
- Implementation: First count per account and address in the existing `shared.rate_limit_buckets` and block only that pair. Lock the whole account at a much higher number. Notify administrators when an account is locked. New limits go to the configuration beside the existing ones. Proposed: 5 per pair and 50 per account in 15 minutes, in `SecurityProperties` (condition EP-027-V05). A blocked pair gives the same answer after one hash calculation. Event `AccountLocked`, listener in `notification`, audit entry (corrected: EP-027-V06).
- Tests: TC-503-U1, TC-503-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T01-AC1: Wrong attempts from one address do not stop the user from logging in elsewhere

### EP-027-T02 · Store session identifiers as hashes

- Status: REVIEW_REQUIRED
- Source: [ENG-509](../../improvement-plan/03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) · Identity · size M · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/UserSessionStore.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/UserSessionCleanupIT.java`, `docs/07-bao-mat.md`, `backend/src/main/java/vn/anlogistics/tms/identity/web/AuthController.java`, `backend/src/main/java/vn/anlogistics/tms/identity/web/UserController.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/ListUserSessionsUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/RevokeSingleSessionUseCase.java`, `backend/src/main/resources/db/migration`, `docs/03-co-so-du-lieu.md`
- Description: `identity.user_sessions` holds session identifiers in clear text, which can leak through a backup.
- Implementation: First check whether the stored value (primary ID of Spring Session) is enough to use a session, or whether the cookie carries another value (`NEEDS_VERIFICATION`). If it is not usable, write this into tab 7 and close the task as `NOT_NEEDED`. If it is, store SHA-256 in three releases: add a column and write both, read the hash, remove the clear value. The check is done: the value is usable, so the task is needed (corrected: EP-027-V01). List, address and audit entry use the SHA-256. One migration is enough before the first production release (corrected: EP-027-V02).
- Tests: TC-509-U1, TC-509-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T02-AC1: Either a written proof that the value is harmless, or no usable value in the table

### EP-027-T03 · Release idempotency keys after a crash

- Status: REVIEW_REQUIRED
- Source: [ENG-510](../../improvement-plan/03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) · Platform · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/application/IdempotencyStore.java`, `backend/src/test/java/vn/anlogistics/tms/shared/application/IdempotencyStoreIT.java`, `backend/src/main/java/vn/anlogistics/tms/shared/web/IdempotencyFilter.java`, `docs/04-api-su-kien.md`
- Description: If the server stops during a request, the key stays taken for the full retention time and the user gets 409.
- Implementation: Treat a claim without an answer that is older than 5 minutes as expired: take it over with one conditional UPDATE. The limit must be longer than the longest request. The takeover sets a new `created_at` and needs the same body hash; `complete` and `release` apply only to the `created_at` of the own claim (corrected: EP-027-V03).
- Tests: TC-510-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T03-AC1: A retry succeeds at most 5 minutes after a crash

### EP-027-T04 · Limit the request size at the proxy

- Status: REVIEW_REQUIRED
- Source: [ENG-511](../../improvement-plan/03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) · Platform · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `infra/Caddyfile`, `infra/tests/caddy.test.sh`, `docs/07-bao-mat.md`
- Description: Request bodies have no limit at the proxy.
- Implementation: Measure the largest valid batch (50 events) and the largest order. Set `request_body max_size` for `/api/*` to about ten times that, for example 2 MB. Photos go directly to S3 and are not affected. Tried on the pinned image: 413 in both cases; a chunked body reaches the app only up to the limit (corrected: EP-027-V07).
- Tests: TC-511-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T04-AC1: An oversized body never reaches the app

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-503-U1` Limits for pair and account | unit | EP-027-T01 | here |
| `TC-503-I1` 5 wrong attempts from one address; login from another address works | integration | EP-027-T01 | CI |
| `TC-509-U1` Hash function; the list, the address and the audit entry hold no usable ID | unit | EP-027-T02 | here |
| `TC-509-I1` Close one and all sessions in each step | integration | EP-027-T02 | CI |
| `TC-510-I1` Old claim is taken over once by two parallel requests; young claim gives 409; the late answer of the first request changes nothing | integration | EP-027-T03 | CI |
| `TC-511-I1` Script test: body above the limit gives 413, largest valid batch passes | integration | EP-027-T04 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are true for commit c066c00 | VERIFIED | - | - |
| Limits of failed logins: 5 per pair, 50 per account in 15 minutes | VERIFIED | - | Owner, 2026-12-25 (EP-027-V05) |
| A backup still holds live session IDs in `shared.spring_session` | VERIFIED | Protection only through encrypted backups | Owner accepts (EP-027-V02) |
| T03 can create an object twice after a crash | VERIFIED | Double orders in a rare case | Owner accepted, 2026-12-25 (EP-027-V04) |

## 10. Implementation Progress

- Branch: `feat/EP-027-access-hardening`, on top of `feat/EP-014-period-readiness`
- Changed files: see the report
- Blockers: none; EP-027-V02 waits for the owner
- Next action: CI of the PR, then `/review-plan EP-027`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-26 | EP-027-T01 | `./mvnw verify -DskipITs` | PASS | 1216 tests, 0 failures; `LoginUseCaseTest` 12 (TC-503-U1) |
| 2026-12-26 | EP-027-T01 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `AuthFlowIT` 13, with both tests `tc503i1_…` |
| 2026-12-26 | EP-027-T02 | `./mvnw verify -DskipITs` | PASS | `UserSessionStoreTest` (TC-509-U1) |
| 2026-12-26 | EP-027-T02 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `AuthFlowIT.tc509i1_…`, `UserSessionCleanupIT` 1, `OpenApiExportIT` 1 |
| 2026-12-26 | EP-027-T03 | `*IT` in WSL (Failsafe, real PostGIS and Redis) | PASS | `IdempotencyStoreIT` 6 (TC-510-I1), `IdempotencyIT` 7 |
| 2026-12-26 | EP-027-T04 | `infra/tests/caddy.test.sh` in WSL | PASS | TC-511-I1: 1 MB passes, 3 MB gives 413 and does not reach the app |
| 2026-12-26 | EP-027-T01 | `pnpm verify` | FAIL | ran beside the backend suite and the proxy test: 1 of 293 driver tests, `App.handover.test.tsx`; no driver code changed |
| 2026-12-26 | EP-027-T01 | `pnpm verify` | PASS | same code, run alone: admin 142, driver 293, domain 9, ui 5, api-client 3 |
| 2026-12-26 | EP-027-T01 | PR CI: full `./mvnw -B verify`, Playwright | CI_PENDING | the PR of this branch |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-027-V01 | MAJOR | FIXED | T02: the stored value is the usable session ID, and `GET /users/{id}/sessions` returns it; the task is needed and must also change the API |
| EP-027-V02 | MAJOR | OPEN | T02: hashes do not protect a backup, because `shared.spring_session` holds the same live IDs. Condition: owner accepts this limit |
| EP-027-V03 | MAJOR | FIXED | T03: after a takeover the first, slow request could still write its answer or release the key |
| EP-027-V04 | MAJOR | ACCEPTED_RISK | T03: a retry after a crash can create an object twice. The owner accepted it on 2026-12-25; the affected POSTs are named in the PR |
| EP-027-V05 | MAJOR | FIXED | T01: the owner confirmed 5 per pair and 50 per account in 15 minutes on 2026-12-25; Đ-12 and tab 7 change |
| EP-027-V06 | MAJOR | FIXED | T01: `identity` cannot call `notification`; event needed, and the office web shows no notifications |
| EP-027-V07 | MINOR | CLOSED | T04: tried on the pinned Caddy image; the limit works, chunked bodies reach the app in part |
| EP-027-V08 | MINOR | CLOSED | Files lists missed migrations, `api/openapi.yaml`, the generated client or specification tabs; added |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
