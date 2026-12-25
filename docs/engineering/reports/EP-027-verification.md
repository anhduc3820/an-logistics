# EP-027 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

All four tasks can start without AWS. T02 is more urgent than its priority P3 says, because usable session IDs leave the server through the API.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as the source. T01 changes Đ-12 and tab 7 (V05) | `docs/07-bao-mat.md` |
| 2 Existing implementation | True; the open question of T02 is answered (V01) | `AuthController.java:65` |
| 3 Reuse | Bucket table and `SecurityProperties` reused | `LoginRateLimiter.java` |
| 4 Feasibility, architecture | Event instead of a call (V06) | `docs/01-kien-truc.md` |
| 5 Database | T02 needs one migration | `V202612040900__shared_create_session_and_rate_limit.sql:33` |
| 6 API | T02 changes the meaning of the ID, not its type (V01) | `UserController.java:125-142` |
| 7 Security | V01, V02, V05 | Findings |
| 8 Transactions, concurrency | Late answer of the first request corrected (V03) | `IdempotencyStore.java` |
| 9 Tests | Extended for V01 and V03 | Section 8 |
| 10 Criteria | T04-AC1 tried by hand (V07) | Findings |
| 11 Tasks | Independent | Section 7 |

### Findings

**EP-027-V01 · MAJOR · FIXED** – `AuthController.java:65` stores `session.getId()`, which in Spring Session is the value of the cookie (encoded there in Base64), not the primary ID; the column name misleads. `ListUserSessionsUseCase.java:49` returns it to everyone with `user.manage`, `POST /users/{id}/sessions/{sessionId}/revoke` carries it in the address, and the audit entry stores it. An administrator could use the session of another person without a trace. Read in the code, not executed. Correction: outside the store only the SHA-256 is used, as ID in the list, in the address and in the audit entry; the way "NOT_NEEDED" is closed.

**EP-027-V02 · MAJOR · OPEN** – The source gives the backup as reason. Every session that is still usable is also in `shared.spring_session.session_id`, in clear text, and the library needs it there. T02 closes the exposure through the API, but not through a backup; that needs encrypted backups (EP-009 and tab 8). Condition: the owner accepts this. Rows are deleted with `encode(sha256(convert_to(session_id, 'UTF8')), 'hex')`, so the clear value is not needed. Before the first production release one migration is enough.

**EP-027-V03 · MAJOR · FIXED** – `complete` and `release` find the row by user and key only (`IdempotencyStore.java`). Request A runs longer than 5 minutes, B takes over, A then writes or deletes the row of B. Correction: the takeover sets a new `created_at`; `complete` and `release` apply only to the `created_at` of the own claim. A takeover needs the same body hash.

**EP-027-V04 · MAJOR · OPEN** – If the server stops after the commit and before `complete`, today's 409 for 24 hours is annoying but safe; with T03 the repeated POST creates a second order. The source accepts this and asks for a list. Condition: the list is in the PR and the owner agrees before the merge.

**EP-027-V05 · MAJOR · OPEN** – "A much higher number" is not a number, and 5 attempts in 15 minutes are in the specification. Proposed: 5 per pair of account and address in 15 minutes, 50 per account in 15 minutes, the general limit of 20 per minute and address stays; all in `SecurityProperties`. The answer stays `UNAUTHENTICATED` with one hash calculation, also for a blocked pair and for unknown numbers (Đ-67). Condition: the owner confirms the numbers before T01 is merged.

**EP-027-V06 · MAJOR · FIXED** – The notification needs an event `shared.events.identity.AccountLocked` and a listener in `notification`. EP-013-V10 showed that the office web never reads notifications. Correction: event, listener and an audit entry; the text of tab 7 says where an administrator sees it.

**EP-027-V07 · MINOR · CLOSED** – Tried with `caddy:2.11.9` from `compose.yaml` and `max_size 2MB`: 1 MB passes; 5 MB gives 413 with and without a declared length. With a declared length nothing reached the app; a chunked body reached it up to 2 MB and was cut there. So T04-AC1 holds for declared lengths, and the app never gets more than the limit. The phone already treats 413 as `REFUSED` (`syncRetry.ts`).

**EP-027-V08 · MINOR · CLOSED** – Files needed by the tasks were not named. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- The takeover of a session with the listed ID was not executed.
- The longest real request was not measured; 5 minutes is the value of the source.
- The largest valid batch was not measured; T04 does it.
