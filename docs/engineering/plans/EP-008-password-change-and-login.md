# EP-008 - Forced password change and safe login

## Metadata

- ID: EP-008
- Status: REVIEWED
- Created: 2026-12-22
- Updated: 2026-12-25
- Source: import of docs/improvement-plan (ENG-201, ENG-501, ENG-502)
- Base commit: 3b6a044
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: 564f9e264913
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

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

Checked in the code by `/verify-plan` on 2026-12-24, commit 3b6a044. Java paths are below `backend/src/main/java/vn/anlogistics/tms/`, app paths below `frontend/apps/`.

| Fact | Evidence | Label |
| --- | --- | --- |
| The server returns `mustChangePassword` (login and `GET /me`) and offers `POST /api/v1/me/password`. The driver app ignores the flag. | `identity/web/MeController.java`, `identity/web/AuthController.java`; no match for the flag in `driver/src` | VERIFIED |
| `LoginUseCase` returns the flag. No server check reads it later. | `identity/application/LoginUseCase.java:138`; the filter checks only the revocation, `identity/infrastructure/SecurityConfig.java:166` | VERIFIED |
| `LoginUseCase.java:88-107` leaves before the hash is calculated: wrong phone format, unknown, inactive, locked. | `identity/application/LoginUseCase.java:91,96,102,106` | VERIFIED |
| Changing the own password does **not** end other sessions; only the reset by an administrator does. The new password may equal the present one (added: EP-008-V04, V05). | `identity/application/ChangeOwnPasswordUseCase.java:48-75`, `ResetUserPasswordUseCase.java`, `identity/domain/PasswordPolicy.java` | VERIFIED |
| At start the driver app calls `/me`, then `/driver/bootstrap`. Any 403 there deletes the cached session and the trips and shows the login (added: EP-008-V02). | `driver/src/session/resolveSession.ts:33-48` | VERIFIED |
| The sync engine runs only on the screen `home`; on `upgrade-required` the app sends waiting SOS every 20 seconds (added: EP-008-V01). | `driver/src/App.tsx:166-193` | VERIFIED |
| The admin app leads to `/change-password` when `/me` has the flag. | `admin/src/layout/AppLayout.tsx:228`, `admin/src/features/auth/LoginPage.tsx:58` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Drivers get a temporary password and cannot change it. |
| BRQ2 | A user with a temporary password can use the whole API; the flag is only a hint for the screen. |
| BRQ3 | The answer is faster for unknown, inactive or locked accounts, so an attacker can find valid phone numbers. |

## 5. Proposed Solution

The driver app gets the missing screen first. Then the server enforces the change for every request, except for those that save recorded work and SOS, and those needed to log in, log out and change the password.

- **Needs these plans first:** none
- **Why these tasks belong together:** One login workflow. The server rule would lock out drivers without the new screen.

Tasks that the text mentions without a declared dependency:

| Task | Mentions | Planned as |
| --- | --- | --- |
| EP-008-T02 | ENG-102 | EP-004-T02 (done, EP-004 is ACCEPTED): `POST /driver/events/undeliverable` |

## 6. Technical Design

### Architecture

- **EP-008-T01:** driver app
- **EP-008-T02:** identity, shared (error code), admin, driver app
- **EP-008-T03:** identity

### Database changes

None.

### API changes

- **EP-008-T02:** New error code `PASSWORD_CHANGE_REQUIRED` (403) in tab 4 and in the domain package. `POST /me/password` gets a new `errors[]` code `PASSWORD_UNCHANGED` below `VALIDATION_FAILED` (corrected: EP-008-V05). `api/openapi.yaml` lists no error codes, so no difference is expected; the CI step confirms it.

### Compatibility

- **EP-008-T01:** Uses existing endpoints.
- **EP-008-T02:** Drivers with an old app would be locked out. Release after ENG-201 is on all phones. Raising `driver.min_app_version` does **not** help: the filter answers 403 before `GetDriverBootstrapUseCase` can answer 426, and the old app then deletes its trips and returns to the login without an explanation (corrected: EP-008-V07). Release T02 only together with or after T01, before the pilot.
- **EP-008-T03:** Same answers.

### Transactions, concurrency and failure

