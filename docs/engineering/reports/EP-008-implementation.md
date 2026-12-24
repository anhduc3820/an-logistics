# EP-008 - Implementation report

## Batch 1 · 2026-12-24 · T01, T02, T03 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| T01 | `resolveSession.ts`, `App.tsx`, `driverApi.ts`, `DriverHomeScreen.tsx`, `UpdateRequiredScreen.tsx`, `vi.ts`; new `ChangePasswordScreen.tsx`, `LogoutControl.tsx`, `SosNoticeCard.tsx`; tests `ChangePasswordScreen.test.tsx` and `App.password.test.tsx` (new), `resolveSession.test.ts`, `App.test.tsx`, `App.handover.test.tsx`; tab 5, driver guide | Before: `resolveSession.test.ts` 2 failed, 12 passed. After: `npx vitest run` in the driver app: 285 passed |
| T02 | `SecurityConfig`, `UserSessionStore`, `UserAuthStore`, `ChangeOwnPasswordUseCase`, `MeController`, `ErrorCode`; `errors.ts`, admin `api.ts` and `AppLayout.tsx`, driver `App.tsx`, `syncRetry.ts`, `syncEngine.ts`; tests `PasswordChangeFilterTest` (new), `ChangeOwnPasswordUseCaseTest`, `ProblemDetailsFactoryTest`, `AuthFlowIT`, admin `App.test.tsx`, driver `App.password.test.tsx`, `syncRetry.test.ts`; tabs 4, 5, 7; Đ-67; `CLAUDE.md`, `AGENTS.md` | Before: Tests run: 28, Failures: 14. After: `AuthFlowIT` in WSL: Tests run: 10, Failures: 0 |
| T03 | `LoginUseCase`, `LoginUseCaseTest`; tab 7; Đ-67 | Before: 7 failures in `LoginUseCaseTest`. After: Tests run: 11, Failures: 0 |

Suites at the end: `./mvnw -o -B verify -DskipITs`: Tests run: 1145, Failures: 0, Errors: 0. `pnpm verify`: exit 0, admin 118 and driver 287 passed.

Integration tests, both shards of `pr.yml`, ran in WSL on real PostGIS and Redis: 163 and 1109 run, 0 failures. The generated `openapi.yaml` equals the one in the repository. `CI_PENDING`: the same suite and Playwright in the PR.

Deviations from the plan:

- **T02, login with the cookie of a revoked session.** The new integration test found a defect that existed before: `SessionTrackingFilter` also checked the old cookie on `POST /auth/login` and answered 401 `SESSION_REVOKED`, so that device could not log in again. Ending the other sessions after a password change would make this frequent. The filter now skips this check for the login path only (Đ-67, point 4).
- T02: a logged-in session whose user row does not exist is treated as revoked. Users are never deleted, so this is only a safe default.
- T01: the shared logout part is a new file, `LogoutControl.tsx`, and the SOS notice is `SosNoticeCard.tsx`. In the shift tab the text that explains a blocked logout now stands beside the button instead of at the top.
- Files outside the list: `ProblemDetailsFactoryTest` (table of codes of tab 4, now 22), `App.handover.test.tsx` (new field in the mock), `AGENTS.md` (range of Đ, was still Đ-65).
- `lockedAccountIsRejectedEvenWithCorrectPassword` now asserts exactly one hash, as V11 demands.
- T01: only the `resolveSession` tests were seen failing first; the screen tests were written before the screens, but not run before them. The web tests of T02 were run only together with the code.

Open issues:

- **V07 (condition):** old driver apps do not know the new code and read the 403 at start as a lost session. Release T02 with or after T01, before the pilot (Đ-67, point 6). To check on staging.
- **V12:** a small time difference remains, because only a wrong password of a usable account writes the counter.
- TC-201-E1 and TC-501-E1 (manual or e2e) were not run.
- One test of EP-007 (`resolveSession.test.ts`, "tải lại chuyến IN_PROGRESS") failed once while Maven ran at the same time. It then passed 4 of 4 times alone and in the second `pnpm verify`. It waits a fixed time before it checks, so load is the likely cause, but this is not proven. The test was not changed.

Next task: none; `/review-plan EP-008`

## Batch 2 · 2026-12-24 · corrections of review round 1 (R01, R02) · not committed

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R01 | `ChangePasswordScreen.tsx`: 5xx is handled like a lost connection and asks `/me`; `vi.ts`; `ChangePasswordScreen.test.tsx` | Before: 6 failed, 16 passed (with R02). After: 22 passed |
| R02 | One sentence in both forms (`ChangePasswordScreen.tsx`, `ChangePasswordPage.tsx`, both `vi.ts`) and in the guides `tai-xe.md`, `quan-tri.md`; admin `App.test.tsx` | Admin before: 1 failed, 3 passed. After: 4 passed |

`pnpm verify`: exit 0, admin 118 and driver 293 passed. The backend did not change, so its suites were not run again.

Deviations from the plan: `ChangePasswordPage.tsx`, admin `vi.ts` and `quan-tri.md` are not in the file list; R02 needs them.

Open issues: R03 to R07 (INFO) stay open. V07, CI and the manual trials as before.

Next task: none; `/review-plan EP-008` after CI

## Batch 3 · 2026-12-25 · correction of review round 2 (R08) · 04a25a2

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R08 | Admin `ChangePasswordPage.tsx`: after a lost connection or a 5xx the forced page asks `/me`; flag gone means changed, otherwise the page says that the result is not known; `vi.ts`; new `ChangePasswordPage.test.tsx` | Before: 5 failed, 1 passed. After, with `App.test.tsx`: 10 passed |

`pnpm verify`: exit 0, admin 124 and driver 293 passed. The backend did not change, so its suites were not run again.

Deviations from the review: refreshing `me` alone is not enough, because `AppLayout` leads to the password page but never away from it. The page therefore goes on by itself, as after a normal success. The voluntary change cannot be checked with the flag, so it only shows the message, as in the driver app.

Open issues: R03 to R07 (INFO), V07, CI for this correction and the manual trials.

Next task: none; `/review-plan EP-008` after CI and the merge

## Batch 4 · 2026-12-25 · correction of review round 3 (R09) · 284c942

| Finding | Files changed | Tests (command, result line) |
| --- | --- | --- |
| R09 | `MeController.java`: the session to keep is `sessionPrimaryId` of the logged-in principal, not `HttpSession.getId()`; new test `tc501i2_failedLoginBeforeTheChangeDoesNotEndThePresentSession` in `AuthFlowIT` | `AuthFlowIT` in WSL, before: Tests run: 11, Failures: 1. After: Tests run: 11, Failures: 0 |

`./mvnw -o -B verify -DskipITs`: Tests run: 1145, Failures: 0. `OpenApiExportIT` generates the same `openapi.yaml`. The frontend did not change, so its suites were not run again.

Deviations from the review: none. The controller reads the ID with an expression of `@AuthenticationPrincipal`, because `web/` must not use the principal class of `infrastructure/`.

Open issues: `AuthController.logout` still uses `HttpSession.getId()`. After the same steps the row in `user_sessions` stays open, although the session ends (found by reading, older than this plan). R03 to R07 (INFO), V07, CI for this correction and the manual trials.

Next task: none; `/review-plan EP-008` after CI and the merge
