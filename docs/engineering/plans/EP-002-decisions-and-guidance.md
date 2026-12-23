# EP-002 - Written decisions and truthful guidance

## Metadata

- ID: EP-002
- Status: REVIEWED
- Created: 2026-12-22
- Updated: 2026-12-23
- Source: import of docs/improvement-plan (ENG-004, ENG-514)
- Base commit: b7704bb
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: d4410611e590
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

## 1. Objective

Record the decisions of 2026-12-22 in the specification, get the missing confirmations of the client, and make the guidance for coding agents agree with the code.

Out of scope: application code, and the legal review.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Collect the written client and owner decisions | [ENG-004](../../improvement-plan/03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions): IMP-018, AUD-09, TD-15 |
| BRQ2 | Bring the guidance in line with the code | [ENG-514](../../improvement-plan/03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code): IMP-035, AUD-26, TD-14 |

## 3. Existing Implementation

Checked at commit `b7704bb` and in the working tree on 2026-12-22.

| Fact | Evidence | Label |
| --- | --- | --- |
| The errata entries Đ-46 to Đ-51 hold the assumed answers. The separate decision file was removed on 2026-12-22 and is only in the git history. Pricing was shelved on 2026-12-14; the owner confirmed this on 2026-12-22. | `docs/dinh-chinh-dac-ta.md:1914-2051`; `git show HEAD:docs/khao-sat/2026-12-quyet-dinh.md`; DEC-12 | VERIFIED |
| The errata log ends at Đ-59. Precedent for rules written before the code: Đ-46 marks each part that is not built (corrected: EP-002-V01) | `docs/dinh-chinh-dac-ta.md:1916,2121` | VERIFIED |
| The register DEC-01 to DEC-21 leaves out provisional answers that the source IMP-018 or the removed file names: the 04:00 cutoff, the store release after the PWA, the holders of the roles, the Zalo Official Account, and the contact and group for acceptance (corrected: EP-002-V02) | `docs/project-audit/13-implementation-backlog.md:199`; the removed file; ADR-27, ADR-28 | VERIFIED |
| Corrected on 2026-12-22 in the working tree, not yet merged: errata range up to Đ-59, tracking page `/t/{code}`, photo retention per customer, and the references to the removed phase plans. Still open: the section "Current state" dates from 2026-12-14, and a runbook and an end-to-end test point to removed files. | `git diff CLAUDE.md AGENTS.md README.md`; `CLAUDE.md:7`; `docs/runbooks/phat-hanh-app-tai-xe.md:20`; `frontend/e2e/driver-trip-execution.spec.ts:20` | VERIFIED |
| More live references to removed files: a broken link to `plan/README.md`, and the check `spec-reviewer` in the PR template (corrected: EP-002-V03) | `docs/00-tong-quan.md:25`; `.github/pull_request_template.md:21` | VERIFIED |
| Two spec tabs still call built work unbuilt: the pallet return, and "the parts of Đ-48 to Đ-50" (corrected: EP-002-V04) | `docs/00-tong-quan.md:39` and `docs/02-nghiep-vu.md:205`, against `V202612161000__masterdata_customers_add_pallet_return.sql`, `V202612161010__dispatch_stop_tasks_add_pallets.sql`, `V202612151000__ordering_create_recurring_orders.sql`, `V202612141200__reporting_business_date_cutoff.sql` | VERIFIED |
| Other outdated statements in `CLAUDE.md`: last merge PR #90 (P20 to P26 followed in PR #91 to #95), survey "none answered yet" (the client returned it, compared on 2026-12-14), ADR-17 "awaits trials" (decided on 2026-12-10), "no Docker" and "local stack not yet verified" (Docker runs in WSL) (corrected: EP-002-V05) | `CLAUDE.md:7,9,17,18,56`; `git log --merges`; `docs/adr/ADR-17-xuat-pdf.md:4`; commit `44828c8`; section 11 of EP-001 | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The scope rests on provisional decisions, and several tasks below need an answer first. |
| BRQ2 | `CLAUDE.md` said that some built features do not exist, so agents work on wrong facts. The part about phases P18 to P26 is still not checked. |

## 5. Proposed Solution

One new errata entry holds the decisions with their state. `CLAUDE.md`, and the spec statements that call something unbuilt, are checked against the code, statement by statement (corrected: EP-002-V04).

- **Needs these plans first:** none
- **Why these tasks belong together:** Both change documents only, and every later plan relies on them.

## 6. Technical Design

### Architecture

- **EP-002-T01:** documentation
- **EP-002-T02:** documentation

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-002-T01:** Documentation only.
- **EP-002-T02:** Documentation, and one comment in an end-to-end test. The corrected guidance links to `docs/engineering/`, `docs/improvement-plan/`, `docs/project-audit/` and `.claude/`, which are not in git yet: they must be merged before it or in the same PR (corrected: EP-002-V06).

### Transactions, concurrency and failure

