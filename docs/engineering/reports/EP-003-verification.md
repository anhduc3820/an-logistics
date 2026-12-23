# EP-003 - Verification

## Round 1 · 2026-12-22 · NEEDS_REVISION · commit b7704bb

The result follows from V01: a CRITICAL finding needs a second round, even though the plan is already corrected.

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK; condition V08 | Same wording as ENG-008, 009, 010, 105, 602, 606 |
| 2 Existing implementation | OK, extended | Section 3 of the plan, all rows now VERIFIED |
| 3 Reuse | OK | Extends the sync engine; tracking already drops a repeated event ID (V06) |
| 4 Feasibility, architecture | Corrected (V07) | `execution` must not depend on the S3 library |
| 5 Database | OK | No migration |
| 6 API | Corrected (V06) | No 503 code exists; `api/openapi.yaml` was not in the file list |
| 7 Security, personal data | OK | Same endpoint and permission; strict input check stays, per item |
| 8 Transactions, failure | Corrected (V01 to V06) | See findings |
| 9 Tests | Corrected (V01, V03, V05, V06, V07) | Four tests added; two named tests could not have failed |
| 10 Criteria | Corrected (V01); conditions V08, V10 | T01-AC3 added; the source criteria are unchanged |
| 11 Tasks | Corrected (V07, V09) | T05 follows T03; T06 follows T02 and T04 |

### Findings

**EP-003-V01 · CRITICAL · FIXED** – Today a 500 leaves an SOS in the queue, and it is sent again (`syncEngine.ts:229-241`). With the plan as written, one unexpected error gives `REJECTED` (T03) or `QUARANTINED` (T02), and the phone never sends the SOS again. The screen still says "being sent, call the duty number" (`vi.ts:168`). Photos are uploaded one by one before any event, so they also delay an SOS. Correction: SOS first and alone, never quarantined, `PENDING` until accepted; T01-AC3, TC-008-U3, TC-009-U4.

**EP-003-V02 · MAJOR · FIXED** – Only `TRANSIENT` errors waited, so one hour of 500 meant about 180 requests against a limit of 20 (AC1). Each driver action, location sample and visible page also calls `syncNow()` without saying why (`App.tsx:89,201`). `fetch` has no time limit, so a hanging request keeps the sync lock. Correction: one waiting rule for both classes, a trigger parameter, time limits. The steps give about 16 requests in the first hour.

**EP-003-V03 · MAJOR · FIXED** – The protection against a general failure covered 500, not 400, 413 and 422. A faulty release or proxy would have quarantined the full queue, and before EP-004 nothing leaves quarantine. Correction: quarantine only if another request of the same run was answered. AC1 is explained for 500, where three attempts are needed.

**EP-003-V04 · MAJOR · FIXED** – Pulled trips replace the local copy, and only `PENDING` events are applied again (`tripStore.ts:38`, `localEffects.ts:217`). The driver would see finished work as open and do it twice. Correction: `QUARANTINED` is treated like `PENDING` there.

**EP-003-V05 · MAJOR · FIXED** – The event content holds the S3 keys (`stopActions.ts:165,292`, `exceptionActions.ts:148,188,220,240`), so a new blob alone changes nothing. Photos of start, end, failure and incident were not covered. A missing `TRIP_STARTED` means no shift, and then the server refuses an SOS (`IncidentEventHandler.java:64`). Correction: all key fields in one transaction, all events with photos, an immediate prompt for the start photo.

**EP-003-V06 · MAJOR · FIXED** – (a) Optimistic locking and an exhausted pool are temporary, but were not listed. (b) Invalid items fail before the use case, so the handling belongs in the controller. (c) No 503 code exists. (d) `LOCATION_SAMPLES` never returns `DUPLICATE`; a repeated batch stores the points twice. (e) A new tag on the existing metric would break the alarm (`alarms.tf:105`). (f) Tab 5, Đ-02 and `api/openapi.yaml` were missing. Correction: all in T03.

