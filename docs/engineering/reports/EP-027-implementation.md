# Implementation report · EP-027 - Additional protection of access and requests

## Batch 1 · 2026-12-26 · EP-027-T01 to T04

| Task | What changed | Main files |
| --- | --- | --- |
| T01 | 5 failures in 15 minutes block one account at one address; 50 lock the account, with an audit entry and a message to everyone with `user.manage` | `LoginRateLimiter`, `LoginUseCase`, `AccountLocked`, `AccountLockedListener` |
| T02 | `identity.user_sessions`, the API and the audit log hold SHA-256 of the session ID. The column is now `session_hash` | `UserSessionStore`, migration `V202612261400` |
| T03 | A claim without an answer can be taken over after 5 minutes, once, with the same body. A late first request can neither store its answer nor release the key | `IdempotencyStore`, `IdempotencyFilter` |
| T04 | Caddy answers 413 above 2 MB at `/api/*` | `infra/Caddyfile` |

Specification: tab 4, tab 7, Đ-72.

Notes for the review:

- **Objects that a retry after a crash can create twice** (no unique business key; condition of EP-027-V04): orders (`POST /orders`, also `/orders/{id}/split` and `/orders/{id}/return` as far as their state checks allow it), recurring orders, trips, corrections of a trip, parties of a customer, locations, documents of vehicles and drivers, leaves of drivers, vehicles and drivers of a carrier. Customers, contracts, carriers, vehicles, users, roles and vehicle types have a unique code, plate or phone number.
- The counter key of a pair contains the password hash, so a password set by an administrator works at once at the blocked address.
- A correct login clears the counter of its pair, not the counter of the account.
- The office web shows no notifications; an administrator sees the lock in the audit log, or as a push message in the driver app.
- Rolling back the application needs the old column name; there is no production release yet.
- **Open for the owner (EP-027-V02):** a backup still holds live session IDs in `shared.spring_session`. Only encryption of the backup protects them.
- Deviation: tests and code were written in the same step, not test first.
