# EP-001 - Production storage and explicit integration settings

## Metadata

- ID: EP-001
- Status: REVIEWED
- Created: 2026-12-22
- Updated: 2026-12-23
- Source: import of docs/improvement-plan (ENG-001, ENG-002, ENG-003, ENG-504)
- Base commit: b7704bb
- Verification: APPROVED_WITH_CONDITIONS
- Verified design: cf009137bb72
- Implementation: DONE
- Review: APPROVED_WITH_CONDITIONS

## 1. Objective

Make sure that a server started from the generated settings stores photos in S3 and never falls back silently to local storage or simulated integrations. Today a delivery photo on AWS would be written into the container and lost at the next deployment.

Out of scope: the first AWS deployment itself, and time limits for storage calls.

## 2. Business Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| BRQ1 | Use S3 in the AWS profile and refuse local storage in production | [ENG-001](../../improvement-plan/03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production): IMP-001, AUD-01, GAP-01, TD-03, TD-04 |
| BRQ2 | CI test that starts the app from the generated server settings | [ENG-002](../../improvement-plan/03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings): IMP-002, AUD-01, GAP-01, TD-05, T-01 |
| BRQ3 | Upload and export check after every deployment | [ENG-003](../../improvement-plan/03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment): IMP-002, AUD-01, GAP-01 |
| BRQ4 | Require an explicit state for every integration in production | [ENG-504](../../improvement-plan/03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production): IMP-013, AUD-06, GAP-06, GAP-13, TD-03 |

## 3. Existing Implementation

Taken from the source and checked in the code on 2026-12-22, commit `b7704bb`.

| Fact | Evidence | Label |
| --- | --- | --- |
| `tms.storage.mode` defaults to `local` (`backend/src/main/resources/application.yaml:94`; corrected: EP-001-V08). The `aws` profile sets bucket names but not the mode, `infra/bin/render-env.sh` never writes `TMS_STORAGE_MODE`, and `StorageConfig` falls back to local for every value other than `s3`. `FakeAdapterGuard` does not check storage. | `application-aws.yaml:28-33`, `StorageConfig.java:23,53`, `FakeAdapterGuard.java:11-15`; probe in the verification report | VERIFIED |
| `infra/tests/app-smoke.test.sh` starts the container with its own hand-written variables. `infra/tests/render-env.test.sh` checks the generated file but does not start the app with it. | `app-smoke.test.sh:39-46`, `render-env.test.sh:120-131` | VERIFIED |
| `infra/bin/smoke.sh` checks health, login and an empty event batch. Login and batch run only with `SMOKE_*` variables, which no workflow and no script sets. | `smoke.sh:16,41`; `main.yml`, `deploy-prod.yml` and `deploy.sh:122` pass none | VERIFIED |
| `application.yaml` uses `none`. `render-env.sh` writes optional parameters only if they exist and does not know `TMS_TRACKING_PROVIDER`. An unknown push or tracking value starts without any sender or provider. | `application.yaml:65,68,73,79`, `render-env.sh:89-107`, `PushDeliveryListener.java:31`, `DevicePollJob.java:55` | VERIFIED |

## 4. Gap Analysis

| Requirement | Problem today |
| --- | --- |
| BRQ1 | On AWS the app stores proof photos inside the container, so they are lost at the next deployment. Driver upload addresses are not S3 addresses. |
| BRQ2 | No test starts the app the way the server does, so the storage defect passed every check. |
| BRQ3 | After a deployment nobody knows whether photos can be stored. |
| BRQ4 | Push, email, tracking and geocoding are off by default, and nobody notices. |

## 5. Proposed Solution

Correct the settings of the `aws` profile first, prove them in CI with the real generated environment file, extend the check after deployment, and then require an explicit state for each integration.

- **Needs these plans first:** none
- **Why these tasks belong together:** All four change the start-up configuration (`application-aws.yaml`, `render-env.sh`, the start-up guard and the smoke test).

## 6. Technical Design

