# EP-008 - Review

## Round 1 · 2026-12-24 · APPROVED_WITH_CONDITIONS · uncommitted diff on `feat/ENG-201-password-change` against 3b6a044

Reviewed: `git diff 3b6a044` (35 files) and the new files of T01 and T02. The review ran in the session that wrote the code, so it is not independent. No changes of others were in the working tree.

### Conditions

1. V07: merge and release T01 and T02 together, before the pilot. Both are on one branch; close V07 when they are merged together.
2. CI: the `*IT` suite and Playwright in the PR are green.
3. Manual trial TC-201-E1 and TC-501-E1 on a running stack.

### Findings

**EP-008-R01 · MINOR · OPEN** – A gateway error after a successful change is reported as "not changed" (T01).
- Place: `frontend/apps/driver/src/screens/ChangePasswordScreen.tsx`, `handleError`. Only errors without an HTTP answer ask `/me` again; every other `ApiError` except 401 shows "Chưa đổi được mật khẩu. Vui lòng thử lại."
- Reproduce: the server commits the change, the proxy answers 502 or 504. Done with a temporary test, which was removed: `POST /me/password` answers 504 and `/me` has no flag any more; the screen shows "Chưa đổi được", and `/me` is not called.
- Business impact: the driver tries again and reads "Mật khẩu hiện tại không đúng", because the new password is already valid. On the forced screen only reopening the app or a new login helps. Rare: it needs a proxy timeout or a restart at that moment.
- Technical impact: V10 is met for a lost connection only.
- Correction: treat 5xx like a lost connection. Add the case to `ChangePasswordScreen.test.tsx`.

**EP-008-R02 · MINOR · OPEN** – Nothing tells users that a password change logs out their other devices (T02).
- Place: `docs/huong-dan/quan-tri.md:4-8`, `docs/huong-dan/tai-xe.md` (section "Mật khẩu"), the forms of both apps.
- Scenario: a dispatcher works in two browsers and changes the password in one. The other goes to the login page in the middle of the work.
- Business impact: confusion and calls to the administrator; unsaved input in the other window is lost.
- Correction: one sentence in both guides, and one below the button in both forms.

**EP-008-R03 · INFO · OPEN** – On the forced screen the logout cannot remove the push subscription on the server.
- Place: `App.tsx`, `handleLogout`; `SecurityConfig.SessionTrackingFilter`, list of allowed paths. Reproduced: `DELETE /driver/push-subscriptions` gets 403, the app ignores it, the logout goes on.
- Impact today: none expected in the browser and the Android app, because `endSession` also removes the subscription on the phone and the server deletes it at the next 404 or 410. The iOS shell (APNs, not built) has no such second way.
- Correction: allow this path when the iOS shell is built. This changes the approved list, so it needs a decision.

**EP-008-R04 · INFO · OPEN** – The forced screen has no SOS button. A waiting SOS is sent, but a new one cannot be raised, and the duty number shows only when an SOS exists. Tab 5 asks for the button on the home and trip screens only, so no rule is broken. It matters if the office resets a password during a trip. The owner may want the duty number on this screen always.

**EP-008-R05 · INFO · OPEN** – Test gaps: the logout question about a remaining SOS with its call button is tested on the home screen, not on the forced screen; the row lock of V09 has no concurrency test; the web tests of T02 were not seen failing first. By reading, the admin test fails without the change: the stream would open, and `me` would stay fresh for 60 seconds.

**EP-008-R06 · INFO · OPEN** – NEEDS_VERIFICATION: a test of EP-007 (`resolveSession.test.ts`, "tải lại chuyến IN_PROGRESS") failed once under load. It checks after a fixed wait. Watch it in CI.

**EP-008-R07 · INFO · OPEN** – About 720 added lines in tracked files plus the new files, more than the 400 of the conventions. A large part is tests and documents.

### Checked without a finding

