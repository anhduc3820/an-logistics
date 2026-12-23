# EP-012 - Field readiness on real phones

## Metadata

- ID: EP-012
- Status: DRAFT
- Created: 2026-12-22
- Updated: 2026-12-22
- Source: import of docs/improvement-plan (ENG-206, ENG-207, ENG-015)
- Base commit: b7704bb
- Verification: NOT_VERIFIED
- Verified design: -
- Implementation: NOT_STARTED
- Review: NOT_REVIEWED

## 1. Objective

Camera, offline work, messages and the SOS chain are proven on the phones that the drivers really use, also at night.

Out of scope: apps in the stores, and new functions.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Fix the blank camera preview | [ENG-206](../../improvement-plan/03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview): IMP-006, AUD-12, GAP-01 |
| BRQ2 | Trials on every phone model in use | [ENG-207](../../improvement-plan/03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use): IMP-006, AUD-02, GAP-06, GAP-18, T-13 |
| BRQ3 | SOS duty list, enforced hotline and night rehearsal | [ENG-015](../../improvement-plan/03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal): IMP-021, AUD-11, GAP-20 |

## 3. Existing Implementation

Taken from the source, not checked again during the import.

| Fact | Evidence | Label |
| --- | --- | --- |
| `PhotoField.tsx:61-79` attaches the stream in one animation frame; if the video element is not mounted yet, it is never attached. The end-to-end test repeats the step to hide this. | ENG-206 | OBSERVED |
| Everything was tested in desktop browsers. | ENG-207 | OBSERVED |
| `sos.oncall_user_ids` and `sos.hotline` are empty by default. `infra/bin/smoke.sh` prints a warning. | ENG-015 | OBSERVED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | The preview is sometimes blank, so the driver cannot take the required photo. |
| BRQ2 | Behaviour on real phones is unknown. |
| BRQ3 | Nobody is assigned at night, and empty settings only cause a warning. |

## 5. Proposed Solution

Correct the known camera defect, test every phone model on staging, then enter the duty list and rehearse one SOS at night.

- **Needs these plans first:** EP-003 (EP-003-T04); EP-004 (EP-004-T03); EP-007 (EP-007-T02); EP-008 (EP-008-T01); EP-009 (EP-009-T01)
- **Why these tasks belong together:** The proof of all three needs real phones and staging.

## 6. Technical Design

### Architecture

- **EP-012-T01:** driver app
- **EP-012-T02:** operations, driver app
- **EP-012-T03:** operations, infra script

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-012-T01:** Same photos.
- **EP-012-T02:** No code.
- **EP-012-T03:** Staging keeps the warning.

### Transactions, concurrency and failure

- **EP-012-T01:** Permission refused; camera used by another app; app in the background and back.
- **EP-012-T02:** iOS removes stored data after long disuse: test after 7 days without opening the app.
- **EP-012-T03:** The person on duty has notifications switched off or a silent phone; escalation must reach the substitute.

### Security

- **EP-012-T01:** The camera must be off when the screen closes.
- **EP-012-T02:** Use test accounts and test orders. No photos of real people.
- **EP-012-T03:** Phone numbers of staff stay in the settings table.

## 7. Implementation Tasks

### EP-012-T01 · Fix the blank camera preview

- Status: PENDING
- Source: [ENG-206](../../improvement-plan/03-engineering-backlog.md#eng-206--fix-the-blank-camera-preview) · Driver, proof of delivery · size S · gate G1
- Priority: P1
- Depends on: -
- Files: `frontend/apps/driver/src/media/PhotoField.tsx`, `frontend/apps/driver/src/platform/camera.ts`, `frontend/apps/driver/src/media/photoCapture.test.ts`, `frontend/e2e/driver-trip-execution.spec.ts`
- Description: The preview is sometimes blank, so the driver cannot take the required photo.
- Implementation: Attach the stream in the `ref` callback or in an effect that depends on `live`. Enable capture after `loadedmetadata` and successful `play()`. If no frame arrives within 3 seconds, stop the tracks and switch to the file fallback. Stop tracks on close and unmount.
- Tests: TC-206-U1, TC-206-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-012-T01-AC1: The end-to-end test passes 20 times without a repeated attempt

### EP-012-T02 · Trials on every phone model in use

- Status: PENDING
- Source: [ENG-207](../../improvement-plan/03-engineering-backlog.md#eng-207--trials-on-every-phone-model-in-use) · Driver · size M · gate G1
- Priority: P1
- Depends on: EP-009-T01, EP-004-T03, EP-003-T04, EP-008-T01, EP-012-T01
- Files: `docs/runbooks/phat-hanh-app-tai-xe.md`, `docs/huong-dan`
- Description: Behaviour on real phones is unknown.
- Implementation: For each model: 20 photos in a row, push with the screen off, one hour in the background, flight mode for one route, low storage, a full shift for the battery, and an update of the app with a full queue. Record results in a table; open one task per defect.
- Tests: TC-207-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-012-T02-AC1: Every model has a dated result for each line
  - [ ] EP-012-T02-AC2: No open P0 or P1 defect remains from the trials

### EP-012-T03 · SOS duty list, enforced hotline and night rehearsal

- Status: BLOCKED
- Source: [ENG-015](../../improvement-plan/03-engineering-backlog.md#eng-015--sos-duty-list-enforced-hotline-and-night-rehearsal) · Safety, operations · size S · gate G1
- Priority: P1
- Depends on: EP-009-T01, EP-007-T02
- Blocked by: DEC-11, see section 9
- Files: `infra/bin/smoke.sh`, `docs/huong-dan/truc-dem.md`, `infra/tests/app-smoke.test.sh`
- Description: Nobody is assigned at night, and empty settings only cause a warning.
- Implementation: Enter the names, substitutes and hotline in the settings, not in the repository. Make the smoke test fail in `prod` when either is empty. Send one alert at night from a real phone and record the times.
- Tests: TC-015-I1, TC-015-E1 (section 8)
- Acceptance criteria:
  - [ ] EP-012-T03-AC1: The person on duty confirms the alert within `sos.escalate_after_min`, and the result is recorded in the guide

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-206-U1` Delayed mounting, no frame within the limit, unmount stops the tracks | unit | EP-012-T01 | here |
| `TC-206-E1` Remove the repeated attempt from the existing test and run it 20 times | e2e or manual | EP-012-T01 | CI, staging or device |
| `TC-207-E1` The manual list above, signed by the tester | e2e or manual | EP-012-T02 | CI, staging or device |
| `TC-015-I1` Script test: `prod` with an empty hotline or empty duty list fails, `staging` warns | integration | EP-012-T03 | CI |
| `TC-015-E1` Manual rehearsal at night on a real phone | e2e or manual | EP-012-T03 | CI, staging or device |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | NEEDS_VERIFICATION | The design may not fit | `/verify-plan` |
| The cause of the blank camera preview is not proven yet | NEEDS_VERIFICATION | The correction may need another approach | Test on a real phone |
| EP-012-T03 waits for DEC-11: Who is on duty for SOS, who is the substitute, which hotline? | NEEDS_VERIFICATION | Task stays BLOCKED. Proposed default: No default | Client |

## 10. Implementation Progress

- Branch: -
- Changed files: -
- Blockers: EP-012-T03 (DEC-11)
- Next action: Run `/verify-plan EP-012`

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
