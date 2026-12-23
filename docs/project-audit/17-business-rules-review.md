# 17 · Business Rules Review

Second-pass review of revision `b7704bb`. It checks how the 33 rules (`docs/02-nghiep-vu.md`, BR-01 to BR-33) are implemented and what the rules do not cover. Finding IDs `DR-xx` are registered in [14](14-business-scenario-validation.md#register-of-new-findings).

## Summary

- Rules are well organised: numbered, mostly in pure `domain/` classes, and every one has tests named after it.
- 28 typed settings with limits hold the business parameters (`backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java`).
- The main weakness is **missing rules for unfinished situations**, not wrong rules.
- Two implementations invent or overstate data used for billing or pay (DR-15, DR-16).
- A rules engine is **not** recommended. 33 stable rules and one company do not justify one.

## Rules by status

"Implemented" means the main behaviour was found in code and tests carry the rule's name. The tests were not run in this pass, and a named test does not prove every variant.

| Rules | Status | Remark |
| --- | --- | --- |
| BR-01, 02, 03 Order content and splitting | Implemented | |
| BR-04 Cancel with reason, late cancel | Partial | Goods on board missed in two cases (DR-06, DR-07) |
| BR-05, 06 Redelivery and returns | Partial | Correct in an open period; lost after closing (DR-03) |
| BR-07, 08 Vehicle and driver eligibility | Implemented | Licence table awaits legal confirmation (AUD-10) |
| BR-09 Overlap and sharing warnings | Partial | Race, and warnings dropped at dispatch (AUD-13) |
| BR-10, 11 Geofence and milestone order | Partial | Skipping has no defined ending (DR-01) |
| BR-12 Proof of delivery | Implemented | The "in-app camera" part is recorded as a flag, not enforced by the server |
| BR-13 Stop issues | Partial | `NOT_READY` behaves like a successful pickup (DR-05) |
| BR-14 Odometer | Implemented | |
| BR-15 Idempotent driver events | Implemented | |
| BR-16 Sync conflicts | Partial | "Dispatcher decides" has no action behind it (DR-13) |
| BR-17 Clock skew | Partial | Flagged, then used for billing dates anyway (DR-18) |
| BR-18, 19, 20, 21 Backfill, visibility, paperwork, reminders | Implemented | |
| BR-22 Corrections | Partial | AUD-16, DR-08, DR-10 |
| BR-23, 24 Period assignment and closing | Partial | AUD-05, DR-03 |
| BR-25 Reopening | Implemented | |
| BR-26 Vehicle transfer | Partial | DR-07 |
| BR-27 Shifts | Partial | End time (DR-15); effect on SOS (DR-02) |
| BR-28 Location consent | Implemented | |
| BR-29 Unseen trips and rejection | Implemented | Stops at "opened" (DR-12) |
| BR-30 Audit log | Implemented | |
| BR-31, 32, 33 Recurring orders, pallets | Implemented | |

## Missing rules

These need a decision from the owner or client before coding.

| # | Question | Finding | Suggested default |
| --- | --- | --- | --- |
| 1 | What happens to a skipped stop when the trip ends? | DR-01 | Back to planning, with a work item |
| 2 | May an SOS be sent outside a shift? | DR-02 | Yes, always |
| 3 | Where does a redelivery go when the first attempt's period is closed? | DR-03 | A supplementary line in the next period |
| 4 | Is a journey billable when the goods were not ready? | DR-05 | Record the fact; the client decides on the charge |
| 5 | Do changes to delivery time need approval? | DR-10 | Yes, when the period would change |
| 6 | What happens to running trips when a driver is suspended? | DR-11 | Warn and open a work item; do not block |
| 7 | After how long is a trip "not accepted" or "late"? | DR-12 | Ask the dispatcher; make it a setting |
| 8 | How is km shared between orders on one trip? | DR-17 | Do not guess; ask the accountant |

## Incorrect or questionable implementations

### DR-10
**Delivery time can be changed without approval (P2)**

BR-22 requires approval when km or waiting time changes beyond a threshold. The code follows this literally: `DONE_AT` and `DEPARTED_AT` always apply at once with a deviation of zero (`backend/src/main/java/vn/anlogistics/tms/dispatch/domain/CorrectionPolicy.java:180-182`).

The default rule places an order in a period by its last delivery time (`LAST_DELIVERY_DONE`, `backend/src/main/java/vn/anlogistics/tms/settings/SettingKey.java:54-60`). Moving `DONE_AT` from 1 December to 30 November therefore moves the order into another statement, on one person's decision.

**Remediation.** Require approval when the change moves the order to another business date (using the configured cutoff). `dispatch` can compute the date itself, without calling `settlement`. Update BR-22 first. Fix together with AUD-16 (IMP-026), which touches the same class. Size: S.

### DR-15
**Shift hours are overstated (P3)**

- A shift **starts** at the phone's time but **ends** at the server's time (`backend/src/main/java/vn/anlogistics/tms/execution/application/ShiftEndedEventHandler.java:36`). A driver who ends the shift offline at 20:00 and syncs at 23:00 is recorded as working until 23:00.
- The idle job closes with the current time, not the last activity (`backend/src/main/java/vn/anlogistics/tms/execution/application/AutoCloseIdleShiftsJob.java:43-50`). That adds at least the idle period, 2 hours by default.

These values feed the shift-hours report. The spec says auto-closed shifts count "as normal", so the second point needs a decision.

**Remediation.** End a manual shift at the event's device time, limited to between `last_activity_at` and server time. For idle closing, store the last activity as the end and keep the closing moment in the audit trail. Decide before the report is used for pay. Size: S.

### DR-16
**Missing loading party becomes "warehouse" (P3)**

When the driver gives no answer, the fact is stored as `WAREHOUSE` (`backend/src/main/java/vn/anlogistics/tms/execution/domain/BillableFactsCalculator.java:142`). The spec says other missing facts stay empty, and Đ-48 refuses backfills without this field. The value may later decide a loading charge.

**Remediation.** Store the fact as empty with a flag, show "not recorded" on the statement, and count it in the readiness check (IMP-011). Consider requiring it on the phone when a customer uses pallets or loading fees. Size: S.

### DR-17
**Trip km repeats on each order line (P3)**

`TOTAL_KM`, `LOADED_KM` and `EMPTY_KM` are trip facts, but the assembler adds them to every order on the trip (`backend/src/main/java/vn/anlogistics/tms/settlement/domain/StatementLineAssembler.java:162-172`). Two orders sharing a 100 km trip show 100 km each. Anyone totalling the column in Excel gets 200 km.

This may be intended. No allocation rule was found in the spec.

**Remediation.** Until the client decides, label the column "trip km (shared)", mark lines of shared trips, and sum distinct trips only. Decide allocation as part of pricing (IMP-018). Size: S for the label.

### DR-18
**A wrong phone clock can change the billing date (P3)**

An event more than 10 minutes off is flagged and a work item opens (BR-17), yet its time is used unchanged for completion and period assignment. The dispatcher can correct it, but nothing makes them do so before closing.

**Remediation.** Do not replace the time automatically; an offline phone legitimately reports earlier times. Include open `DATA_ANOMALY` items in the readiness check (IMP-011). Size: S.

## Hardcoded rules

### DR-20
**Values to move or expose (P3)**

| Value | Where | Recommendation |
| --- | --- | --- |
| Waiting list limit 200, cut silently | `backend/src/main/java/vn/anlogistics/tms/dispatch/application/DispatchBoardUseCase.java:69` | Return the total and show "200 of N". Hidden orders are forgotten orders |
| KPI targets 98, 95, 5, 90 % | `backend/src/main/java/vn/anlogistics/tms/reporting/application/ReportReader.java:24-28` | Move to settings when targets are agreed; the code calls them first-month targets |
| Licence threshold 750 kg | `backend/src/main/java/vn/anlogistics/tms/fleet/domain/LicenseClassMatcher.java:23` | A legal value; keep in code with its legal reference, or move beside `license_class_rules` after AUD-10 |

Limits such as rate limits, key lifetimes, batch size and maximum list lengths are technical. They belong in code.

## Duplicated rules

### DR-21
**Rules written more than once (P3)**

| Rule | Copies | Risk | Recommendation |
| --- | --- | --- | --- |
| Recalculating billable facts | `CorrectionAppliedListener`, `TripDistanceListener` | Already differ in flags; both have DR-09 | Merge into one component |
| Allowed issue types | `backend/src/main/java/vn/anlogistics/tms/execution/domain/StopIssuePolicy.java:15-16` and `frontend/apps/driver/src/trips/exceptionActions.ts` | Phone offers a type the server rejects, which AUD-04 turns into a dead end | Generate from the OpenAPI enum, or add a contract test |
| Proof requirements | `TaskProofPolicy` and `StopIssueEventHandler` | A new requirement added in one place only | Use `TaskProofPolicy` in both |
| Maximum odometer | `StopMilestonePolicy`, `StopMilestoneEventHandler` | Low | One constant |

Checking on both phone and server is **correct**: the phone gives instant feedback offline and the server decides. The risk is only that the copies drift apart.

## Configuration

### DR-22
**Settings have no effective date (P3)**

Settings are read at the moment of calculation. If the day cutoff changes from 04:00 to 05:00 and an old trip is then corrected, its overnight count is recalculated with the new value (`backend/src/main/java/vn/anlogistics/tms/execution/application/CorrectionAppliedListener.java:76-80`). Closed statements are safe, because they are copies. Open periods can mix both values.

**Remediation.** Full effective dating is not justified for 28 keys that rarely change. Instead:

1. mark the keys that affect billing: `business_day.cutoff_time`, `odometer.deviation_pct`, and the default period and assignment rules;
2. warn when changing them while a period is open, and advise changing them right after closing;
3. when pricing arrives, store prices with effective dates from the start, because there it is essential (IMP-018).

Size: S.

## Where rules should live

| Kind | Place | Changed by |
| --- | --- | --- |
| Invariants and state transitions | `domain/` classes, plus a database constraint where possible | Developers, with a spec change |
| Thresholds and time limits | `SettingKey`, with type and limits | Administrator, audited |
| Reason codes | Settings catalogue | Administrator |
| Customer-specific proof and paperwork | Customer record, copied to the task at dispatch | Office |
| Legal tables | `license_class_rules` | Administrator, after legal advice |
| Prices, when approved | Contract tables with effective dates | Accountant, with approval |
| Labels and hints on the phone | Shared packages, generated where possible | Developers |

This matches what the project already does. Three habits would close the remaining gaps:

1. **Define the ending of every state.** A new state is not finished until the spec says who moves it on and what happens if nobody does. DR-01, DR-05 and DR-13 all come from this.
2. **Never fill a missing billing fact with a plausible value.** Leave it empty and flag it (DR-16).
3. **Give every flag a consumer.** A flag that no closing check reads is only a comment (DR-18).

## Suggested tasks

| Task | Findings | Size | Depends on |
| --- | --- | --- | --- |
| Extend the closing readiness check: pending corrections, open redeliveries, anomalies, missing loading party | DR-03, DR-08, DR-16, DR-18 | M | IMP-011 |
| Correction approval by business date | DR-10 | S | Owner decision 5, IMP-026 |
| Shift end time | DR-15 | S | Owner decision |
| One component for fact recalculation, with lock | DR-09, DR-21 | S–M | - |
| Waiting list total | DR-20 | S | - |
| Shared-trip km label | DR-17 | S | - |
| Contract test for issue types | DR-21 | S | - |