| Area | Evidence |
| --- | --- |
| Refused by default | The filter covers `/api/v1/**` and has a short list of method and path; `anyRequest().denyAll()` closes the rest. TC-501-U1, TC-501-I1 for 5 roles |
| Order of the checks | Revoked session first, then the flag. A session without a row in `user_sessions` still follows the flag |
| Login with an old cookie | Only `POST /auth/login` skips the check of the revoked cookie; other paths still answer 401. A login gets a new session ID |
| Change against login or reset at the same time | All three lock or update the user row first, then the sessions. A login that commits before the change is revoked by it; one after it reads the new hash. A reset after the change ends all sessions, a change after the reset sees the new hash and is refused |
| Recorded work and SOS | `resolveSession` decides before bootstrap; outbox, photos and trips stay (TC-201-U2, U3). Handover and uploads are allowed |
| Login time | Exactly one hash on each refused path, with the parameters of the present encoder (TC-502-U1); counter unchanged for locked and inactive accounts |
| Personal data | Passwords are neither stored nor logged; no new log lines |
| API and database | No migration; `openapi.yaml` unchanged and equal to the generated one; one query per request, as before |
| Specification | Tabs 4, 5, 7 and Đ-67 agree with the code |

### Not reviewed

- CI and Playwright: there is no PR yet.
- The behaviour on real phones, and of an old app version against the new server (V07).
- An open live stream (`/stream`) of a revoked session stays open until its timeout. This is older than the plan; the messages are only hints to reload.

## Round 2 · 2026-12-25 · APPROVED_WITH_CONDITIONS · eadea32 on `feat/ENG-201-password-change` against 3b6a044 (PR https://github.com/anhduc3820/an-logistics/pull/119)

Reviewed: the whole production diff again, because round 1 was not independent; the corrections of R01 and R02; the test commit eadea32; the CI results. The working tree was clean, and `master` has not moved since the base commit.

### Conditions

1. V07: merge and release T01 and T02 together, before the pilot. Both are in one PR, which is not merged yet, so V07 stays open and T02 stays REVIEW_REQUIRED.
2. Manual trial TC-201-E1 and TC-501-E1 on a running stack. No Playwright flow uses an account with the flag.

Condition 2 of round 1 (CI) is met: [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51628616161).

### Findings of round 1

- **EP-008-R01 · CLOSED** – `ChangePasswordScreen.tsx`, `handleError`: only answers below 500 count as a refusal; 5xx asks `/me` like a lost connection. If the result is not known, the text says so and explains the message about the wrong present password. Tests for 500, 502 and 504 after a successful change, and for 504 without one.
- **EP-008-R02 · CLOSED** – The sentence is in both forms and in both guides, with a test for each app.
- **EP-008-R03, R04, R05, R07 · INFO · OPEN** – unchanged.
- **EP-008-R06 · INFO · OPEN** – The test did not fail in either CI run of the PR. The cause is still not proven.

### New finding

**EP-008-R08 · MINOR · OPEN** – The admin app shows no message when the connection is lost during the password change (T02).
- Place: `frontend/apps/admin/src/features/auth/ChangePasswordPage.tsx:58` (`problem` is `null` for every error that is not an `ApiError`), `frontend/packages/ui/src/FieldErrorsAlert.tsx` (shows nothing for `null`), `frontend/apps/admin/src/lib/api.ts` (`onApiError` handles only `PASSWORD_CHANGE_REQUIRED`).
- Scenario: an office user with a temporary password presses the button and the connection drops. The button stops loading and nothing else happens. If the server had already saved the change, the next try answers that the present password is wrong. Found by reading; not run.
- Business impact: a new office user does not know whether the password was changed and may call the administrator. A new login with the new password works.
- Technical impact: the page is older than this plan, but since T02 every new office user must pass it. The driver app handles the same case (V10, R01).
- Correction: show a message for errors that are not an `ApiError`, and refresh `['me']` after such an error or a 5xx, so that `AppLayout` goes on if the flag is gone. Add the case to a test of the page.

### Checked without a finding