### Architecture

- **EP-001-T01:** shared, configuration
- **EP-001-T02:** infra tests only
- **EP-001-T03:** infra scripts
- **EP-001-T04:** shared, infrastructure

### Database changes

None.

### API changes

None.

### Compatibility

- **EP-001-T01:** Local development and CI keep `local`, because only the `aws` profile and the `prod` guard change.
- **EP-001-T02:** Test code only.
- **EP-001-T03:** The checks stay optional when the smoke accounts are not configured, but the script then prints that they were skipped.
- **EP-001-T04:** Deployment fails until the four parameters exist: put this into the runbook, and release it before production is created. The failure comes from `render-env.sh`, before the running version is replaced. Staging may keep simulated values, because the guard stays limited to `prod` (corrected: EP-001-V02).

### Transactions, concurrency and failure

- **EP-001-T01:** Missing bucket variable: the app must stop at startup, not at the first upload. Spring does not do this by itself: an unresolved placeholder in `StorageProperties` stays as literal text, so `StorageConfig` has to check it (corrected: EP-001-V01).
- **EP-001-T02:** The S3 endpoint and the test credentials must be the only storage settings changed; overriding the mode or a bucket name would hide the defect again (corrected: EP-001-V05).
- **EP-001-T03:** S3 answers 403; the export job never finishes (limit the wait); the export request answers 200 with status `FAILED`, so the script checks the status (corrected: EP-001-V06).
- **EP-001-T04:** `webpush` without a key pair must fail at startup too.

### Security

- **EP-001-T01:** Photos leave the container and rely on the instance role; no access key is added.
- **EP-001-T02:** Use generated test values. Never read real parameters.
- **EP-001-T03:** Never print the presigned address, cookie or password. The workflow log is public: export with a filter that matches nothing, so that no customer data leaves production, and discard the file (corrected: EP-001-V06).
- **EP-001-T04:** The error names the key, never a value of a secret.

## 7. Implementation Tasks

### EP-001-T01 · Use S3 in the AWS profile and refuse local storage in production