- **EP-008-T01:** Wrong present password; password refused by the policy; connection lost after success: ask `/me` again, and if the flag is gone, go on as after a success (corrected: EP-008-V10).
- **EP-008-T02:** No extra query: read the flag from `identity.users` in the same statement as the revocation. A session without a row in `user_sessions` must still get its flag. Load-test and demo accounts do not have the flag (`ops/seed/seed.sql`).
- **EP-008-T02:** Reset by an administrator and own change at the same time: today the own change can overwrite the reset. Read the user `for update`; order users, then sessions, as in the reset (corrected: EP-008-V09).
- **EP-008-T03:** Password `null` or very long: limit the length before hashing. The endpoint already limits it to 200 characters and refuses blank values with 422, for known and unknown accounts alike (`AuthController.java:42-43`); in the use case `null` counts as an empty text, so that one hash still runs (corrected: EP-008-V11).

### Security

- **EP-008-T01:** Do not store or log the password. Use the correct `autocomplete` values.
- **EP-008-T02:** Closes AUD-07. Changing the password must end the other sessions of the user. The code does not do this today, so it is part of the task (corrected: EP-008-V04).
- **EP-008-T03:** Slightly more load for wrong logins; the rate limiter runs first.

## 7. Implementation Tasks

### EP-008-T01 · Password screen in the driver app