- **EP-002-T01:** No answer: write the responsible person and a deadline. The dependent tasks stay `BLOCKED`.
- **EP-002-T01:** A rule that is written before its code must not read as current behaviour. Keep the present text of the rule and add the new one, marked "Đ-xx, chưa hiện thực: ENG-xxx". The task that builds it replaces the old text and removes the mark; it does not create a second Đ entry for the same decision (corrected: EP-002-V01).

### Security

- **EP-002-T01:** Keep names and phone numbers of client staff out of the repository, except roles. The same holds for the customers named in the removed decision file: write "the largest customer" (corrected: EP-002-V02).

## 7. Implementation Tasks

### EP-002-T01 · Collect the written client and owner decisions

- Status: REVIEW_REQUIRED
- Source: [ENG-004](../../improvement-plan/03-engineering-backlog.md#eng-004--collect-the-written-client-and-owner-decisions) · Business · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `docs/dinh-chinh-dac-ta.md`, `docs/02-nghiep-vu.md`, `docs/05-ung-dung-tai-xe.md`, `docs/engineering/reports/EP-002-client-confirmation.md` (new) (corrected: EP-002-V01, V07)
- Description: The scope rests on provisional decisions, and several tasks below need an answer first.
- Implementation: The owner answered eleven questions on 2026-12-22, see [decisions taken](../../improvement-plan/00-overview.md#decisions-taken). Record them as a new Đ entry in `docs/dinh-chinh-dac-ta.md`, marked as final or "client has not confirmed". Send the client one page with the answers that are "still to confirm", and with the [open decisions](../../improvement-plan/00-overview.md#open-decisions) that need the client or an adviser. Record each answer with role and date in the Đ entry, then update the affected tab.
  - One entry with the next free number, Đ-60 today. A table holds all of DEC-01 to DEC-21 with state, role, date and task, and the provisional answers of section 3 that the register leaves out (corrected: EP-002-V02).
  - Tabs: BR-04, BR-05, BR-06, BR-13, BR-22, BR-24, BR-27, BR-28 and BR-29 are the rules to compare with DEC-02 to DEC-10 and DEC-19; the SOS and skipped-stop events are in tab 5. Write only what a decision says. Names of columns, endpoints, work items and settings keys belong to the task that builds them (corrected: EP-002-V01).
  - The client page is in Vietnamese, one page, without names: per question the current choice, the effect of each answer, the role that answers, and the wanted date. The agent writes it; the owner sends it (corrected: EP-002-V07).
- Tests: None; review of the result
- Acceptance criteria:
  - [ ] EP-002-T01-AC1: Every decision has an answer with date, or a responsible person with a deadline
  - [x] EP-002-T01-AC2: Every answered decision that changes behaviour is merged into its spec tab

### EP-002-T02 · Bring the guidance in line with the code

- Status: ACCEPTED
- Source: [ENG-514](../../improvement-plan/03-engineering-backlog.md#eng-514--bring-the-guidance-in-line-with-the-code) · Documentation · size S · gate G1
- Priority: P3
- Depends on: EP-002-T01
- Files: `CLAUDE.md`, `AGENTS.md`, `README.md`, `.github/pull_request_template.md`, `docs/00-tong-quan.md`, `docs/02-nghiep-vu.md`, `docs/dinh-chinh-dac-ta.md`, `docs/runbooks/phat-hanh-app-tai-xe.md`, `frontend/e2e/driver-trip-execution.spec.ts` (corrected: EP-002-V03, V04)
- Description: `CLAUDE.md` said that some built features do not exist, so agents work on wrong facts. The part about phases P18 to P26 is still not checked.
- Implementation: Merge the corrections. Check the rest of "Current state" against the code, mainly the work of phases P18 to P26. Remove the two references to `docs/plan/`. Add "`CLAUDE.md` still true?" to "Done means" in `CLAUDE.md`.
  - Also correct the broken link, the PR template and the outdated statements of section 3. In the template, replace `spec-reviewer` by the comparison with the specification and "Done means" (corrected: EP-002-V03, V04, V05).
  - In the end-to-end test change only the comment: point to ENG-206 (EP-012-T01), which owns the camera defect. The retry stays (corrected: EP-002-V03).
  - The errata log is history: keep its old paths, and add one sentence at the top that `docs/plan/`, `docs/khao-sat/`, `docs/danh-gia/` and `docs/superpowers/` are only in the git history (corrected: EP-002-V03).
  - The corrections already in the working tree belong to the owner. Build on them, never revert them (corrected: EP-002-V06).
- Tests: None; review of the result
- Acceptance criteria:
  - [x] EP-002-T02-AC1: Each statement about unbuilt features was checked against the code, with the class or migration named in the PR
  - [x] EP-002-T02-AC2: The first search in section 8 finds nothing outside the errata log and the history note in `CLAUDE.md`, and every hit of the second one is true (added: EP-002-V08)

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

No automated tests: the tasks change documents. The review checks the result, with these repeatable checks (corrected: EP-002-V08):

- References to removed files: `git grep -nE "docs/(plan|danh-gia|khao-sat|kiem-thu|qa|superpowers)/|\]\(plan/|spec-(reviewer|navigator)|tms-(phase|spec|done-check)" -- . ":!docs/engineering" ":!docs/improvement-plan" ":!docs/project-audit"`
- Statements about unbuilt work: `git grep -nE "chưa hiện thực|not built" -- CLAUDE.md AGENTS.md README.md docs/0*.md docs/1*.md`. Every hit is true in the code and names its open task (`ENG-xxx`) or what it waits for, as the iOS shell does.
- Comment in the end-to-end test: `cd frontend && pnpm exec prettier --check e2e/driver-trip-execution.spec.ts`; the flow itself runs in CI.

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED | The design may not fit | `/verify-plan`, 2026-12-22 |
| The client answers late | ASSUMED | Work continues on decisions that the owner took for now; a different answer means revision of finished work | Client, accountant, dispatcher |

## 10. Implementation Progress

- Branch: `fix/ENG-001-production-storage`, shared with the uncommitted work of EP-001; commit the two plans separately
- Changed files: `docs/dinh-chinh-dac-ta.md`, `docs/00-tong-quan.md`, `docs/02-nghiep-vu.md`, `docs/05-ung-dung-tai-xe.md`, `docs/runbooks/phat-hanh-app-tai-xe.md`, `CLAUDE.md`, `AGENTS.md`, `.github/pull_request_template.md`, `frontend/e2e/driver-trip-execution.spec.ts` (comment), `docs/engineering/reports/EP-002-client-confirmation.md`. `README.md` needed nothing more
- Blockers: none for the review. For acceptance: the owner sets the deadlines and sends the client page (V07); the untracked folders are merged with or before the guidance (V06)
- Next action: The owner names a deadline for each open decision of Đ-60 and sends `reports/EP-002-client-confirmation.md` to the client (EP-002-V07). Then write the dates into Đ-60 and the page, and run `/review-plan EP-002`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-22 | EP-002-T01 | `git grep` search 2 of section 8 (statements about unbuilt work) | PASS | 11 marks in tabs 2 and 5, each names Đ-60 and its ENG task |
| 2026-12-22 | EP-002-T02 | `git grep` search 1 of section 8 (references to removed files) | PASS | Hits only in the errata log and the history note in `CLAUDE.md:7` |
| 2026-12-22 | EP-002-T02 | `git grep` search 2 of section 8 (statements about unbuilt work) | PASS | Every hit is a mark of Đ-60 or the list in `CLAUDE.md:7`, checked against the code |
| 2026-12-22 | EP-002-T02 | `cd frontend && pnpm exec prettier --check e2e/driver-trip-execution.spec.ts` | PASS | All matched files use Prettier code style |
| 2026-12-22 | EP-002-T02 | `cd frontend && pnpm verify` | PASS | exit 0; 202 tests passed; 1 lint warning in `apps/admin`, no file there changed |
| 2026-12-22 | EP-002-T02 | PR CI job `e2e` | CI_PENDING | Only a comment of the flow changed |
| 2026-12-23 | EP-002-T02 | PR CI job `e2e` | PASS | [e2e](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704471): 20 of 20 at the first attempt |
| 2026-12-23 | EP-002-T02 | `git grep` search 1 of section 8 (references to removed files) | PASS | Review: hits only in the errata log and the history note in `CLAUDE.md:7` |
| 2026-12-23 | EP-002-T02 | `git grep` search 2 of section 8 (statements about unbuilt work) | PASS | Review: only marks of Đ-60 with their task, and `CLAUDE.md:7`, `:62` |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-002-V01 | MAJOR | CLOSED | T01 and the feature tasks would both write the same decisions; new rules could read as built behaviour |
| EP-002-V02 | MAJOR | CLOSED | The decision register omits provisional answers, among them the 04:00 cutoff that IMP-018 names |
| EP-002-V03 | MAJOR | CLOSED | Two more live references to removed files; the errata log needs a history note |
| EP-002-V04 | MAJOR | CLOSED | Two spec tabs still call built features unbuilt |
| EP-002-V05 | MINOR | CLOSED | Four more outdated statements in `CLAUDE.md` |
| EP-002-V06 | MAJOR | CLOSED | The corrected guidance links to folders that are not in git. Condition for EP-002-T02: merge them before it or together with it |
| EP-002-V07 | MAJOR | OPEN | Deadlines and sending need the owner. Condition for EP-002-T01: the owner names a date per open decision and sends the page |
| EP-002-V08 | MINOR | CLOSED | No repeatable check; the removed references had no criterion |
| EP-002-V09 | MINOR | CLOSED | Both tasks change tab 2 and the errata log; T02 now follows T01 |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [x] CI is green: [run on ebb76f0](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489)
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: -
