# 09 · Target Architecture

## 1. Principles

1. **Keep the modular monolith.** It fits one team, one database and 12–20 trips a day.
2. **Change the edges, not the centre.** The findings concern the phone, storage, configuration and closing.
3. **A failure must be visible, limited and recoverable.**
4. **No new infrastructure without a measured need.** The table in [section 10](#10-technologies-considered-and-not-recommended) gives the reasons.

## 2. System context

```mermaid
flowchart TB
  disp([Dispatcher]) --> TMS
  acc([Accountant]) --> TMS
  dir([Director]) --> TMS
  adm([Administrator]) --> TMS
  drv([Driver]) --> TMS
  cus([Customer]) -- tracking and photo links --> TMS
  TMS[An Logistics TMS]
  TMS --> gps[GPS tracker provider]
  TMS --> geo[Vietmap]
  TMS --> push[Web Push / APNs]
  TMS --> mail[Email, later Zalo]
  TMS -- export file --> amis[Misa AMIS]
```

## 3. Containers

```mermaid
flowchart LR
  A[Admin SPA] --> C[Caddy]
  D[Driver PWA<br/>queue with owner and quarantine] --> C
  C --> API[TMS application]
  D -- presigned PUT --> S3P[(S3 proofs, exports)]
  API --> PG[(PostgreSQL + PostGIS)]
  API --> RD[(Redis, optional)]
  API --> S3P
  MIG[Migration job<br/>new, one-shot, owner role] --> PG
  PG --> BK[(S3 backups)]
  BK --> BK2[(Copy in a second account<br/>new)]
  API --> CW[CloudWatch]
```

New elements are a **one-shot migration job** and a **second backup copy**. Everything else exists in code.

## 4. Components that change

```mermaid
flowchart TB
  subgraph execution
    BATCH[Batch use case] --> PRE[Proof pre-check<br/>outside the transaction]
    PRE --> EV[Per-event processor<br/>isolates failures]
  end
  subgraph dispatch
    PLAN[Trip planning] --> OL[Shared lock on orders]
    ASG[Assignment] --> RL[Lock per vehicle, trailer, driver]
    CORR[Corrections]
  end
  subgraph order
    OA[OrderApi]
  end
  subgraph settlement
    RDY[Close readiness check]
    CLOSE[Close period]
    DISC[Discrepancy register]
  end
  OL --> OA
  CORR -- requested, applied, rejected --> RDY
  RDY --> CLOSE
  EV -. late events .-> DISC
  DISC --> NOTI[notification]
```

## 5. Domain model

```mermaid
classDiagram
  class Order {
    status
    version
  }
  class OrderPoint {
    type
    status
    attemptNo
  }
  class Trip {
    kind
    status
    version
  }
  class StopTask {
    status
    proofRequirements
  }
  class DriverEvent {
    eventId
    deviceTime
    result
  }
  class Proof {
    s3Key
    sha256
  }
  class StatementLine {
    data
    flags
  }
  class SettlementPeriod {
    status
    currentVersion
  }
  class StatementVersion {
    versionNo
    checksum
  }
  class PeriodDiscrepancy {
    source
    detectedAt
    resolution
  }
  Order "1" --> "*" OrderPoint
  Trip "1" --> "*" StopTask
  StopTask "*" --> "1" OrderPoint
  Trip "1" --> "*" DriverEvent
  StopTask "1" --> "*" Proof
  SettlementPeriod "1" --> "*" StatementLine
  SettlementPeriod "1" --> "*" StatementVersion
  SettlementPeriod "1" --> "*" PeriodDiscrepancy
```

`PeriodDiscrepancy` is the only new concept needed before go-live. If pricing is approved, `PriceList` and `PriceRule` belong to the contract, and amounts to the statement version.

## 6. Service responsibilities

| Module | Responsibility | Change |
| --- | --- | --- |
| `execution` | Accept and keep what the driver did | Isolate failures; check photos before the transaction |
| `dispatch` | Plan and control trips | Resource locks; follow-up when cancelling with goods on board |
| `order` | Order lifecycle | Offer a planning lock through `OrderApi` |
| `settlement` | Undisputed statements | Readiness check, discrepancies |
| `identity` | Who may do what | Enforce the password change; login limits |
| `notification` | Reach people | Report integration state |
| `shared` | Technical services | Configuration checks, event replay |
| `tracking` | Positions and distance | Real provider adapter |
| Others | Unchanged | – |

## 7. Major changes

### 7.1 Configuration checked at startup

| | |
| --- | --- |
| Why today is insufficient | A missing value falls back silently to a development default (AUD-01, AUD-06) |
| Change | In `prod`, refuse to start with local storage or missing buckets. Require each optional integration to be set explicitly, including `none`, and show the result to the administrator |
| Benefit | Errors appear at deployment, not at the first delivery |
| Risk | A new required value can stop a deployment. The previous version keeps running, and staging is checked first |
| Incremental path | Fix the values → log a warning → make it an error in `prod` |

### 7.2 A driver queue that always moves

| | |
| --- | --- |
| Why today is insufficient | One failing item stops all later ones (AUD-03, AUD-04) |
| Change | Server isolates each event. The phone splits refused batches, sets aside a failing item and stores the owner of each event |
| Benefit | Trip progress continues, and the office can resolve the exception |
| Risk | An event after a quarantined one may conflict. The existing conflict work item covers this |
| Incremental path | Client first, then server, because old clients delete events with unknown results ([06](06-api-and-integration-audit.md#recommended-behaviour)). The IndexedDB schema needs a new version, and existing rows are given to the current user |

### 7.3 Closing with a readiness check

| | |
| --- | --- |
| Why today is insufficient | Closing freezes whatever is there; late data is only logged (AUD-05) |
| Change | List open items before closing. Block on unprocessed events, and ask for acknowledgement of the rest. Record later data as a discrepancy |
| Benefit | A statement is complete, or its exceptions are known |
| Risk | More steps for the accountant. Acknowledgement keeps closing possible |
| Incremental path | Record discrepancies → show the check as information → require acknowledgement |

### 7.4 Locks for shared resources

| | |
| --- | --- |
| Why today is insufficient | Rules that span trips and orders are read without locks (AUD-13, AUD-14) |
| Change | Advisory transaction locks per vehicle, trailer and driver, in sorted order; a shared row lock on planned orders |
| Benefit | Warnings are complete, and a cancelled order cannot slip in |
| Risk | Deadlocks. Avoided by one fixed order: trip, then orders by identifier, then resources by identifier |
| Incremental path | Write the failing tests → add the locks → keep the tests |

### 7.5 Photo checks outside the transaction

| | |
| --- | --- |
| Why today is insufficient | Slow storage holds database connections (AUD-17) |
| Change | Check the photos first, then open the transaction and use the result. Set timeouts on the S3 client |
| Benefit | Storage problems stay limited to photo events |
| Risk | Small: the photo could be removed in between, but only the retention job deletes photos |
| Incremental path | Timeouts first, then move the check if IMP-005 shows a need |

### 7.6 Separate migration job

| | |
| --- | --- |
| Why today is insufficient | The app holds the owner password (AUD-20) |
| Change | A one-shot container migrates before the app starts; the app receives only its own account |
| Benefit | The append-only guarantee survives a compromise of the app |
| Risk | A new step in the deployment script. Test it with the existing script tests |
| Incremental path | Add the job on staging → remove the password from the app → production |

## 8. Database, API and real-time

- **Database:** two new tables and no destructive change; the list is in [05](05-database-and-data-integrity-audit.md#10-recommended-changes).
- **API:** additions only, such as the readiness check, discrepancies, integration status and event replay. The batch contract keeps its values.
- **Real-time:** unchanged. SSE remains a hint; the phone remains the source of driver events.
- **GPS:** the provider is polled through the existing interface, with a timeout shorter than the polling interval.

## 9. Security, deployment and monitoring

```mermaid
flowchart LR
  PR[PR: tests, scans, e2e] --> IMG[Image in ECR]
  IMG --> STG[Staging]
  STG --> CHK[Smoke: health, login,<br/>upload, export]
  CHK --> APPR{Owner approves}
  APPR --> SNAP[Snapshot] --> MIGR[Migration job] --> PROD[Production]
  PROD --> CHK2[Same smoke test]
  CHK2 -- fails --> RB[Previous version]
```

**Monitoring additions**

| Signal | Reason |
| --- | --- |
| Integration state | AUD-06 |
| Quarantined and rejected driver events | AUD-03, AUD-04 |
| Age of the oldest unsent event, reported by the phone | Detects a jam before the driver calls |
| Unresolved period discrepancies | AUD-05 |
| Exhausted outbox events, listed for the administrator | AUD-18 |
| Age of the last successful restore drill | AUD-02 |

## 10. Technologies considered and not recommended

| Technology | Why not | Reconsider when |
| --- | --- | --- |
| Microservices | One team, strong consistency between trip and order | Separate teams or very different load |
| Kafka or RabbitMQ | The outbox gives durable delivery at this volume | External consumers need the stream |
| Kubernetes | One host is enough | Many services or strict availability targets |
| WebSocket | Updates go one way | Two-way live features appear |
| Read replica, sharding | A few requests per second | Measured limits |
| Route optimisation engine | Mostly fixed routes, 7 trucks | About 20 trucks with variable routes |
| Event sourcing everywhere | Already used where it helps: driver events | – |

## 11. Evolution path

| Trigger | Step |
| --- | --- |
| The database competes with the app for memory | Move PostgreSQL to a managed service |
| Downtime during deployment is no longer acceptable | Two instances behind a load balancer |
| A second branch | Branch scope (IMP-037) |
| A second company | Row-level security, and per-company backup and keys |
| Pricing approved | Pricing inside `settlement`, with contract price lists in `masterdata` |
