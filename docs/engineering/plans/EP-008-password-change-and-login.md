# EP-008 - Forced password change and safe login

## Metadata

- ID: EP-008
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-201, ENG-501, ENG-502)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

A temporary password must be changed before the system can be used, on the phone as well as on the server. The login does not reveal which accounts exist.

Out of scope: limits per source and hashed session identifiers.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Password screen in the driver app | [ENG-201](../../improvement-plan/03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app): IMP-016, AUD-07, GAP-09 |
| BRQ2 | Enforce the password change on the server | [ENG-501](../../improvement-plan/03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server): IMP-015, AUD-07, GAP-09, T-10 |
| BRQ3 | Same login answer time for unknown and known accounts | [ENG-502](../../improvement-plan/03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts): IMP-029, AUD-19 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| The server returns `mustChangePassword` and offers `POST /api/v1/me/password`. The driver app ignores the flag. | ENG-201 | OBSERVED |
| `LoginUseCase` returns the flag. No server check reads it later. | ENG-501 | OBSERVED |
| `LoginUseCase.java:94-107` leaves before the hash is calculated. | ENG-502 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Drivers get a temporary password and cannot change it. |
| BRQ2 | A user with a temporary password can use the whole API; the flag is only a hint for the screen. |
| BRQ3 | The answer is faster for unknown, inactive or locked accounts, so an attacker can find valid phone numbers. |

## 5. Proposed Solution

The driver app gets the missing screen first. Then the server enforces the change for every request, except for those that save recorded work and SOS.

- **Needs these plans first:** none
- **Why these tasks belong together:** One login workflow. The server rule would lock out drivers without the new screen.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-008-T02 | ENG-102 | EP-004-T02 |

## 6. Technical Design

### Architecture

- **EP-008-T01:** driver app
- **EP-008-T02:** identity, shared (error code), admin, driver app
- **EP-008-T03:** identity

### Database changes

None.

### API changes

- **EP-008-T02:** New error code `PASSWORD_CHANGE_REQUIRED` (403) in tab 4 and in the domain package.

### Compatibility

- **EP-008-T01:** Uses existing endpoints.
- **EP-008-T02:** Drivers with an old app would be locked out. Release after ENG-201 is on all phones, and raise `driver.min_app_version`.
- **EP-008-T03:** Same answers.

### Transactions, concurrency and failure

- **EP-008-T01:** Wrong present password; password refused by the policy; connection lost after success.
- **EP-008-T02:** One extra query per request: read it together with the session check. Load-test accounts must not have the flag.
- **EP-008-T03:** Password `null` or very long: limit the length before hashing.

### Security

- **EP-008-T01:** Do not store or log the password. Use the correct `autocomplete` values.
- **EP-008-T02:** Closes AUD-07. Changing the password must end the other sessions of the user, as today.
- **EP-008-T03:** Slightly more load for wrong logins; the rate limiter runs first.

## 7. Implementation Tasks

### EP-008-T01 · Password screen in the driver app

- Status: PENDING
- Source: [ENG-201](../../improvement-plan/03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) · Driver, identity · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/vi.ts`, `frontend/apps/driver/src/App.test.tsx`, `docs/05-ung-dung-tai-xe.md`
- Description: Drivers get a temporary password and cannot change it.
- Implementation: Show the screen right after login when the flag is set, before consent and trips, and offer it in the shift tab. It needs a connection; explain this when offline. After success refresh the cached session.
- Tests: TC-201-U1, TC-201-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-008-T01-AC1: A driver with the flag cannot reach the trip list in the app before changing the password

### EP-008-T02 · Enforce the password change on the server

- Status: PENDING
- Source: [ENG-501](../../improvement-plan/03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) · Identity · size S · gate G1
- Priority: P1
- Depends on: EP-008-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/SecurityConfig.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/ChangeOwnPasswordUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/ErrorCode.java`, `backend/src/test/java/vn/anlogistics/tms/AuthFlowIT.java`, `frontend/packages/domain/src/errors.ts`, `docs/04-api-su-kien.md`, `docs/07-bao-mat.md`
- Description: A user with a temporary password can use the whole API; the flag is only a hint for the screen.
- Implementation: Check the flag for each logged-in request in one place (filter or interceptor beside the session check in `SecurityConfig`), with the value from the database, not from Redis. Allowed while the flag is set: `GET /me`, `POST /me/password`, logout, `POST /driver/events:batch`, `POST /driver/uploads` and the endpoint of ENG-102, so that recorded work and SOS are never lost. Other requests get 403 with the new code `PASSWORD_CHANGE_REQUIRED`. Both apps lead the user to the password page on that code.
- Tests: TC-501-U1, TC-501-I1, TC-501-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-008-T02-AC1: A user with the flag cannot read any order, trip or statement through the API

### EP-008-T03 · Same login answer time for unknown and known accounts

- Status: PENDING
- Source: [ENG-502](../../improvement-plan/03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts) · Identity · size S · gate G1
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/LoginUseCaseTest.java`
- Description: The answer is faster for unknown, inactive or locked accounts, so an attacker can find valid phone numbers.
- Implementation: Keep one fixed dummy hash with the same parameters, and call `passwordEncoder.matches` on every path, including a wrong phone format.
- Tests: TC-502-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-008-T03-AC1: Every refused login runs one hash calculation

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-201-U1` Forced and voluntary path, wrong password, policy error, offline | unit | EP-008-T01 | here |
| `TC-201-E1` A new driver account logs in, changes the password and opens the first trip | e2e or manual | EP-008-T01 | CI, staging or device |
| `TC-501-U1` List of allowed paths | unit | EP-008-T02 | here |
| `TC-501-I1` `T-10` for all 5 roles: business endpoint 403, allowed ones work, everything works right after the change without a new login | integration | EP-008-T02 | CI |
| `TC-501-E1` New office user: login, forced page, then the board | e2e or manual | EP-008-T02 | CI, staging or device |
| `TC-502-U1` The encoder is called exactly once on each of the five paths | unit | EP-008-T03 | here |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| ENG-201 is on all phones before ENG-501 is released | ASSUMED | Drivers with a temporary password are locked out. Before the pilot both may go out together | Release order |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: -
- Next action: Run `/verify-plan EP-008`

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
