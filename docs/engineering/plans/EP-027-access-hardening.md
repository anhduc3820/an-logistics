# EP-027 - Additional protection of access and requests

## Metadata

- ID: EP-027
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-503, ENG-509, ENG-510, ENG-511)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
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

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `failed_login_count` counts for the account, whatever the source. `LoginRateLimiter` counts per address. | ENG-503 | OBSERVED |
| The primary key is `session_primary_id`. | ENG-509 | OBSERVED |
| `IdempotencyStore.claim` returns `Conflict` while `response_status` is empty. | ENG-510 | OBSERVED |
| `infra/Caddyfile` sets no `request_body` limit. | ENG-511 | OBSERVED |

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

- **EP-027-T01:** identity, notification
- **EP-027-T02:** identity
- **EP-027-T03:** shared
- **EP-027-T04:** infrastructure

### Database changes

- **EP-027-T01:** None; the bucket table is generic.
- **EP-027-T02:** Only if needed: nullable column with a unique index, then change of the key, then removal, each in its own release.
- **EP-027-T03:** None; `created_at` exists.

### API changes

None.

### Compatibility

- **EP-027-T01:** Same error answers.
- **EP-027-T02:** Sessions stay valid through each step.
- **EP-027-T03:** Same contract.
- **EP-027-T04:** Valid requests are far below the limit.

### Transactions, concurrency and failure

- **EP-027-T01:** Address changes during attempts; attack from many addresses reaches the account limit.
- **EP-027-T02:** Closing a session needs the real ID: look it up through the session store by user.
- **EP-027-T03:** The first request was finished, but the answer was not stored: the repeated request can create a second object. Unique codes protect most objects; name the rest in the PR.
- **EP-027-T04:** The phone must treat 413 as `REFUSED` (ENG-008), so that it splits the batch.

### Security

- **EP-027-T01:** Many drivers may share one mobile operator address: limits per pair, not per address only.
- **EP-027-T02:** Reduces the effect of a leaked backup.
- **EP-027-T04:** Protects memory of the small server.

## 7. Implementation Tasks

### EP-027-T01 · Count failed logins per source before locking the account

- Status: PENDING
- Source: [ENG-503](../../improvement-plan/03-engineering-backlog.md#eng-503--count-failed-logins-per-source-before-locking-the-account) · Identity · size M · gate G4
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/LoginRateLimiter.java`, `backend/src/test/java/vn/anlogistics/tms/AuthFlowIT.java`, `docs/07-bao-mat.md`
- Description: Anyone who knows a phone number can lock that user out with a few wrong attempts, also at night during a trip.
- Implementation: First count per account and address in the existing `shared.rate_limit_buckets` and block only that pair. Lock the whole account at a much higher number. Notify administrators when an account is locked. New limits go to the configuration beside the existing ones.
- Tests: TC-503-U1, TC-503-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T01-AC1: Wrong attempts from one address do not stop the user from logging in elsewhere

### EP-027-T02 · Store session identifiers as hashes

- Status: PENDING
- Source: [ENG-509](../../improvement-plan/03-engineering-backlog.md#eng-509--store-session-identifiers-as-hashes) · Identity · size M · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/UserSessionStore.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/UserSessionCleanupIT.java`, `docs/07-bao-mat.md`
- Description: `identity.user_sessions` holds session identifiers in clear text, which can leak through a backup.
- Implementation: First check whether the stored value (primary ID of Spring Session) is enough to use a session, or whether the cookie carries another value (`NEEDS_VERIFICATION`). If it is not usable, write this into tab 7 and close the task as `NOT_NEEDED`. If it is, store SHA-256 in three releases: add a column and write both, read the hash, remove the clear value.
- Tests: TC-509-U1, TC-509-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T02-AC1: Either a written proof that the value is harmless, or no usable value in the table

### EP-027-T03 · Release idempotency keys after a crash

- Status: PENDING
- Source: [ENG-510](../../improvement-plan/03-engineering-backlog.md#eng-510--release-idempotency-keys-after-a-crash) · Platform · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/application/IdempotencyStore.java`, `backend/src/test/java/vn/anlogistics/tms/shared/application/IdempotencyStoreIT.java`
- Description: If the server stops during a request, the key stays taken for the full retention time and the user gets 409.
- Implementation: Treat a claim without an answer that is older than 5 minutes as expired: take it over with one conditional UPDATE. The limit must be longer than the longest request.
- Tests: TC-510-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T03-AC1: A retry succeeds at most 5 minutes after a crash

### EP-027-T04 · Limit the request size at the proxy

- Status: PENDING
- Source: [ENG-511](../../improvement-plan/03-engineering-backlog.md#eng-511--limit-the-request-size-at-the-proxy) · Platform · size S · gate G4
- Priority: P3
- Depends on: -
- Files: `infra/Caddyfile`, `infra/tests/caddy.test.sh`
- Description: Request bodies have no limit at the proxy.
- Implementation: Measure the largest valid batch (50 events) and the largest order. Set `request_body max_size` for `/api/*` to about ten times that, for example 2 MB. Photos go directly to S3 and are not affected.
- Tests: TC-511-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-027-T04-AC1: An oversized body never reaches the app

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-503-U1` Limits for pair and account | unit | EP-027-T01 | here |
| `TC-503-I1` 5 wrong attempts from one address; login from another address works | integration | EP-027-T01 | CI |
| `TC-509-U1` Hash function | unit | EP-027-T02 | here |
| `TC-509-I1` Close one and all sessions in each step | integration | EP-027-T02 | CI |
| `TC-510-I1` Old claim is taken over once by two parallel requests; young claim gives 409 | integration | EP-027-T03 | CI |
| `TC-511-I1` Script test: body above the limit gives 413, largest valid batch passes | integration | EP-027-T04 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-027-T02: It is not known whether the stored value can be used to take over a session. If not, the source wants the task closed as NOT_NEEDED | NEEDS_VERIFICATION | The task may not be needed, or needs a new design | See task |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-027`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