- Status: ACCEPTED
- Source: [ENG-001](../../improvement-plan/03-engineering-backlog.md#eng-001--use-s3-in-the-aws-profile-and-refuse-local-storage-in-production) · Platform, proof of delivery · size S · gate G0
- Priority: P0
- Depends on: -
- Files: `backend/src/main/resources/application-aws.yaml`, `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`, `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/StorageConfig.java`, `backend/src/test/java/vn/anlogistics/tms/AwsProfileConfigTest.java`, `backend/src/test/java/vn/anlogistics/tms/shared/FakeAdapterGuardTest.java`, `backend/src/test/java/vn/anlogistics/tms/shared/infrastructure/StorageConfigTest.java` (new), `docs/08-ha-tang-van-hanh.md`
- Description: On AWS the app stores proof photos inside the container, so they are lost at the next deployment. Driver upload addresses are not S3 addresses.
- Implementation: In S3 mode `StorageConfig` also refuses a region, proofs or exports bucket that is blank or still contains `${`, and names the key (corrected: EP-001-V01). `AwsProfileConfigTest` expects `bucket-static` today, and `FakeAdapterGuardTest` starts `prod` without a storage mode: adapt both, without weakening them. Set `tms.storage.mode: s3` and `bucket-exports: ${S3_BUCKET_PROOFS}` (Đ-35) in the `aws` profile. Make `StorageConfig` accept only `s3` and `local`, and throw for anything else. Extend `FakeAdapterGuard` so that `tms.env=prod` refuses a mode that is missing, empty or not `s3`. Remove the unused `bucket-static` key; keep `S3_BUCKET_STATIC` in `render-env.sh`, because `infra/compose.yaml:11` gives it to Caddy.
- Tests: TC-001-U1, TC-001-U2, TC-001-U3, TC-001-U4 (section 8)
- Acceptance criteria:
  - [x] EP-001-T01-AC1: An app started with only the variables written by `infra/bin/render-env.sh` returns `https://` upload addresses for the configured proofs bucket
  - [x] EP-001-T01-AC2: `prod` with a local or unknown storage mode does not start

### EP-001-T02 · CI test that starts the app from the generated server settings

- Status: ACCEPTED
- Source: [ENG-002](../../improvement-plan/03-engineering-backlog.md#eng-002--ci-test-that-starts-the-app-from-the-generated-server-settings) · Platform, delivery pipeline · size M · gate G0
- Priority: P0
- Depends on: EP-001-T01
- Files: `infra/tests/app-smoke.test.sh`, `infra/tests/render-env.test.sh`, `infra/tests/fixtures/` (new parameter file), `.github/workflows/pr.yml`
- Description: No test starts the app the way the server does, so the storage defect passed every check.
- Implementation: In the smoke test, generate the file with `render-env.sh` from the test parameters, start the container with it, and override only the addresses of PostgreSQL, Redis and the S3 endpoint (RustFS, as in `infra/ci/e2e-stack.sh`). The parameters are inline in `render-env.test.sh:25-42` today: move them to `infra/tests/fixtures` and use them in both tests. Remove the single quotes of the generated file first, because `docker run --env-file` keeps them. Also needed: `TMS_S3_ENDPOINT`, test credentials through `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY`, `TMS_COOKIE_SECURE=false` for HTTP, `ops/seed/run.sh` with `TMS_ENV=staging`, and a wait for the policy reload of up to 60 s. No other override (corrected: EP-001-V05). Log in as a seeded driver, request an upload address, PUT a small JPEG, and check that the object exists in the bucket.
- Tests: TC-002-I1, TC-002-I2 (section 8)
- Acceptance criteria:
  - [x] EP-001-T02-AC1: Reverting ENG-001 makes this CI step fail
  - [x] EP-001-T02-AC2: The step runs in the PR workflow whenever `backend/` or `infra/` changes

### EP-001-T03 · Upload and export check after every deployment

- Status: REVIEW_REQUIRED
- Source: [ENG-003](../../improvement-plan/03-engineering-backlog.md#eng-003--upload-and-export-check-after-every-deployment) · Platform, operations · size S · gate G1
- Priority: P0
- Depends on: EP-001-T01, EP-001-T02
- Files: `infra/bin/smoke.sh`, `infra/tests/app-smoke.test.sh`, `.github/workflows/main.yml`, `.github/workflows/deploy-prod.yml`, `docs/runbooks/deploy.md`, `docs/runbooks/aws-first-apply.md`, `docs/08-ha-tang-van-hanh.md`
- Description: After a deployment nobody knows whether photos can be stored.
- Implementation: With the test driver account, call `POST /api/v1/driver/uploads`, PUT a tiny image and fail if S3 refuses. With the office account, request a small export and download it. Remove or expire test objects through a fixed key prefix or the existing retention rule. In detail: the key must match `DriverUploadKeyPolicy`, and the retention job deletes only objects with a database row, so use one fixed key `proofs/{companyId}/2020/01/{fixed UUID}.jpg` with `companyId` from `GET /api/v1/me`. Each run overwrites it, and old versions expire after 30 days. Export with `GET /api/v1/orders/export` and a filter that matches nothing, check `DONE` in `GET /api/v1/exports/{id}`, and download it; exports expire after 7 days (corrected: EP-001-V06). Give the `SMOKE_*` variables to the smoke step of both workflows from GitHub secrets, and describe the secrets in the runbooks (corrected: EP-001-V04).
- Tests: TC-003-I1 (section 8)
- Acceptance criteria:
  - [ ] EP-001-T03-AC1: On staging, a wrong bucket policy makes the smoke test fail
  - [ ] EP-001-T03-AC2: The log of a successful deployment shows the upload and export lines as `ok`

### EP-001-T04 · Require an explicit state for every integration in production

- Status: ACCEPTED
- Source: [ENG-504](../../improvement-plan/03-engineering-backlog.md#eng-504--require-an-explicit-state-for-every-integration-in-production) · Platform · size S · gate G1
- Priority: P1
- Depends on: EP-001-T01, EP-001-T02
- Files: `backend/src/main/java/vn/anlogistics/tms/shared/FakeAdapterGuard.java`, `backend/src/main/resources/application-aws.yaml`, `infra/bin/render-env.sh`, `infra/tests/render-env.test.sh`, `backend/src/test/java/vn/anlogistics/tms/shared/FakeAdapterGuardTest.java`, `docs/runbooks/aws-first-apply.md`, `docs/runbooks/deploy.md`, `infra/.env.server.example`, `infra/tests/deploy.test.sh`, `infra/terraform/modules/tms-env/config.tf`, `infra/terraform/modules/tms-env/variables.tf`, `infra/terraform/modules/tms-env/tests/`, `infra/terraform/envs/staging/main.tf`, `infra/terraform/envs/prod/main.tf`, `docs/06-tich-hop-ben-ngoai.md`
- Description: Push, email, tracking and geocoding are off by default, and nobody notices.
- Implementation: In `prod`, `FakeAdapterGuard` requires `TMS_PUSH_SENDER`, `TMS_MAIL_SENDER`, `TMS_TRACKING_PROVIDER` and `TMS_GEOCODING_PROVIDER` to be written; `none` is allowed. To notice a missing value, the guard reads the four environment variables themselves; missing and blank are refused. The defaults in `application.yaml` stay, because removing them in the `aws` profile also stops staging (corrected: EP-001-V02). The guard accepts only known values, so that a typing error is not a silent "off": push `none`, `webpush`; mail `none`, `ses` with a sender address; geocoding `none`, `vietmap`; tracking `none` until EP-016 adds a provider (corrected: EP-001-V03). Add the tracking parameter to the script and make all four required there. Add them to Terraform as variables without a default, set per environment in `envs/*/main.tf`. Terraform then owns them: replace the manual steps for `config/push-sender` and `config/geocoding-provider` in `deploy.md` (corrected: EP-001-V07).
- Tests: TC-504-U1, TC-504-I1 (section 8)
- Acceptance criteria:
  - [x] EP-001-T04-AC1: A production server does not start while the state of an integration is unknown

## 8. Testing Strategy

General rules: [04-testing-strategy.md](../../improvement-plan/04-testing-strategy.md). Test IDs come from the source.

| Scenario | Level | Task | Runs |
| --- | --- | --- | --- |
| `TC-001-U1` `AwsProfileConfigTest`: the `aws` profile has mode `s3` and all bucket values come from variables | unit | EP-001-T01 | here |
| `TC-001-U2` `FakeAdapterGuardTest`: `prod` with `local`, empty and unknown mode does not start; `prod` with `s3` starts; `staging` is not affected by the guard | unit | EP-001-T01 | here |
| `TC-001-U3` `StorageConfig` with mode `S4` throws with the key name in the message; the same for a blank or unresolved bucket and region in S3 mode (corrected: EP-001-V01) | unit | EP-001-T01 | here |
| `TC-001-U4` With the values of the `aws` profile and no endpoint, upload and export addresses start with `https://` and name the proofs bucket (corrected: EP-001-V05) | unit | EP-001-T01 | here |
| `TC-002-I1` The script passes on the current branch and fails when `mode: s3` is removed from the `aws` profile (run both once and put the output in the PR) | integration | EP-001-T02 | CI |
| `TC-002-I2` The script fails when a required variable is removed from the generated file | integration | EP-001-T02 | CI |
| `TC-003-I1` Script test with a refused upload, a slow export, an export with status `FAILED` and missing accounts | integration | EP-001-T03 | CI |
| `TC-504-U1` Each missing value, blank, `none`, fake value, real value, unknown value; `ses` without a sender; staging without the values starts (corrected: EP-001-V03) | unit | EP-001-T04 | here |
| `TC-504-I1` The test of ENG-002 with and without the four values; `render-env.sh` stops when one is missing; Terraform test for the four parameters | integration | EP-001-T04 | CI |

## 9. Risks & Assumptions

| Item | Label | Effect if wrong | Answer needed from |
| --- | --- | --- | --- |
| The facts in section 3 are still true in the current code | VERIFIED | The design may not fit | – |
| Test accounts for the check after deployment exist on staging (seed) and may be created in production | NEEDS_VERIFICATION | In production the upload check stays skipped, and the script says so | Project owner |
| The check after deployment (ENG-003) can be shown on a real server only after the first staging deployment | ASSUMED | Its evidence stays open until staging exists | Project owner (DEC-01) |

## 10. Implementation Progress

- Branch: fix/ENG-001-production-storage
- Changed files: listed per task in [the report](../reports/EP-001-implementation.md); not committed
- Blockers: -
- Next action: Deferred by the project owner on 2026-12-23, until the AWS work starts. Outside this repository, before acceptance: (1) the owner decides whether test accounts may exist in production (EP-001-V04); (2) staging exists (DEC-01), then prove EP-001-T03-AC1 and AC2 there. After that `/review-plan EP-001`

## 11. Test Evidence

| Date | Task | Command | Result | Evidence |
| --- | --- | --- | --- | --- |
| 2026-12-22 | EP-001-T01 | `./mvnw test -Dtest='AwsProfileConfigTest,FakeAdapterGuardTest,StorageConfigTest'` | FAIL | Before the change. Expected: `Tests run: 20, Failures: 11`, the missing behaviour |
| 2026-12-22 | EP-001-T01 | `./mvnw test -Dtest='AwsProfileConfigTest,FakeAdapterGuardTest,StorageConfigTest'` | PASS | After the change. `Tests run: 20, Failures: 0, Errors: 0` |
| 2026-12-22 | EP-001-T02 | `bash infra/tests/render-env.test.sh` (WSL Docker) | PASS | exit 0, 38 checks `ok` |
| 2026-12-22 | EP-001-T02 | `bash infra/tests/app-smoke.test.sh` (WSL Docker) | PASS | exit 0, `ok   ảnh của tài xế nằm trong bucket ex-staging-proofs` |
| 2026-12-22 | EP-001-T02 | TC-002-I1: same script, `mode: s3` removed from the JAR of a temporary copy | PASS | Script fails as required: `curl: (1) Protocol "local" not supported`, exit 1 |
| 2026-12-22 | EP-001-T02 | TC-002-I2: same script, `S3_BUCKET_PROOFS` removed from the generated file in a temporary copy | PASS | Script fails as required: app does not start, `FAIL ứng dụng không khoẻ`, exit 1 |
| 2026-12-22 | EP-001-T02 | PR workflow, job `containers` | CI_PENDING | Not pushed |
| 2026-12-22 | EP-001-T03 | `bash infra/tests/smoke.test.sh` | FAIL | Before the change. Expected: also shows that the driver check never worked (POST without the CSRF header) |
| 2026-12-22 | EP-001-T03 | `bash infra/tests/smoke.test.sh` | PASS | After the change. exit 0, 18 checks `ok` |
| 2026-12-22 | EP-001-T03 | `bash infra/tests/app-smoke.test.sh` with the real `smoke.sh` (WSL Docker) | PASS | exit 0, `ok   xuất và tải file`, `ok   tải ảnh lên S3` |
| 2026-12-22 | EP-001-T02 | TC-002-I1 and TC-002-I2 again with the final script | PASS | Both temporary copies fail as required, exit 1 |
| 2026-12-22 | EP-001-T03 | `shellcheck:v0.11.0` on the four changed scripts, `actionlint:1.7.12` | PASS | exit 0 for both |
| 2026-12-22 | EP-001-T01, T02, T03 | `cd backend && ./mvnw -B verify -DskipITs` | PASS | `Tests run: 909, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` |
| 2026-12-22 | EP-001-T03 | PR workflow, job `containers` | CI_PENDING | Not pushed |
| 2026-12-22 | EP-001-T03 | Smoke check on staging (AC1, AC2) | CI_PENDING | Staging does not exist yet (DEC-01) |
| 2026-12-22 | EP-001-T04 | `./mvnw test -Dtest=FakeAdapterGuardTest` | FAIL | Before the change. Expected: `Tests run: 11, Failures: 5` |
| 2026-12-22 | EP-001-T04 | `./mvnw test -Dtest=FakeAdapterGuardTest` | PASS | After the change. `Tests run: 11, Failures: 0, Errors: 0` |
| 2026-12-22 | EP-001-T04 | `render-env`, `deploy`, `release`, `smoke`, `compose` `.test.sh` (WSL) | PASS | exit 0; 52, 51, 22, 18, 40 checks `ok` |
| 2026-12-22 | EP-001-T04 | `terraform-check.sh` in `hashicorp/terraform:1.17.2`, mock providers | PASS | `Success! 26 passed, 0 failed.` |
| 2026-12-22 | EP-001-T02, T03, T04 | `bash infra/tests/app-smoke.test.sh` on the final code (WSL Docker) | PASS | exit 0 |
| 2026-12-22 | EP-001-T04 | `shellcheck:v0.11.0` on `infra/bin/*.sh`, `infra/tests/*.sh` | PASS | exit 0 |
| 2026-12-22 | all | `cd backend && ./mvnw -B verify -DskipITs` | PASS | `Tests run: 916, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` |
| 2026-12-22 | EP-001-T04 | PR workflow, jobs `backend`, `containers`, `terraform` | CI_PENDING | Not pushed |
| 2026-12-23 | EP-001-T02 | PR workflow, job `containers` | PASS | [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397): `app-smoke.test.sh`, photo found in the bucket of the generated file |
| 2026-12-23 | EP-001-T03 | PR workflow, job `containers` | PASS | [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397): `smoke.test.sh`, and `ok   xuất và tải file`, `ok   tải ảnh lên S3` |
| 2026-12-23 | EP-001-T04 | PR workflow, jobs `backend`, `containers`, `terraform` | PASS | [backend (a)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704512), [backend (b)](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704477), [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397), [terraform](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704437): 26 passed, 0 failed |

## 12. Review Findings

| ID | Severity | State | Summary |
| --- | --- | --- | --- |
| EP-001-V01 | MAJOR | CLOSED | A missing bucket variable does not stop the app; the plan assumed that it does |
| EP-001-V02 | MAJOR | CLOSED | Removing the defaults in the `aws` profile also stops staging |
| EP-001-V03 | MAJOR | CLOSED | An unknown push or tracking value switches the integration off silently; `ses` starts without a sender |
| EP-001-V04 | MAJOR | OPEN | No workflow passes `SMOKE_*`. Condition for EP-001-T03: pass them, and the owner decides on test accounts in production |
| EP-001-V05 | MAJOR | CLOSED | T02 needs more overrides than named, the parameter fixtures do not exist, and no test covered the `https://` addresses |
| EP-001-V06 | MAJOR | CLOSED | Test photos would never expire, and a failed export answers 200 |
| EP-001-V07 | MAJOR | CLOSED | T04 lacked the Terraform files and collided with the manual parameters of the runbook |
| EP-001-V08 | MINOR | CLOSED | Wrong line number; T03 and T04 also change files or tests of T02, dependency added |
| EP-001-V09 | INFO | OPEN | `bucket-documents` has no value on AWS; no code uses it |

## 13. Final Acceptance

- [ ] All tasks are ACCEPTED or dropped with agreement
- [ ] Every acceptance criterion is VERIFIED
- [x] CI is green: [run on ebb76f0](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489)
- [ ] No BLOCKER, CRITICAL or MAJOR finding is open
- [x] Specification and `api/openapi.yaml` match the code
- Accepted by: -
