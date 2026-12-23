# EP-002 - Verification

## Round 1 · 2026-12-22 · APPROVED_WITH_CONDITIONS · commit b7704bb

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | Corrected (V02) | Same wording as ENG-004 and ENG-514; IMP-018 asks for more than the register DEC-01 to DEC-21 holds |
| 2 Existing implementation | Corrected (V03, V04, V05) | Section 3 of the plan, all rows now VERIFIED |
| 3 Reuse | Corrected (V01) | Extends the errata log; one entry instead of one per task |
| 4 Feasibility, architecture | OK | Documents only; ADRs are not rewritten |
| 5 Database | Not affected | No migration |
| 6 API | Not affected | No endpoint |
| 7 Security, personal data | Corrected (V02) | The removed decision file names customers |
| 8 Transactions, failure | Corrected (V01) | A rule written before its code must be marked |
| 9 Tests | Corrected (V08) | Both searches were run; they find the known places |
| 10 Criteria | Corrected (V08); condition V07 | T02-AC2 added; the source criteria are unchanged |
| 11 Tasks | Corrected (V09) | T02 follows T01 |

### Findings

**EP-002-V01 · MAJOR · FIXED** – ENG-004 records all decisions in one new Đ entry and updates the tabs. `docs/improvement-plan/00-overview.md`, section "Decisions taken", says that each feature task writes its own Đ entry. Effect: the same decision twice, and rules in tab 2 that the code does not follow yet. Correction: one entry in T01. New rules are marked as not built, as Đ-46 did; the feature task removes the mark.

**EP-002-V02 · MAJOR · FIXED** – `docs/project-audit/13-implementation-backlog.md:199` asks for confirmation of the 04:00 cutoff, which no DEC entry contains. The removed file also leaves open the holders of the roles, the Zalo Official Account, and the contact and group for acceptance. ADR-27 (store release after the PWA) and ADR-28 are unconfirmed too. Effect: the client would confirm only part of the provisional scope. Correction: T01 includes them, without names of customers.

**EP-002-V03 · MAJOR · FIXED** – The plan names two references to removed files. A search finds two more in live documents: `docs/00-tong-quan.md:25` (broken link) and `.github/pull_request_template.md:21` (a check that nobody can do). The errata log has twelve lines of history with old paths. The camera note of the end-to-end test is not lost: ENG-206 (EP-012-T01) holds it. Correction: files and steps added to T02.

**EP-002-V04 · MAJOR · FIXED** – `docs/00-tong-quan.md:39` calls the pallet return unbuilt, and `docs/02-nghiep-vu.md:205` all parts of Đ-48 to Đ-50. Migrations and tests (`BR31_` to `BR33_`) prove otherwise. These tabs are the source of truth, so the effect is worse than in `CLAUDE.md`. Correction: both tabs added to T02.

**EP-002-V05 · MINOR · FIXED** – `CLAUDE.md:7,9,17,18,56` has more outdated statements: last merge, survey, ADR-17, Docker. Correction: listed in section 3 of the plan.

**EP-002-V06 · MAJOR · OPEN** – `CLAUDE.md`, `AGENTS.md` and `README.md` in the working tree link to `docs/engineering/`, `docs/improvement-plan/`, `docs/project-audit/` and `.claude/commands|rules|scripts`, which are untracked. Effect: merged alone, the new guidance points to nothing. **Condition for EP-002-T02:** merge these folders, and the deletions, before it or in the same PR.

**EP-002-V07 · MAJOR · OPEN** – T01-AC1 asks for a deadline per open decision, and only the owner can set dates and contact the client. **Condition for EP-002-T01:** the owner names the dates and sends the page. Until then T01 can be written, but not accepted.

**EP-002-V08 · MINOR · FIXED** – No repeatable check existed, and the removal of old references had no criterion. Correction: two searches and T02-AC2.

**EP-002-V09 · MINOR · FIXED** – With the corrections, both tasks change `docs/02-nghiep-vu.md` and the errata log. Correction: T02 depends on T01.

**Note.** `.claude/rules/engineering-workflow.md`, section 4, also says "No Docker on this machine". It belongs to the workflow, not to this plan; the owner decides whether to change it.

### Not checked

- NEEDS_VERIFICATION: whether other statements in `CLAUDE.md` about architecture and conventions still hold. The search covered "Current state", unbuilt features and removed files. T02 reads the rest.
- NEEDS_VERIFICATION: the original survey answers. The scan is not in the repository; the comparison of 2026-12-14 was used.