| Area | Evidence |
| --- | --- |
| First CI run, red (TC-201-U3) | Read as a defect of the test, not of the app: nothing in that test starts `syncNow` on the forced screen, so `ev-1` came from the unfinished sync of the test before. eadea32 waits for open runs and changes no assertion |
| Full sync on the forced screen | A tap on a push notification can start `syncNow` there. The server accepts the recorded work; the 403 for the trips opens the same screen again |
| Logout on the forced screen | A logout run ends in `settleLogout`, before trips are pulled, so no 403 can reopen the session during the logout |
| Revoked sessions | Every revocation of other sessions also deletes the row in `spring_session`; the exception for the login path therefore opens nothing else |
| Photos before the change | `POST /driver/uploads` is the only server path that an upload needs; the photo itself goes to S3 |
| New path without a rule | Refused by default for an account with the flag, because the list names what is allowed |

### Not reviewed

- The behaviour on real phones, and of an old app version against the new server (V07).
- The two manual trials above.

## Round 3 · 2026-12-25 · APPROVED_WITH_CONDITIONS · ffc6ac4 on `feat/ENG-201-password-change` against 3b6a044 (PR https://github.com/anhduc3820/an-logistics/pull/119)

Reviewed: the correction of R08 (04a25a2), the production diff of the backend and of both apps, the integration and filter tests, the changes of the specification, and the CI results. The working tree was clean, and `master` has not moved since the base commit.

### Conditions

1. R09 is corrected before the merge. It is small, and the branch is still open.
2. V07: merge and release T01 and T02 together, before the pilot. The PR is not merged yet, so V07 stays open.
3. Manual trial TC-201-E1 and TC-501-E1 on a running stack.

CI is green for the reviewed commit: [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51632490606).

### Earlier findings

- **EP-008-R08 · CLOSED** – `ChangePasswordPage.tsx`: a lost connection or a 5xx asks `/me` again on the forced page and goes on if the flag is gone; otherwise the page says that the result is not known. A voluntary change never counts as done this way, because its flag was already off. Six cases in `ChangePasswordPage.test.tsx`; five of them failed before the correction (plan, section 11).
- **EP-008-R03, R04, R05, R07 · INFO · OPEN** – unchanged.
- **EP-008-R06 · INFO · OPEN** – did not fail in this CI run either. The cause is still not proven.

### New finding

**EP-008-R09 · MINOR · OPEN** – After a failed login on a live session, the password change also ends the present session (T02).
- Place: `backend/src/main/java/vn/anlogistics/tms/identity/web/MeController.java:44-47` passes `session.getId()` as the session to keep. `identity/web/AuthController.java:61-65` calls `changeSessionId()` before the password is checked. After a refused login the session has a new ID, but `user_sessions` and `TmsUserPrincipal.sessionPrimaryId` keep the old one. `UserSessionStore.revokeExcept` then finds no row to keep and revokes the row of the present session.
- Reproduced on a copy of ffc6ac4 with real PostGIS and Redis (temporary test in `AuthFlowIT`, not in the repository): login; login again with the same cookie and a wrong password: 401 and a new cookie; `GET /me`: 200; `POST /me/password`: 204; `GET /me`: 401 `SESSION_REVOKED`. The 10 existing tests of the class passed in the same run.
- Scenario: an office user is logged in, opens `/login` in a second tab (the page does not redirect a logged-in user) and mistypes the password. A later password change logs them out.
- Business impact: small and rare. The new password is saved and works; the user logs in again, but reads that the session was revoked.
- Technical impact: EP-008-T02-AC2 is not met in this case. The error is on the safe side: no other session stays open.
- Correction: pass the `sessionPrimaryId` of the logged-in principal, which the filter also uses. Add the steps above as a test. By reading only: `AuthController.logout` also uses `session.getId()`, so after the same steps the logout would not mark the row in `user_sessions`. That is older than this plan; the session itself still ends.

### Checked without a finding

| Area | Evidence |
| --- | --- |
| Security of the changed session ID | The filter looks up the ID of the principal, so a reset by an administrator still ends such a session |
| Account without a row | `stateOf` answers "revoked" when the user does not exist: refused by default |
| Reset against own change | The reset updates the user row, then the sessions; the own change locks the same row first. Same order, no deadlock |
| Cost per request | One statement with two lookups by primary key, as many statements as before |
| Specification | Tabs 4, 5, 7, Đ-67 and both guides agree with the code; the list of allowed paths in tab 7 equals the one in `SecurityConfig` |

