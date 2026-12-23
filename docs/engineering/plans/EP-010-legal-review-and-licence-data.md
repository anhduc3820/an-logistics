# EP-010 - Legal review and licence data of the company

## Metadata

- ID: EP-010
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-512, ENG-513)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

A professional confirms the rules about licences, waybill, retention and hosting. The office can enter the licence data that the waybill needs.

Out of scope: moving the 750 kg limit into the rule table (ENG-311).

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Legal review of licence rules, waybill, retention and hosting | [ENG-512](../../improvement-plan/03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting): IMP-020, AUD-10, GAP-19 |
| BRQ2 | Office screen for the company's licence data | [ENG-513](../../improvement-plan/03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data): IMP-020, GAP-19 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `R__fleet_license_class_rules.sql`, `frontend/packages/domain/src/waybill-fields.json` and the privacy text hold assumptions. | ENG-512 | OBSERVED |
| `shared.companies` has `transport_license_no`, which `JdbcCompanyProfiles` reads. No use case writes it. | ENG-513 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | Rules that decide who may drive, and the printed waybill, are not confirmed by a professional. |
| BRQ2 | The transport licence number on the waybill can only be entered with SQL. |

## 5. Proposed Solution

Collect the questions with the present behaviour for the adviser, record the answers in the specification, then build the missing screen.

- **Needs these plans first:** none
- **Why these tasks belong together:** The screen depends on the answer about the waybill fields.

## 6. Technical Design

### Architecture

- **EP-010-T01:** fleet, documents, documentation
- **EP-010-T02:** settings, shared, admin

### Database changes

- **EP-010-T01:** Change of the repeatable migration, if the table changes.
- **EP-010-T02:** Check the rights of `tms_app` on `shared.companies`; add a grant for UPDATE if it is missing.

### API changes

- **EP-010-T02:** Read and update of `/api/v1/company-profile`, permission `settings.manage`, with `version`.

### Compatibility

- **EP-010-T01:** Stricter rules can make present assignments ineligible: list the drivers concerned before the release.
- **EP-010-T02:** Additive.

### Transactions, concurrency and failure

- **EP-010-T01:** No answer before the pilot: the owner accepts the risk in writing.
- **EP-010-T02:** Empty number: the waybill shows an empty field as today.

### Security

- **EP-010-T01:** Personal data and location of storage are part of the review.
- **EP-010-T02:** Audit entry.

## 7. Implementation Tasks

### EP-010-T01 · Legal review of licence rules, waybill, retention and hosting

- Status: BLOCKED
- Source: [ENG-512](../../improvement-plan/03-engineering-backlog.md#eng-512--legal-review-of-licence-rules-waybill-retention-and-hosting) · Business, compliance · size M · gate G1
- Priority: P1
- Depends on: -
- Blocked by: DEC-16, see section 9
- Files: `backend/src/main/resources/db/migration/R__fleet_license_class_rules.sql`, `docs/02-nghiep-vu.md`, `docs/phap-ly/chinh-sach-quyen-rieng-tu.html`, `backend/src/test/java/vn/anlogistics/tms/fleet/domain/LicenseClassMatcherTest.java`
- Description: Rules that decide who may drive, and the printed waybill, are not confirmed by a professional.
- Implementation: Give the adviser the rule table, a sample waybill, the retention periods and the description of the hosting place. Enter corrections with source and effective date. Change tests to the confirmed table. Claude or another agent gives no legal opinion.
- Tests: TC-512-U1 (section 8)
- Acceptance criteria:
  - [ ] EP-010-T01-AC1: A dated written answer exists for each of the four topics

### EP-010-T02 · Office screen for the company's licence data

- Status: PENDING
- Source: [ENG-513](../../improvement-plan/03-engineering-backlog.md#eng-513--office-screen-for-the-companys-licence-data) · Platform, documents · size S · gate G2
- Priority: P3
- Depends on: EP-010-T01
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/CompanyProfiles.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/JdbcCompanyProfiles.java`, `backend/src/main/java/vn/anlogistics/tms/settings/application`, `frontend/apps/admin/src/features/platform/SettingsPage.tsx`, `docs/04-api-su-kien.md`
- Description: The transport licence number on the waybill can only be entered with SQL.
- Implementation: Use case in `settings` to read and change the company profile, with a form on the settings page. The waybill keeps reading `CompanyProfiles`.
- Tests: TC-513-U1, TC-513-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-010-T02-AC1: The waybill shows the number entered on the screen

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-512-U1` Eligibility tests for each confirmed row | unit | EP-010-T01 | here |
| `TC-513-U1` Validation | unit | EP-010-T02 | here |
| `TC-513-I1` Save, conflict, permission matrix, waybill shows the value | integration | EP-010-T02 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| EP-010-T01 waits for DEC-16: Licence table, waybill fields, retention, hosting place | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default. Needs a professional answer | Adviser |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-010-T01 (DEC-16)
- Next action: Run `/verify-plan EP-010`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [ ] CI is green: <link>
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [ ] Specification and `api/openapi.yaml` match the code
- Accepted by: -
