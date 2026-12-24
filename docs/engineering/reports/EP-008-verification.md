# EP-008 - Verification

## Round 1 · 2026-12-24 · NEEDS_REVISION · commit 3b6a044

One CRITICAL finding (V01) is corrected in the plan and must be confirmed by a second round. No answer of the project owner is missing. Java paths are below `backend/src/main/java/vn/anlogistics/tms/`, app paths below `frontend/apps/`.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-201, ENG-501 and ENG-502; tab 7 "Mật khẩu do quản trị đặt phải đổi ở lần đăng nhập đầu" is met only with V05 | `docs/07-bao-mat.md:10`, `docs/improvement-plan/03-engineering-backlog.md` |
| 2 Existing implementation | The three facts are true; one statement in section 6 is false (V04) | Section 3 of the plan, all rows now VERIFIED |
| 3 Reuse | `sendWaitingSos`, `readSosNotice`, `clearCachedSession`, `revokeAllForUser` as a pattern | `driver/src/sync/syncEngine.ts:285`, `driver/src/trips/sosNotice.ts`, `driver/src/session/sessionCache.ts:32` |
| 4 Feasibility, architecture | OK. The check stays in `identity`; no new use case, marker or event | `identity/infrastructure/SecurityConfig.java:144-187` |
| 5 Database | No migration needed; `must_change_password` exists | `V202612020900__identity_create_authz_tables.sql` |
| 6 API | Additive: one error code, one `errors[]` code | `shared/ErrorCode.java`; no error codes in `api/openapi.yaml` |
| 7 Security | Corrected (V03, V04, V05) | See below |
| 8 Transactions, failure | Corrected (V01, V02, V09, V10) | See below |
| 9 Tests | Five added; one existing assertion must change (V11) | `LoginUseCaseTest.java:106`; `TestAccounts` always writes the flag as `false` |
| 10 Criteria | Five added; T03-AC1 clarified | Source criteria unchanged |
| 11 Tasks | OK. T01 and T03 share no file; T02 waits for T01 and shares no file with T03 | File lists in section 7 |

### Findings

**EP-008-V01 · CRITICAL · FIXED** – A waiting SOS stays on the phone while the forced screen is open. The sync engine runs only on `home` (`driver/src/App.tsx:166-176`), so the server rule "allow the event batch, so that SOS is never lost" has no effect on this screen. Example: SOS pressed without a network, password reset by the office, login with the temporary password. This is the same gap as EP-004-V26, which was CRITICAL. Correction: `sendWaitingSos` every 20 seconds and the SOS notice with the duty number, as on `upgrade-required`; T01-AC2 and TC-008-U2.

**EP-008-V02 · MAJOR · FIXED** – The plan did not say where the app checks the flag. `resolveSession` calls `/me`, then bootstrap, and treats every 403 as the end of the session: it deletes the trips and shows the login (`driver/src/session/resolveSession.ts:33-48`). With T02 bootstrap answers 403, so a check after bootstrap would send every new driver from login to login. Correction: check between the two calls.

**EP-008-V03 · MAJOR · FIXED** – The list of allowed requests lacks `POST /auth/login`. The filter sees the old cookie also on a login, so a phone or browser with such a session could never log in again, not even with another account. The filter also runs for `/p/**` and `/t/**`; the check must be limited to `/api/v1/**`. On the phone, the cached session must go when the flag is set; otherwise a restart without a network opens the trips, against T01-AC1. T02-AC4, TC-008-U1 and TC-008-I1 added.

**EP-008-V04 · MAJOR · FIXED** – "Changing the password must end the other sessions of the user, as today" is not true today. `ChangeOwnPasswordUseCase` does not use `UserSessionStore`; only the reset by an administrator ends sessions (`ResetUserPasswordUseCase`). Someone who logged in with the temporary password would stay logged in, for a driver up to 30 days. Correction: part of T02, with T02-AC2.

**EP-008-V05 · MAJOR · FIXED** – The new password may equal the present one: neither the use case nor `PasswordPolicy` compares them. The flag would be cleared while the administrator still knows the password, which is the effect that AUD-07 describes. Correction: `PASSWORD_UNCHANGED`, T02-AC3.

**EP-008-V06 · MAJOR · FIXED** – `AppLayout.tsx:235` opens the live stream by permission only, also on `/change-password`. With T02 it gets 403, and `EventSource` does not reconnect after such an answer. After the change `enabled` stays the same, so the dispatcher works on a board without live updates until a reload. Correction: open it only without the flag.

**EP-008-V07 · MAJOR · OPEN** – "Raise `driver.min_app_version`" does not protect old apps. 426 comes from the use cases (`execution/application/GetDriverBootstrapUseCase.java:76-84`), and the filter answers 403 before them. The old app then shows the login again and again. Condition, to be met in EP-008-T02: release it only with or after T01 and before the pilot, and check on staging that no phone uses an older app. If this order cannot be kept, bootstrap must be allowed while the flag is set, which needs a new verification.

**EP-008-V08 · MAJOR · FIXED** – "Both apps lead the user to the password page on that code" had no files. `api-client` reacts only to 401, and `classifySyncError` makes 403 a `SERVER_ERROR` (`driver/src/sync/syncRetry.ts:10-26`), so a session on `home` would show nothing. Files, handling and TC-008-U4 added, also `UserSessionStore`, `MeController`, tab 5 and the errata log.

