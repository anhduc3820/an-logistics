# 03 · Feature Gap Analysis

## 1. Status definitions

| Status | Meaning |
| --- | --- |
| `IMPLEMENTED` | Logic, validation, transitions, persistence, error handling and tests are present in code. It does **not** mean proven in production: nothing has been deployed ([AUD-02](07-security-and-reliability-audit.md#aud-02)) |
| `PARTIALLY_IMPLEMENTED` | Useful part exists; a required part is missing |
| `NOT_IMPLEMENTED` | No code found |
| `NEEDS_REFACTORING` | Complete on paper, but a defect prevents safe use |
| `NEEDS_VERIFICATION` | Code exists; correctness depends on a device, provider or environment |
| `NOT_APPLICABLE` | The business does not need it; reasons in [02](02-business-domain-audit.md) |

## 2. Feature status by domain

| Domain | Feature | Status | Gap |
| --- | --- | --- | --- |
| Platform | Login, sessions, revocation | `IMPLEMENTED` | – |
| Platform | First-login password change | `PARTIALLY_IMPLEMENTED` | GAP-09 |
| Platform | Roles, permissions, audit log, settings | `IMPLEMENTED` | – |
| Platform | Branch and customer data scope | `NOT_IMPLEMENTED` | GAP-16 |
| Platform | Outbox operations | `PARTIALLY_IMPLEMENTED` | GAP-21 |
| Master data | Customers, contracts, locations, carriers, vehicle types | `IMPLEMENTED` | – |
| Master data | Address search and map pin | `PARTIALLY_IMPLEMENTED` | GAP-07 |
| Fleet | Vehicles, drivers, leave, document reminders | `IMPLEMENTED` | – |
| Fleet | Licence rules | `NEEDS_VERIFICATION` | GAP-19 |
| Fleet | Maintenance and fuel | `NOT_IMPLEMENTED` | GAP-23 |
| Orders | Create, edit, split, cancel, reschedule, return | `IMPLEMENTED` | – |
| Orders | Recurring orders | `IMPLEMENTED` | – |
| Orders | Import from a file | `NOT_IMPLEMENTED` | GAP-25 |
| Dispatch | Planning, capacity checks, dispatch, recall, transfer | `IMPLEMENTED` | – |
| Dispatch | Protection against double booking | `NEEDS_REFACTORING` | GAP-10 |
| Dispatch | Trip cancellation | `PARTIALLY_IMPLEMENTED` | GAP-11 |
| Dispatch | Outsourced trips and later data entry | `IMPLEMENTED` | – |
| Dispatch | Automatic assignment, route optimisation | `NOT_IMPLEMENTED` | GAP-14 |
| Driver | Trips, milestones, reordering, failure, pallets, shifts | `IMPLEMENTED` | – |
| Driver | Offline sync | `NEEDS_REFACTORING` | GAP-02 |
| Driver | Photos and signature | `NEEDS_REFACTORING` | GAP-01 |
| Driver | SOS | `PARTIALLY_IMPLEMENTED` | GAP-20 |
| Driver | Store apps (Android, iOS) | `PARTIALLY_IMPLEMENTED` | GAP-18 |
| Tracking | Phone positions, map, stale alerts, geofence flag | `IMPLEMENTED` | – |
| Tracking | GPS device feed | `PARTIALLY_IMPLEMENTED` | GAP-05 |
| Notifications | In-app | `IMPLEMENTED` | – |
| Notifications | Push | `NEEDS_VERIFICATION` | GAP-06 |
| Notifications | Customer link, email, Zalo | `PARTIALLY_IMPLEMENTED` | GAP-13 |
| Documents | Original paperwork | `IMPLEMENTED` | – |
| Documents | Transport waybill | `NEEDS_VERIFICATION` | GAP-19 |
| Settlement | Statement lines, versions, reopen, export | `IMPLEMENTED` | – |
| Settlement | Period closing | `NEEDS_REFACTORING` | GAP-08 |
| Settlement | Corrections | `PARTIALLY_IMPLEMENTED` | GAP-22 |
| Settlement | Billable rules | `PARTIALLY_IMPLEMENTED` | GAP-12 |
| Finance | Pricing | `NOT_IMPLEMENTED` | GAP-03 |
| Finance | Invoicing and accounting export | `NOT_IMPLEMENTED` | GAP-04 |
| Finance | Payments, wallet, commission, refunds, promotions | `NOT_APPLICABLE` | – |
| Customer | Self-registration, instant booking, ratings | `NOT_APPLICABLE` | – |
| Customer | Portal and public API | `NOT_IMPLEMENTED` | GAP-17 |
| Customer | Claims and complaints | `NOT_IMPLEMENTED` | GAP-15 |
| Reporting | Operations, KPIs, shift hours | `IMPLEMENTED` | – |
| Reporting | Per-driver and per-contract targets | `PARTIALLY_IMPLEMENTED` | GAP-24 |

## 3. Gap details

Complexity: **S** a contained change · **M** several files or one module · **L** several modules or an external party.

### GAP-01 · Proof of delivery in production

| | |
| --- | --- |
| Domain | Driver, documents |
| Current implementation | Presigned upload, server checks, retention, all behind a storage interface |
| Evidence | `backend/src/main/resources/application.yaml:94`, `infra/bin/render-env.sh:64-107`; [AUD-01](07-security-and-reliability-audit.md#aud-01) |
| Problem | The AWS setup selects local disk. The camera sometimes shows nothing (AUD-12) |
| Business impact | No photos or signatures, so no proof |
| Technical impact | Uploads fail and block the driver's queue |
| Solution | Set S3 in the `aws` profile, guard it at startup, test an upload after each deployment (IMP-001, IMP-002, IMP-006) |
| Priority · Complexity | **P0** · S |
| Dependencies | None |

### GAP-02 · Offline sync that cannot jam

| | |
| --- | --- |
| Domain | Driver |
| Current implementation | Ordered queue in IndexedDB, batches of 50, idempotent server |
| Evidence | `frontend/apps/driver/src/sync/syncEngine.ts:229-241`, `backend/src/main/java/vn/anlogistics/tms/execution/application/ProcessDriverEventsBatchUseCase.java:131`; [AUD-03](07-security-and-reliability-audit.md#aud-03), [AUD-04](07-security-and-reliability-audit.md#aud-04) |
| Problem | One failing item blocks the rest; rejected items cannot be resolved; no owner is stored |
| Business impact | The office loses sight of a running trip |
| Technical impact | Endless identical retries; recovery needs a release |
| Solution | Per-event isolation, batch splitting, quarantine, ownership, recovery screen (IMP-007 to IMP-010) |
| Priority · Complexity | **P1** · M |
| Dependencies | GAP-01, so that photo failures are not caused by configuration |

### GAP-03 · Pricing

| | |
| --- | --- |
| Domain | Finance |
| Current implementation | None; facts and quantities only |
| Evidence | No price concept in `backend/src/main/java` or `backend/src/main/resources/db/migration/`; decision of 2026-12-14 in `docs/plan/README.md`; [AUD-09](07-security-and-reliability-audit.md#aud-09) |
| Problem | The client asked for it; the owner set it aside |
| Business impact | Manual pricing continues; risk at acceptance |
| Technical impact | Statement lines have no amount, so totals cannot be checked |
| Solution | Decide in writing (IMP-018). If yes, version price lists by contract and compute amounts when closing (IMP-019) |
| Priority · Complexity | **P1** for the decision, build after · L |
| Dependencies | GAP-08, GAP-12, client's price rules |

### GAP-04 · Invoicing and accounting export

| | |
| --- | --- |
| Domain | Finance |
| Current implementation | Excel and PDF statements |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/settlement/application/ExportStatementUseCase.java`; P25 in `docs/plan/README.md` |
| Problem | No import file for Misa AMIS |
| Business impact | Data is typed twice |
| Technical impact | No comparison between statement and invoice |
| Solution | Add an export format once the template is received (IMP-039). Leave legal e-invoicing to the accounting product |
| Priority · Complexity | **P2** · M |
| Dependencies | Client's template; GAP-03 for amounts |

### GAP-05 · GPS device feed

| | |
| --- | --- |
| Domain | Tracking |
| Current implementation | Polling job, storage, device mapping, distance; simulated source only |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/tracking/application/DevicePollJob.java`, `backend/src/main/java/vn/anlogistics/tms/tracking/infrastructure/SimulatedPositionProvider.java` |
| Problem | No real adapter, no server parameter to enable one |
| Business impact | Map depends on phones; distance is often missing |
| Technical impact | Distance for statements falls back to the odometer |
| Solution | Adapter with short timeouts, then a field comparison (IMP-014) |
| Priority · Complexity | **P1** · L |
| Dependencies | Provider's API and credentials |

### GAP-06 · Push delivery

| | |
| --- | --- |
| Domain | Notifications |
| Current implementation | Web Push and APNs adapters |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/notification/infrastructure/WebPushSender.java`, `backend/src/main/java/vn/anlogistics/tms/notification/infrastructure/NoPushSender.java` |
| Problem | Off by default without a visible warning; not proven on real phones |
| Business impact | Drivers may miss trips |
| Technical impact | Failures exist only in logs |
| Solution | Integration status and explicit choice in production (IMP-013), device trials (IMP-006) |
| Priority · Complexity | **P1** · S |
| Dependencies | Staging (IMP-003) |

### GAP-07 · Address search and map pin

| | |
| --- | --- |
| Domain | Master data, orders |
| Current implementation | Vietmap adapter; locations with coordinates |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/masterdata/application/GeocodeSearchUseCase.java`; open item for P08 in `docs/plan/README.md` |
| Problem | No API key; no pin on the order form |
| Business impact | One-off addresses may lack coordinates |
| Technical impact | Geofence checks and navigation lose precision |
| Solution | Configure the key; add the pin to the form (IMP-041) |
| Priority · Complexity | **P2** · M |
| Dependencies | Vietmap contract, map tiles on S3 |

### GAP-08 · Safe period closing

| | |
| --- | --- |
| Domain | Settlement |
| Current implementation | Atomic close with checksum, reopen with approval |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/settlement/application/ClosePeriodUseCase.java:63-98`, `backend/src/main/java/vn/anlogistics/tms/settlement/application/SettlementLineMaterializer.java:76-83`; [AUD-05](07-security-and-reliability-audit.md#aud-05) |
| Problem | No readiness check; late data only logged |
| Business impact | Statements can be wrong without notice |
| Technical impact | Trip data and the closed version diverge |
| Solution | Readiness check with acknowledgement (IMP-011), recorded discrepancies (IMP-012) |
| Priority · Complexity | **P1** · M |
| Dependencies | None |

### GAP-09 · Password lifecycle

| | |
| --- | --- |
| Domain | Platform |
| Current implementation | Flag stored; admin web redirects |
| Evidence | `frontend/apps/admin/src/layout/AppLayout.tsx:228`, `backend/src/main/java/vn/anlogistics/tms/identity/application/LoginUseCase.java:138`; [AUD-07](07-security-and-reliability-audit.md#aud-07) |
| Problem | Not enforced by the server; no driver screen |
| Business impact | Weak accountability for driver actions |
| Technical impact | Any API client can ignore the flag |
| Solution | Driver screen first (IMP-016), then the server rule (IMP-015) |
| Priority · Complexity | **P1** · S |
| Dependencies | IMP-016 before IMP-015 |

### GAP-10 · Double booking of vehicles and drivers

| | |
| --- | --- |
| Domain | Dispatch |
| Current implementation | Overlap warning based on an unlocked read |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/dispatch/infrastructure/TripStore.java:563`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchTripUseCase.java:81`; [AUD-13](07-security-and-reliability-audit.md#aud-13) |
| Problem | Simultaneous assignments can both miss the overlap; dispatch hides new warnings |
| Business impact | One truck promised twice |
| Technical impact | The stored acknowledgement is incomplete |
| Solution | Resource locks (IMP-022), warnings at dispatch (IMP-023) |
| Priority · Complexity | **P2** · S |
| Dependencies | IMP-017 to prove it |

### GAP-11 · Trip cancellation with goods on board

| | |
| --- | --- |
| Domain | Dispatch |
| Current implementation | Remaining tasks are cancelled; done tasks are kept |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/CancelTripUseCase.java:80-111`; [AUD-15](07-security-and-reliability-audit.md#aud-15) |
| Problem | No follow-up for picked-up goods |
| Business impact | Lost or forgotten goods |
| Technical impact | Delivery points return to the waiting list although pickup is done elsewhere |
| Solution | Confirm the rule, then open a work item or direct the user to transfer (IMP-025) |
| Priority · Complexity | **P2** · S |
| Dependencies | Owner's decision |

### GAP-12 · Billable rules

| | |
| --- | --- |
| Domain | Settlement |
| Current implementation | Facts recorded per trip, order and stop |
| Evidence | `backend/src/main/resources/db/migration/V202612101200__execution_create_billable_facts.sql`; `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md` |
| Problem | The two-hour free waiting time, the 50% late-cancellation charge, fixed routes and backhaul are not expressed |
| Business impact | The accountant applies them by hand |
| Technical impact | Facts cannot be turned into amounts |
| Solution | Store the rules on the contract and derive billable quantities (IMP-040) |
| Priority · Complexity | **P2** · M |
| Dependencies | GAP-03 decision |

### GAP-13 · Customer notifications

| | |
| --- | --- |
| Domain | Notifications |
| Current implementation | Tracking link, email per customer, message log |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/notification/application/CustomerMessageListener.java`, `backend/src/main/java/vn/anlogistics/tms/notification/application/TrackingLinkResolver.java` |
| Problem | Email unproven on AWS; Zalo blocked |
| Business impact | Staff copy links by hand |
| Technical impact | Sender reputation and delivery are unknown |
| Solution | Prove email on staging (IMP-003, IMP-013); Zalo when the account exists |
| Priority · Complexity | **P2** · M |
| Dependencies | SES approval, client's Zalo account |

### GAP-14 · Assignment suggestions and route optimisation

| | |
| --- | --- |
| Domain | Dispatch |
| Current implementation | Manual, with an eligibility list and reasons |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/ListEligibleVehiclesUseCase.java` |
| Problem | None today |
| Business impact | Little: 7 trucks, mostly fixed routes |
| Technical impact | None |
| Solution | Reconsider above roughly 20 trucks; start with ranking the existing list, not a solver (IMP-042) |
| Priority · Complexity | **P3** · L |
| Dependencies | Several months of real data |

### GAP-15 · Claims and complaints

| | |
| --- | --- |
| Domain | Customer |
| Current implementation | Work items for operational exceptions |
| Evidence | `backend/src/main/resources/db/migration/V202612081000__dispatch_create_work_items.sql` |
| Problem | No record of damage claims, compensation or complaints |
| Business impact | History lives in chat messages |
| Technical impact | Cannot be linked to proof or statements |
| Solution | A small claim record linked to order and proof, if the client wants it (IMP-043) |
| Priority · Complexity | **P3** · M |
| Dependencies | Client's decision |

### GAP-16 · Branch and customer scope

| | |
| --- | --- |
| Domain | Platform |
| Current implementation | Company scope only |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/order/application/SearchOrdersUseCase.java:46`; [AUD-24](07-security-and-reliability-audit.md#aud-24) |
| Problem | Branch filter is specified but deferred |
| Business impact | None with one yard |
| Technical impact | Later work touches many queries |
| Solution | Implement before opening a second branch (IMP-037) |
| Priority · Complexity | **P3** · M |
| Dependencies | Business expansion |

### GAP-17 · Customer portal and public API

| | |
| --- | --- |
| Domain | Customer |
| Current implementation | None; public tracking link only |
| Evidence | No external role or key-based authentication in `backend/src/main/java/vn/anlogistics/tms/identity/` |
| Problem | Customers cannot place or query orders themselves |
| Business impact | Limited: three regular customers |
| Technical impact | Needs external identities and stricter isolation |
| Solution | No work now. Reopen if the largest customer asks |
| Priority · Complexity | **P3** · L |
| Dependencies | GAP-16 |

### GAP-18 · Store apps

| | |
| --- | --- |
| Domain | Driver |
| Current implementation | PWA; Android wrapper template; server support for APNs |
| Evidence | `mobile/android/twa-manifest.template.json`, `backend/src/main/java/vn/anlogistics/tms/notification/infrastructure/ApnsPushSender.java` |
| Problem | iOS shell and store publication are open |
| Business impact | iPhone drivers must add the PWA to the home screen to get push |
| Technical impact | Background location is not available in a PWA |
| Solution | Follow ADR-27: PWA first, stores later. Decide after the device trials (IMP-006) |
| Priority · Complexity | **P2** · L |
| Dependencies | Store accounts, IMP-006 |

### GAP-19 · Legal rules and documents

| | |
| --- | --- |
| Domain | Fleet, documents |
| Current implementation | Licence rule table, waybill PDF |
| Evidence | `backend/src/main/resources/db/migration/R__fleet_license_class_rules.sql`, `backend/src/main/java/vn/anlogistics/tms/dispatch/application/PrintWaybillUseCase.java`; [AUD-10](07-security-and-reliability-audit.md#aud-10) |
| Problem | Not checked against current law; company licence number has no input screen |
| Business impact | Fines, or a driver allowed on the wrong vehicle |
| Technical impact | Wrong data gives confident wrong answers |
| Solution | Legal review; record sources and dates in the table (IMP-020) |
| Priority · Complexity | **P1** · M |
| Dependencies | Legal adviser |

### GAP-20 · SOS that reaches someone

| | |
| --- | --- |
| Domain | Driver, operations |
| Current implementation | Event, alert, escalation, hotline |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/SosEscalationJob.java`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java:66-68`; [AUD-11](07-security-and-reliability-audit.md#aud-11) |
| Problem | On-call list and hotline are empty; push may be off |
| Business impact | Driver safety |
| Technical impact | Escalation has no extra recipients |
| Solution | Assign people, configure, rehearse (IMP-021) |
| Priority · Complexity | **P1** · S |
| Dependencies | Client; GAP-06 |

### GAP-21 · Replaying failed events

| | |
| --- | --- |
| Domain | Platform |
| Current implementation | Ten automatic retries and an alarm |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java`; [AUD-18](07-security-and-reliability-audit.md#aud-18) |
| Problem | Nothing to use after the retries end |
| Business impact | Statements or statuses stay wrong until someone edits the database |
| Technical impact | Risky manual SQL |
| Solution | Audited replay command and runbook (IMP-028) |
| Priority · Complexity | **P2** · S |
| Dependencies | None |

### GAP-22 · Corrections

| | |
| --- | --- |
| Domain | Settlement, dispatch |
| Current implementation | Threshold, second approver, audit |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java:129-138`; [AUD-16](07-security-and-reliability-audit.md#aud-16), [AUD-22](07-security-and-reliability-audit.md#aud-22) |
| Problem | Small edits add up; trips without a planned start are not listed |
| Business impact | Weak control over billing inputs |
| Technical impact | Deviation is measured from a moving base |
| Solution | Compare with the original value (IMP-026); fix the filter (IMP-032) |
| Priority · Complexity | **P2** · S |
| Dependencies | Owner's confirmation of the rule |

### GAP-23 · Maintenance and fuel

| | |
| --- | --- |
| Domain | Fleet |
| Current implementation | Compliance documents and vehicle availability only |
| Evidence | No such use case in `backend/src/main/java/vn/anlogistics/tms/fleet/application/` |
| Problem | Service intervals and fuel use are not recorded |
| Business impact | Moderate, outside phase 1 |
| Technical impact | None |
| Solution | Consider after go-live, based on the client's phase 2 list |
| Priority · Complexity | **P3** · M |
| Dependencies | Client's scope |

### GAP-24 · Targets per driver and per contract

| | |
| --- | --- |
| Domain | Reporting |
| Current implementation | Company KPIs and shift hours |
| Evidence | `backend/src/main/java/vn/anlogistics/tms/reporting/application/KpiReportUseCase.java`, `backend/src/main/java/vn/anlogistics/tms/reporting/application/ShiftHoursReportUseCase.java` |
| Problem | No target stored per contract; no per-driver view confirmed |
| Business impact | Service level is reported but not compared with a promise |
| Technical impact | Small |
| Solution | Add targets if contracts contain them |
| Priority · Complexity | **P3** · S |
| Dependencies | Contract terms |

### GAP-25 · Importing orders and master data

| | |
| --- | --- |
| Domain | Orders, master data |
| Current implementation | Manual entry, recurring orders, seed scripts |
| Evidence | `ops/seed/`; open item for P05-T08 in `docs/plan/README.md` |
| Problem | No import of the client's Excel files |
| Business impact | Slow and error-prone initial set-up |
| Technical impact | One-off SQL would bypass validation |
| Solution | A one-off import through the existing use cases, once the file format is known (IMP-044) |
| Priority · Complexity | **P2** · M |
| Dependencies | Client's files |

## 4. Summary

| Priority | Gaps |
| --- | --- |
| P0 | GAP-01 |
| P1 | GAP-02, GAP-03 (decision), GAP-05, GAP-06, GAP-08, GAP-09, GAP-19, GAP-20 |
| P2 | GAP-04, GAP-07, GAP-10, GAP-11, GAP-12, GAP-13, GAP-18, GAP-21, GAP-22, GAP-25 |
| P3 | GAP-14, GAP-15, GAP-16, GAP-17, GAP-23, GAP-24 |
