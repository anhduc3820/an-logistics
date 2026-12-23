# 06 · API and Integration Audit

## 1. REST API

`api/openapi.yaml` describes 154 operations, generated from the code. CI fails if the file differs from the code or if a change breaks existing clients.

| Aspect | Assessment | Evidence |
| --- | --- | --- |
| Naming and versioning | Consistent plural paths under `/api/v1`; actions as `POST /…/{verb}` | `api/openapi.yaml` |
| Authorization | Each operation publishes its permission as `x-permission` | `api/openapi.yaml` |
| Errors | RFC 9457 with a stable `code`, field errors and warnings | `frontend/packages/api-client/src/problem.ts` |
| Concurrency | `version` in commands, 409 on conflict | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/AssignTripUseCase.java:35` |
| Idempotency | `Idempotency-Key` on creating requests, with a request hash | `backend/src/main/java/vn/anlogistics/tms/shared/web/IdempotencyFilter.java` |
| Pagination | Page and size, at most 200 | `backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java:46` |
| Generated client | Types come from the contract | `frontend/packages/api-client/` |

**Findings**

- **Idempotency is optional.** A request without the header is processed normally (`backend/src/main/java/vn/anlogistics/tms/shared/web/IdempotencyFilter.java:62-64`). The clients send it, by project rule. **Recommendation (P3):** require it on order creation if external clients are ever allowed.
- **A key can stay "in progress"** if the server stops at the wrong moment ([AUD-23](07-security-and-reliability-audit.md#aud-23)).
- **No body size limit** at the proxy ([AUD-23](07-security-and-reliability-audit.md#aud-23)).

## 2. Driver sync protocol

`POST /api/v1/driver/events:batch` accepts up to 50 events and answers for each one.

| Result | Phone's reaction | Assessment |
| --- | --- | --- |
| `APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE` | Remove the event and its photo | Correct |
| `CONFLICT` | Remove, reload trips, show a banner; the office gets a work item | Correct |
| `REJECTED` | Keep for ever, block logout | Dead end ([AUD-04](07-security-and-reliability-audit.md#aud-04)) |
| 426 | Process results, then ask for an update | Correct and careful |
| 400, 422 | Retry the same batch for ever | Jam ([AUD-03](07-security-and-reliability-audit.md#aud-03)) |
| 500 | Retry the same batch for ever | Right for a short outage, a jam for a repeatable error |
| 401 | Go to login, keep the queue | Right, but the queue needs an owner |

### Recommended behaviour

```mermaid
flowchart TD
  S[Send batch] --> R{Answer}
  R -- 200 or 426 --> A[Apply results per event]
  R -- network, 429, 503 --> B[Back off, keep the batch]
  R -- 400, 422 --> C{Batch size}
  R -- 500 repeated --> C
  C -- more than one --> D[Halve the batch and resend]
  C -- one --> Q[Quarantine the event, report it, continue]
```

**Compatibility warnings**

1. The current app treats every result it does not know as success and **deletes the event** (`frontend/apps/driver/src/sync/syncEngine.ts:273-276`). A new result value must therefore not be sent to old versions. Use the existing `REJECTED` value with a new `reasonCode`.
2. The server must not answer with fewer results than events before the client is updated: a full batch without results would loop.

## 3. File transfer

| Step | Control |
| --- | --- |
| Request an address | Permission, key owned by the company, size and type |
| Upload | Presigned PUT with checksum and encryption headers |
| Event arrives | Server checks existence, size, signature and checksum |
| View | Short-lived presigned address |

The design is good. In production it depends on the storage fix ([AUD-01](07-security-and-reliability-audit.md#aud-01)). The bucket's CORS rule allows only the system's domain, so a store wrapper with another origin would need a change.

## 4. External integrations

| System | Timeout and retry | Behaviour when down | State |
| --- | --- | --- | --- |
| S3 | None set explicitly | Event fails and is retried by the phone | Misconfigured: AUD-01, AUD-17 |
| Web Push, APNs | Per subscription; failures logged | Trip continues; 15-minute alert | Unproven |
| SES | Result stored per message | Marked as failed; no automatic retry was found | Unproven |
| Vietmap geocoding | Adapter present | Manual coordinates | No key |
| GPS provider | The interface asks for short timeouts | Phone samples | No adapter |
| Redis | 500 ms | Falls back to PostgreSQL | Tested in `CacheFallbackIT` |

**Observations**

- **Email is sent inside the listener's transaction** (`backend/src/main/java/vn/anlogistics/tms/notification/application/CustomerMessageListener.java`). A slow mail service holds a connection. At this volume that is acceptable; note it with AUD-17.
- **A failed email is not retried.** The message log shows it, so staff can act. A "send again" action would be a small P3 improvement.
- **The integration state is not visible to the administrator** ([AUD-06](07-security-and-reliability-audit.md#aud-06)).

## 5. Events between modules

- Events are plain records in `backend/src/main/java/vn/anlogistics/tms/shared/events/`, owned by the publishing module.
- Settlement events carry full snapshots, so no call back is needed.
- `CorrectionRequested` and `CorrectionApplied` exist; no event for a rejected correction was found. IMP-011 needs one, to know that a correction is no longer pending.

## 6. Integration priorities

| Order | Integration | Reason |
| --- | --- | --- |
| 1 | S3 | Everything about proof depends on it |
| 2 | Web Push | Replaces phone calls to drivers |
| 3 | GPS provider | Distance and position without relying on phones |
| 4 | Email | Optional per customer |
| 5 | Misa AMIS export | Saves double entry once amounts exist |
| 6 | Zalo ZNS | When the client's account is approved |

No message broker, API gateway or integration platform is justified by this list.