**EP-008-V09 · MINOR · CLOSED** – `ChangeOwnPasswordUseCase` reads the user without a lock. An own change that runs at the same time as a reset can overwrite the reset and clear the flag. Now `for update`, order users then sessions, as in the reset.

**EP-008-V10 · MINOR · CLOSED** – Connection lost after success: the source names the case but no behaviour. A second try would report a wrong present password. Now the app asks `/me` again. In the voluntary path the flag cannot tell the difference; the text of the error should then suggest to try the new password.

**EP-008-V11 · MINOR · CLOSED** – T03: `lockedAccountIsRejectedEvenWithCorrectPassword` asserts that no hash runs and must change on purpose. The length limit exists already (`identity/web/AuthController.java:42-43`). 422 and 429 come before the lookup and reveal nothing, so T03-AC1 does not cover them.

**EP-008-V12 · INFO · OPEN** – After T03 only a wrong password for an active account still writes to the database (`recordFailedLogin`). The difference should be small beside the hash; it was not measured.

### Not checked

- NEEDS_VERIFICATION: that `EventSource` stays closed after a 403 was taken from the standard, not tried in a browser. The correction is right in both cases.
- No test was run; this round read code and documents only. `*IT` and Playwright run in CI.

## Round 2 · 2026-12-24 · APPROVED_WITH_CONDITIONS · commit 3b6a044

Checked: the findings of round 1, the sections changed since then, and the code that they touch. No BLOCKER or CRITICAL finding is open. Application code has not changed since round 1. The tests that round 1 calls `TC-008-U1`, `U2`, `U3`, `U4` and `I1` are now `TC-201-U2`, `TC-201-U3`, `TC-501-U2`, `TC-501-U3` and `TC-501-I2` (V13).

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Pass | Section 2 unchanged; T01-AC1 and T02-AC1 as in the source, T03-AC1 only clarified (V11) |
| 2 Existing implementation | Pass | `resolveSession.ts`, `syncEngine.ts`, `DriverHomeScreen.tsx`, `AppLayout.tsx`, `IdempotencyFilter.java` read |
| 3 Reuse | Corrected (V14) | Questions at logout, `DriverHomeScreen.tsx:130-155,280-300` |
| 4 Feasibility, architecture | Pass | `users` and `user_sessions` are both in `identity`; the session ID reaches the use case as in `AuthController.logout` |
| 5 Database | Pass | No change |
| 6 API | Pass | Additive |
| 7 Security | Pass, with V15 | Disabling a user already ends the sessions (`UpdateUserUseCase.java`) |
| 8 Transactions, failure | Pass | The security chain answers before `IdempotencyFilter` (`@Order(0)`, after -100), so a 403 is not stored and replayed after the change |
| 9 Tests | Corrected (V13) | IDs `TC-008-U2` to `U4` stand in `driver/src/sync/syncRetry.test.ts` |
| 10 Criteria | Pass | Each has a test in section 8 |
| 11 Tasks | Pass | T01 and T03 share no file; T02 follows T01 |

### Findings

**Round 1:** V01 to V06 and V08 are confirmed and CLOSED.

- **V01:** `sendWaitingSos` needs only the owner, which `claimLocalTrips` sets before the check, and it works while the engine is stopped (`driver/src/sync/syncEngine.ts:285-308`). The duty number is kept apart from the session (`driver/src/trips/sosNotice.ts:10-16`).
- **V02, V03:** The return between `/me` and bootstrap never reaches the `catch` that calls `forgetSession`. `claimLocalTrips` keeps trips and outbox of the same driver.
- **V04:** `user_sessions` is keyed with the same `session.getId()` that the controller can pass; the ID does not change after the login.

**EP-008-V07 · MAJOR · OPEN** – Unchanged. Condition, to be met in EP-008-T02: release it only with or after T01 and before the pilot; check on staging that no phone uses an older app.

**EP-008-V13 · MINOR · CLOSED** – The new test IDs of round 1 collide with those of ENG-008. Renamed after the tasks ENG-201 and ENG-501.

**EP-008-V14 · MINOR · CLOSED** – `handleLogout` can answer with a question (lost photos, work that stays on the phone). Only the home screen can show it, so logout on the forced screen would do nothing in these cases. The part is shared now.

**EP-008-V15 · MINOR · CLOSED** – Two places were too vague. A comparison of the raw URI could refuse `events%3Abatch`, and with it an SOS; use the path patterns of Spring Security. `api-client` has a callback only for 401, so the admin app reacts in `QueryCache` and `MutationCache`.

**EP-008-V16 · MINOR · CLOSED** – If the callback of the sync engine only changed the screen, the cached session would stay and a restart without a network would open the trips. It runs `resolveSession` again.

**EP-008-V12 · INFO · OPEN** – Unchanged.

### Not checked

- `EventSource` after a 403: still not tried in a browser; the correction is right in both cases.
- No test was run; this round read code and documents only. `*IT`, Playwright and the trial on a device run later (CI, staging).
