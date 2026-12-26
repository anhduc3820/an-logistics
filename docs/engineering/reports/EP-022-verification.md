# EP-022 - Verification

## Round 1 · 2026-12-25 · APPROVED_WITH_CONDITIONS · commit c066c00

T01 and T02 can start without AWS. T02 is worth doing first: closing of periods depends on it (EP-014-V01).

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Same wording as ENG-505, 506, 507 | Backlog |
| 2 Existing implementation | True | Section 3 of the plan |
| 3 Reuse | The library does the replay; no own mechanism | `spring-modulith-events-api` 2.1.3 |
| 4 Feasibility, architecture | Corrected (V01) | `settings/package-info.java` |
| 5 Database | None in T01 and T02 | - |
| 6 API | Additive | Section 6 |
| 7 Security | `settings.manage`; no content, no keys in the answer | Section 6 |
| 8 Transactions, concurrency | Listeners are idempotent through `ProcessedEventRegistry`, so a double replay has one effect | `SyncConflictListener.java` |
| 9 Tests | Add: more than 100 failed rows, the wanted one is the newest | TC-506-I1 |
| 10 Criteria | Observable | Section 7 |
| 11 Tasks | T03 waits (V03) | Plan EP-009 |

### Findings

**EP-022-V01 · MAJOR · FIXED** – The Files list puts the endpoint into `settings`, which may call only `shared`. The only stored times are those of the messages in the tables of `notification`. The source allows either module. Correction: `notification` owns the endpoint; push and email show their times; for storage, maps and GPS the state comes from the configuration and the times stay empty, as "where they exist" allows.

**EP-022-V02 · MAJOR · FIXED** – `FailedEventPublications.resubmit` of Modulith 2.1.3 takes only options with batch size, minimum age and filter (checked with `javap`). The note in `EventRepublisher` says that the library reads the oldest batch and filters afterwards. Correction: batch size at least the number of `FAILED` rows, filter by `getIdentifier()`, and no filter on attempts.

**EP-022-V03 · MAJOR · OPEN** – Nothing of T03 can be proven without a deployment. Condition: T03 starts after EP-009-T02 is done.

**EP-022-V04 · MINOR · CLOSED** – `completion_attempts` keeps counting, so the job does not take the event again; the administrator can replay it again. Use cases live in `shared.application` with `settings.manage` and an audit entry. EP-014-T03 now depends on this task. An event whose class is gone must give a clear error and not stop the batch: test it.

**EP-022-V05 · MINOR · CLOSED** – Files needed by the tasks were not named. Effect: "Done means" of `CLAUDE.md` would be missed. Added to the tasks.

### Not checked

- No build and no test was run: this round reads code and specification only.
- What the library does with a missing event class was not tried.
- T03 was compared with the files only.