### Not reviewed

- The behaviour on real phones, and of an old app version against the new server (V07).
- The two manual trials above.

## Round 4 · 2026-12-25 · APPROVED_WITH_CONDITIONS · 3a6d894 on `feat/ENG-201-password-change` against 3b6a044 (PR https://github.com/anhduc3820/an-logistics/pull/119)

Reviewed: the changes since round 3 (`git diff ffc6ac4..3a6d894`: `MeController`, `AuthFlowIT`, plan documents) and the CI results. The correction of R09 was written in the same session as this round, so this round is not independent; its proof is the test and the CI run. The working tree was clean.

### Conditions

1. V07 (MAJOR, a release condition, not a defect of the code): merge and release T01 and T02 together, before the pilot. The PR is still open, so V07 stays open and T02 stays REVIEW_REQUIRED.
2. Manual trial TC-201-E1 and TC-501-E1 on a running stack.

CI is green for the reviewed commit: [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51636240154).

### Earlier findings

- **EP-008-R09 · CLOSED** – `MeController.changePassword` keeps the session with the `sessionPrimaryId` of the logged-in principal, the same ID that `SessionTrackingFilter` checks. `tc501i2_failedLoginBeforeTheChangeDoesNotEndThePresentSession` failed with the old controller and passes now, also in CI. It also checks that another session of the user still ends. EP-008-T02-AC2 is confirmed.
- **EP-008-R03 to R07 · INFO · OPEN** – unchanged. R06 did not fail in this CI run.

### New finding

**EP-008-R10 · INFO · OPEN** – Logout after a failed login on a live session does not mark the row in `user_sessions` (OBSERVED by reading, not run; older than this plan).
- Place: `backend/src/main/java/vn/anlogistics/tms/identity/web/AuthController.java`, `logout`: it passes `session.getId()`, which the failed login has changed; `UserSessionStore.markLoggedOut` then finds no row.
- Scenario: the first steps of R09, then logout.
- Impact: the HTTP session ends, so nothing stays open. The list of sessions may still show the ended one.
- Correction: pass the ID of the principal, as in R09, with a test. Outside this plan.

### Not reviewed

- The behaviour on real phones, and of an old app version against the new server (V07).
- The two manual trials above.

## Round 5 · 2026-12-25 · APPROVED_WITH_CONDITIONS · 2fae69a on `feat/ENG-201-password-change` against 3b6a044 (PR https://github.com/anhduc3820/an-logistics/pull/119)

Reviewed: the changes since round 4 (`git diff 3a6d894..2fae69a`: only the plan and this report) and the state of the PR. No code changed, so the code was not reviewed again. Same session as the correction of R09, so not independent.

- CI is green for 2fae69a: [CI run](https://github.com/anhduc3820/an-logistics/actions/runs/51638184354).
- **EP-008-V07 · MAJOR · OPEN** – the PR is not merged yet (state OPEN, no conflict with `master`). T02 stays REVIEW_REQUIRED.
- R03 to R07, R10 and V12 (INFO) are unchanged. No new finding.

Conditions and the list of what was not reviewed are those of round 4.

## Round 6 · 2026-12-25 · APPROVED · merge commit 53c367c on `master` (PR https://github.com/anhduc3820/an-logistics/pull/119)

Reviewed: the merge. `git diff 2fae69a origin/master` is empty, so `master` has exactly the content that CI checked. Same session as the correction of R09, so not independent.

- **EP-008-V07 · CLOSED** – T01 and T02 came to `master` in one merge, and nothing was deployed (the staging workflow is switched off), so every release from `master` has both. An old app version against the new server was not tried; the condition for the pilot stays: install the app from this release or a later one.
- **EP-008-T02** is ACCEPTED: all criteria confirmed, no `CI_PENDING` row, no open finding above INFO.
- Open, all INFO: V12, R03 to R07, R10.

Not run: the manual trials TC-201-E1 and TC-501-E1, and any trial on real phones.