- Status: ACCEPTED
- Source: [ENG-201](../../improvement-plan/03-engineering-backlog.md#eng-201--password-screen-in-the-driver-app) · Driver, identity · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/session/resolveSession.ts`, `frontend/apps/driver/src/screens/DriverHomeScreen.tsx`, `frontend/apps/driver/src/api/driverApi.ts`, `frontend/apps/driver/src/vi.ts`, `frontend/apps/driver/src/App.test.tsx`, `frontend/apps/driver/src/session/resolveSession.test.ts`, `frontend/apps/driver/src/screens/UpdateRequiredScreen.tsx`, `frontend/apps/driver/src/screens/ChangePasswordScreen.tsx` (new), `frontend/apps/driver/src/screens/ChangePasswordScreen.test.tsx` (new), `docs/05-ung-dung-tai-xe.md`, `docs/huong-dan/tai-xe.md`
- Description: Drivers get a temporary password and cannot change it.
- Implementation: Show the screen right after login when the flag is set, before consent and trips, and offer it in the shift tab. It needs a connection; explain this when offline. After success refresh the cached session.
  - Decide in `resolveSession` between `/me` and `fetchBootstrap`, after `claimLocalTrips`: with the flag, return the password screen and do not call bootstrap, because T02 refuses it. Add `mustChangePassword` to `DriverMeData`. A 403 with the code `PASSWORD_CHANGE_REQUIRED` also leads to this screen, never to `forgetSession` (corrected: EP-008-V02).
  - On the forced screen send waiting SOS every 20 seconds with `syncEngine.sendWaitingSos()`, as on `upgrade-required`, and show the same SOS notice with the duty number (`readSosNotice`, `sosText`; share the part of `UpdateRequiredScreen`). Other recorded work stays in the outbox and goes out on `home` (corrected: EP-008-V01).
  - With the flag set, delete the cached session (`clearCachedSession`), so that a restart without a network does not open the trips. Outbox, photos and trips on the phone stay (corrected: EP-008-V03).
  - The forced screen offers logout through the existing `handleLogout` path. The questions about lost photos and work that stays on the phone are in `DriverHomeScreen.tsx:130-155,280-300`: share that part, otherwise a driver with such work cannot log out here (corrected: EP-008-V14). After success call `resolveSession` again; no new login.
- Tests: TC-201-U1, TC-201-U2, TC-201-U3, TC-201-E1 (section 8)
- Acceptance criteria:
  - [x] EP-008-T01-AC1: A driver with the flag cannot reach the trip list in the app before changing the password
  - [x] EP-008-T01-AC2: An SOS that waits on the phone is sent while the forced password screen is open (added: EP-008-V01)
  - [x] EP-008-T01-AC3: After the change the driver goes on to consent or the trip list without a new login, and no recorded work on the phone is lost (added: EP-008-V02)

### EP-008-T02 · Enforce the password change on the server

- Status: REVIEW_REQUIRED
- Source: [ENG-501](../../improvement-plan/03-engineering-backlog.md#eng-501--enforce-the-password-change-on-the-server) · Identity · size S · gate G1
- Priority: P1
- Depends on: EP-008-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/SecurityConfig.java`, `backend/src/main/java/vn/anlogistics/tms/identity/application/ChangeOwnPasswordUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/shared/ErrorCode.java`, `backend/src/test/java/vn/anlogistics/tms/AuthFlowIT.java`, `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/UserSessionStore.java`, `backend/src/main/java/vn/anlogistics/tms/identity/infrastructure/UserAuthStore.java`, `backend/src/main/java/vn/anlogistics/tms/identity/web/MeController.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/ChangeOwnPasswordUseCaseTest.java`, `backend/src/test/java/vn/anlogistics/tms/identity/infrastructure/PasswordChangeFilterTest.java` (new), `frontend/packages/domain/src/errors.ts`, `frontend/apps/admin/src/lib/api.ts`, `frontend/apps/admin/src/layout/AppLayout.tsx`, `frontend/apps/driver/src/App.tsx`, `frontend/apps/driver/src/sync/syncRetry.ts`, `frontend/apps/driver/src/sync/syncEngine.ts` with their tests, `docs/04-api-su-kien.md`, `docs/05-ung-dung-tai-xe.md`, `docs/07-bao-mat.md`, `docs/dinh-chinh-dac-ta.md` (new Đ-xx), `CLAUDE.md` (range of Đ)
- Description: A user with a temporary password can use the whole API; the flag is only a hint for the screen.
- Implementation: Check the flag for each logged-in request in one place (filter or interceptor beside the session check in `SecurityConfig`), with the value from the database, not from Redis. Allowed while the flag is set: `GET /me`, `POST /me/password`, logout, `POST /driver/events:batch`, `POST /driver/uploads` and the endpoint of ENG-102, so that recorded work and SOS are never lost. Other requests get 403 with the new code `PASSWORD_CHANGE_REQUIRED`. Both apps lead the user to the password page on that code.
  - Check inside `SessionTrackingFilter`, after the revocation, and only for `/api/v1/**`: `/p/**`, `/t/**` and the health check stay open to a browser that also has such a session. Match method and path exactly (corrected: EP-008-V03), with the path patterns of Spring Security and not by comparing the raw URI, so that an encoded `:` in `events:batch` is not refused (corrected: EP-008-V15).
  - `POST /auth/login` is allowed too. Without it, a browser or phone that still holds the cookie of such a session can never log in again, not even with another account (corrected: EP-008-V03).
  - `ChangeOwnPasswordUseCase` ends all other sessions of the user and keeps the present one. The controller passes the session ID, as `AuthController.logout` does (corrected: EP-008-V04).
  - The new password must differ from the present one: `VALIDATION_FAILED` with `PASSWORD_UNCHANGED` on `newPassword`. Otherwise the temporary password could stay (corrected: EP-008-V05).
  - Admin app: on this code refresh `['me']`, for queries and mutations, in one place in `lib/api.ts` (`QueryCache` and `MutationCache`; `api-client` reports only 401) (corrected: EP-008-V15); `AppLayout` then leads to the page. Open the live stream only when the flag is not set: the browser does not reconnect after a 403, so the board would get no live updates until a reload (corrected: EP-008-V06).
  - Driver app: a new kind in `classifySyncError` for this code (today `SERVER_ERROR`) and a callback that runs `resolveSession` again, which opens the password screen and deletes the cached session (corrected: EP-008-V16), for a session that is already on `home` at the time of the release (corrected: EP-008-V08).
- Tests: TC-501-U1, TC-501-U2, TC-501-U3, TC-501-I1, TC-501-I2, TC-501-E1 (section 8)
- Acceptance criteria:
  - [x] EP-008-T02-AC1: A user with the flag cannot read any order, trip or statement through the API
  - [x] EP-008-T02-AC2: Changing the password ends every other session of the user, and the present one goes on (added: EP-008-V04)
  - [x] EP-008-T02-AC3: The temporary password is not accepted as the new password (added: EP-008-V05)
  - [x] EP-008-T02-AC4: With the cookie of a session that has the flag, another login works, and the public pages open (added: EP-008-V03)

### EP-008-T03 · Same login answer time for unknown and known accounts

- Status: ACCEPTED
- Source: [ENG-502](../../improvement-plan/03-engineering-backlog.md#eng-502--same-login-answer-time-for-unknown-and-known-accounts) · Identity · size S · gate G1
- Priority: P2
- Depends on: -
- Files: `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java`, `backend/src/test/java/vn/anlogistics/tms/identity/application/LoginUseCaseTest.java`
- Description: The answer is faster for unknown, inactive or locked accounts, so an attacker can find valid phone numbers.
- Implementation: Keep one fixed dummy hash with the same parameters, and call `passwordEncoder.matches` on every path, including a wrong phone format.
  - Create the dummy hash once at start with the same `PasswordEncoder`, so that its parameters always match. A locked or inactive account is refused also when the password is right, and its counter does not change.
  - `lockedAccountIsRejectedEvenWithCorrectPassword` (`LoginUseCaseTest.java:106`) asserts that no hash runs. Change this one assertion to "exactly once"; the refusal itself stays tested (corrected: EP-008-V11).
- Tests: TC-502-U1 (section 8)
- Acceptance criteria:
  - [x] EP-008-T03-AC1: Every refused login runs one hash calculation. Not meant: 429 and 422, which are answered before any account is looked up (clarified: EP-008-V11)

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-201-U1` Forced and voluntary path, wrong password, policy error, offline | unit | EP-008-T01 | here |
| `TC-201-E1` A new driver account logs in, changes the password and opens the first trip | e2e or manual | EP-008-T01 | CI, staging or device |
| `TC-201-U2` `resolveSession` with the flag: password screen, no bootstrap call, cached session gone, outbox and trips kept; restart without a network does not open the trips (added: EP-008-V02, V03) | unit | EP-008-T01 | here |
| `TC-201-U3` SOS waiting on the phone is sent and repeated on the forced screen; other work is sent after the change (added: EP-008-V01) | unit | EP-008-T01 | here |
| `TC-501-U1` List of allowed paths, with method; a similar path or another method is refused; `/p`, `/t` and login pass | unit | EP-008-T02 | here |
| `TC-501-U2` Own change: other sessions ended, the present one kept; same password refused (added: EP-008-V04, V05) | unit | EP-008-T02 | here |
| `TC-501-U3` Both apps open the password page on the code; the admin app opens the live stream only after the change (added: EP-008-V06, V08) | unit | EP-008-T02 | here |
| `TC-501-I1` `T-10` for all 5 roles: business endpoint 403, allowed ones work, everything works right after the change without a new login. `TestAccounts` always writes `false`: set the flag explicitly | integration | EP-008-T02 | CI |
| `TC-501-I2` Two sessions of one user: after the change in one, the other gets 401 `SESSION_REVOKED`; login with the cookie of a session that has the flag works (added: EP-008-V03, V04) | integration | EP-008-T02 | CI |
| `TC-501-E1` New office user: login, forced page, then the board | e2e or manual | EP-008-T02 | CI, staging or device |
| `TC-502-U1` The encoder is called exactly once on each of the five paths | unit | EP-008-T03 | here |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED (2026-12-24, commit 3b6a044) | The design may not fit | - |
| ENG-201 is on all phones before ENG-501 is released | ASSUMED | Drivers with a temporary password are locked out. Before the pilot both may go out together. Raising the minimum version does not protect them (corrected: EP-008-V07) | Release order |

## 10. Implementation Progress

- Branch: feat/ENG-201-password-change
- Changed files: `git diff --stat 3b6a044` plus new files; list per task in the [implementation report](../reports/EP-008-implementation.md)
- Blockers: -
- Next action: Merge PR https://github.com/anhduc3820/an-logistics/pull/119 (T01 and T02 together). Then run `/review-plan EP-008`: close V07, set T02 to ACCEPTED, run `check --for accept` and ask the owner for acceptance. Not run yet: TC-201-E1 and TC-501-E1 (manual trial on a running stack)

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-24 | EP-008-T01 | `npx vitest run src/session/resolveSession.test.ts` | FAIL | Before the change, as expected: 2 failed (TC-201-U2: login or home instead of the password screen), 12 passed |
| 2026-12-24 | EP-008-T01 | `npx vitest run` in `frontend/apps/driver` (TC-201-U1, U2, U3) | PASS | Test Files 30 passed, Tests 285 passed; `tsc --noEmit` and `eslint src` clean |
| 2026-12-24 | EP-008-T02 | `./mvnw -o -q test -Dtest='ChangeOwnPasswordUseCaseTest,PasswordChangeFilterTest'` | FAIL | Before the change (signatures only), as expected: Tests run: 28, Failures: 14 |
| 2026-12-24 | EP-008-T02 | `./mvnw -o test -Dtest='LoginUseCaseTest,PasswordChangeFilterTest,ChangeOwnPasswordUseCaseTest'` (TC-501-U1, U2, TC-502-U1) | PASS | Tests run: 39, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-008-T02 | `npx vitest run src/App.test.tsx` in `frontend/apps/admin`, `npx vitest run src/App.password.test.tsx src/sync/syncRetry.test.ts src/session` in `frontend/apps/driver` (TC-501-U3) | PASS | admin Tests 4 passed; driver Tests 47 passed |
| 2026-12-24 | EP-008-T02 | `AuthFlowIT` in WSL on real PostGIS and Redis (TC-501-I1, I2) | FAIL | First run: Tests run: 10, Failures: 1: login with the cookie of a revoked session got 401; defect that existed before, corrected in the filter |
| 2026-12-24 | EP-008-T02 | `AuthFlowIT` in WSL on real PostGIS and Redis (TC-501-I1, I2) | PASS | Second run: Tests run: 10, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-008-T02 | Full `*IT` suite and Playwright in the PR | CI_PENDING | - |
| 2026-12-24 | EP-008-T03 | `./mvnw -o -q test -Dtest='LoginUseCaseTest,PasswordChangeFilterTest'` | FAIL | Before the change, as expected: Tests run: 35, Failures: 7, all in `LoginUseCaseTest` |
| 2026-12-24 | EP-008-T03 | `./mvnw -o test -Dtest='LoginUseCaseTest,PasswordChangeFilterTest,ChangeOwnPasswordUseCaseTest'` (TC-502-U1) | PASS | `LoginUseCaseTest`: Tests run: 11, Failures: 0 |
| 2026-12-24 | EP-008-T02 | `./mvnw -o -B verify -DskipITs` | PASS | Tests run: 1145, Failures: 0, Errors: 0; coverage checks met; the first run failed on the count of error codes in `ProblemDetailsFactoryTest` (22 instead of 21), now corrected |
| 2026-12-24 | EP-008-T02 | `pnpm verify` | PASS | exit 0; admin 118, driver 287 passed; an earlier run beside Maven had one failure, see the report |
| 2026-12-24 | EP-008-T01 | `npx vitest run src/session/resolveSession.test.ts` | PASS | Tests 14 passed |
| 2026-12-24 | EP-008-T02 | `./mvnw -o -q test -Dtest='ChangeOwnPasswordUseCaseTest,PasswordChangeFilterTest'` | PASS | Tests run: 28, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-008-T03 | `./mvnw -o -q test -Dtest='LoginUseCaseTest,PasswordChangeFilterTest'` | PASS | Tests run: 35, Failures: 0, Errors: 0 |
| 2026-12-24 | EP-008-T02 | Both `*IT` shards of `pr.yml` in WSL on real PostGIS and Redis | PASS | Shard a: Tests run: 163, Failures: 0, Errors: 0; shard b: Tests run: 1109, Failures: 0, Errors: 0; generated `openapi.yaml` equals the repository |
| 2026-12-24 | EP-008-T01 | `npx vitest run src/screens/ChangePasswordScreen.test.tsx` | FAIL | R01, R02 before the correction, as expected: 6 failed, 16 passed |
| 2026-12-24 | EP-008-T01 | `npx vitest run src/screens/ChangePasswordScreen.test.tsx` | PASS | After the correction: Tests 22 passed |
| 2026-12-24 | EP-008-T02 | `npx vitest run src/App.test.tsx` in `frontend/apps/admin` | FAIL | R02 before the correction, as expected: 1 failed, 3 passed |
| 2026-12-24 | EP-008-T02 | `npx vitest run src/App.test.tsx` in `frontend/apps/admin` | PASS | After the correction: Tests 4 passed |
| 2026-12-24 | EP-008-T02 | `pnpm verify` | PASS | After R01 and R02: exit 0; admin 118, driver 293 passed |
| 2026-12-25 | EP-008-T02 | Full `*IT` suite and Playwright in the PR | PASS | [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51628616161) on eadea32: IT 163 and 1109, unit 1145, 0 failures; Playwright 22 passed; admin 118, driver 293 passed; `openapi.yaml` step passed |
| 2026-12-25 | EP-008-T02 | `npx vitest run src/features/auth/ChangePasswordPage.test.tsx` in `frontend/apps/admin` | FAIL | R08 before the correction, as expected: 5 failed, 1 passed |
| 2026-12-25 | EP-008-T02 | `npx vitest run src/features/auth/ChangePasswordPage.test.tsx` in `frontend/apps/admin` | PASS | After the correction; run together with `src/App.test.tsx`: Tests 10 passed |
| 2026-12-25 | EP-008-T02 | `pnpm verify` | PASS | After R08: exit 0; admin 124, driver 293 passed |
| 2026-12-25 | EP-008-T02 | Full `*IT` suite and Playwright in the PR | CI_PENDING | Run for the correction of R08 |
| 2026-12-25 | EP-008-T02 | Full `*IT` suite and Playwright in the PR | PASS | [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51632490606) on ffc6ac4: backend shards a and b passed (shard a: IT 163, 0 failures); Playwright 22 passed; admin 124, driver 293 passed; `openapi.yaml` step passed |
| 2026-12-25 | EP-008-T02 | `AuthFlowIT` in WSL on real PostGIS and Redis (TC-501-I1, I2) | FAIL | R09 before the correction, as expected: Tests run: 11, Failures: 1 (the new test) |
| 2026-12-25 | EP-008-T02 | `AuthFlowIT` in WSL on real PostGIS and Redis (TC-501-I1, I2) | PASS | After the correction: Tests run: 11, Failures: 0; `OpenApiExportIT` in the same run: `openapi.yaml` unchanged |
| 2026-12-25 | EP-008-T02 | `./mvnw -o -B verify -DskipITs` | PASS | After R09: Tests run: 1145, Failures: 0, Errors: 0; coverage and format checks met |
| 2026-12-25 | EP-008-T02 | Full `*IT` suite and Playwright in the PR | CI_PENDING | Run for the correction of R09 |
| 2026-12-25 | EP-008-T02 | Full `*IT` suite and Playwright in the PR | PASS | [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51636240154) on 3a6d894: IT 163 and 1110, unit 1145, 0 failures (`AuthFlowIT` 11); Playwright 22 passed; admin 124, driver 293 passed; `openapi.yaml` step passed |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-008-V01 | CRITICAL | CLOSED | On the forced screen a waiting SOS would not be sent |
| EP-008-V02 | MAJOR | CLOSED | Place of the check in `resolveSession`: a 403 from bootstrap deletes trips and loops to the login |
| EP-008-V03 | MAJOR | CLOSED | List of allowed paths without `/auth/login` and public pages; restart without a network |
| EP-008-V04 | MAJOR | CLOSED | Other sessions are not ended today, against the text of the plan |
| EP-008-V05 | MAJOR | CLOSED | The temporary password can be chosen again |
| EP-008-V06 | MAJOR | CLOSED | No live updates in the admin app after the forced change |
| EP-008-V07 | MAJOR | OPEN | `driver.min_app_version` does not protect old apps. Condition: release T02 with or after T01, before the pilot (EP-008-T02) |
| EP-008-V08 | MAJOR | CLOSED | Files and handling of the new code missing in both apps |
| EP-008-V09 | MINOR | CLOSED | Reset and own change at the same time |
| EP-008-V10 | MINOR | CLOSED | Connection lost after success: behaviour not defined |
| EP-008-V11 | MINOR | CLOSED | T03: existing test asserts the opposite; `null`, length and refusals before the lookup |
| EP-008-V12 | INFO | OPEN | A small time difference remains: only a wrong password for an active account writes to the database |
| EP-008-V13 | MINOR | CLOSED | Test IDs `TC-008-*` are in use for ENG-008; renamed |
| EP-008-V14 | MINOR | CLOSED | Logout on the forced screen needs the questions of the home screen |
| EP-008-V15 | MINOR | CLOSED | Path matching; one place for the new code in the admin app |
| EP-008-V16 | MINOR | CLOSED | The callback must also delete the cached session |
| EP-008-R01 | MINOR | CLOSED | Driver app: a 502 or 504 after a successful change is shown as "not changed" |
| EP-008-R02 | MINOR | CLOSED | Guides and forms do not say that a password change logs out the other devices |
| EP-008-R03 | INFO | OPEN | Logout on the forced screen cannot remove the push subscription on the server; matters only for a later iOS shell |
| EP-008-R04 | INFO | OPEN | No SOS button and no permanent duty number on the forced screen |
| EP-008-R05 | INFO | OPEN | Small test gaps |
| EP-008-R06 | INFO | OPEN | One EP-007 test failed once under load; watch it in CI |
| EP-008-R07 | INFO | OPEN | Change is larger than 400 lines |
| EP-008-R08 | MINOR | CLOSED | Admin app: the password page shows no message when the connection is lost (EP-008-T02) |
| EP-008-R09 | MINOR | CLOSED | After a failed login on a live session, the password change ends the present session too (EP-008-T02) |
| EP-008-R10 | INFO | OPEN | Logout after a failed login on a live session does not mark the row in `user_sessions`; older than this plan |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [x] Every acceptance criterion is VERIFIED
- [x] CI is green: https://github.com/anhduc3820/an-logistics/actions/runs/51636240154 (3a6d894)
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: -