**EP-003-V07 · MAJOR · FIXED** – T05 needs the exception mapping of T03. `apache5-client` has scope `runtime` in the S3 library 2.60.4, so the connection timeout does not compile without a declaration. `DriverUploadsIT` only signs addresses. Pool values were missing. Correction: dependency, files, values and tests.

**EP-003-V08 · MAJOR · OPEN** – T04-AC2 promises that the office sees the missing photo, but T04 changes nothing on the server, and `client-logs` only writes a log. **Condition for EP-003-T04:** the driver part is built now; AC2 is accepted only after EP-004-T03 and EP-004-T04.

**EP-003-V09 · MINOR · FIXED** – The coverage package and the lock file were missing, and a threshold measured before T02 and T04 would be outdated at once.

**EP-003-V10 · MINOR · OPEN** – `ProofCollector.save` stores `deviceTime` as capture time. For a photo taken again later that is not true; the stamp on the photo shows the real time. **Condition for EP-003-T04:** describe this in tab 5.

### Not checked

- NEEDS_VERIFICATION: whether S3 returns readable CORS headers with 403 on the real bucket. Without them the phone sees a network error, and the photo counts as temporary for ever. Check on staging before T04 is accepted.
- NEEDS_VERIFICATION: the pool values under load. This needs `ops/perf` on staging.
- No test was run; the round read code and documents only.

## Round 2 · 2026-12-22 · APPROVED_WITH_CONDITIONS · commit b7704bb

Scope: the corrections of round 1. The commit is unchanged. Among the affected files only `StorageConfig.java` differs from it (uncommitted EP-001: checks of required values); this does not touch the design.

| Check | Result | Evidence |
| --- | --- | --- |
| Corrections V01 to V07, V09 | Confirmed, CLOSED | Read again against the code; V01 and V02 needed the additions V12 and V11 |
| 3 Reuse | OK | `ProcessedEvents` drops a repeated `PhoneLocationsRecorded`; tracking is its only listener |
| 4 Feasibility | OK | `JsonNode` (Jackson 3) is already used; only `S3FileStorage` handles S3 exceptions today |
| 8 Transactions, failure | Corrected (V11, V12) | See findings |
| 9 Tests | Corrected (V11, V12) | TC-008-U4 added, TC-009-U2 counts requests |
| 10 Criteria | Corrected (V12) | T01-AC3 is now reachable: a refusal by a rule is not a server error |
| 11 Tasks | Corrected (V13) | Only T01 has no open dependency |

### Findings

**EP-003-V11 · MAJOR · FIXED** – Halving 50 events takes 6 further requests. In a general outage that would happen in every run: about 16 runs and 100 requests in the first hour, against 20 in T01-AC1. Correction: up to three single events decide whether the fault is general, at most once per hour after 500. Calculated: 16 runs and 2 extra requests. Accepted limit: three faulty events in a row at the front look like a general fault; after T03 the server answers per event, so this stays theoretical.

**EP-003-V12 · MAJOR · FIXED** – Round 1 returned a failed SOS to the normal queue and forbade quarantine. If the server answers 500 to that SOS, each shared batch fails, and nothing behind it is sent. "Until accepted" also had no end for a refusal by a rule (`IncidentEventHandler`, `SHIFT_REQUIRED`). Correction: an SOS is always alone in its request, first in the run and again in its own place, and a refusal by a rule there is final and visible.

**EP-003-V13 · MINOR · FIXED** – Items refused in the controller would miss the metric and the log line of the use case. `StorageProperties.java`, `StorageUnavailableException.java` (new) and `tripActions.ts:16` were missing from the file lists.

**Still open:** V08 (MAJOR) and V10 (MINOR), both conditions for EP-003-T04 as described in round 1.

### Not checked

- The two points of round 1 that need staging: CORS headers with a 403 from S3, and the pool values under load.
- No test was run; the round read code and documents only.
