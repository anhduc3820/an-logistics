# EP-001 - Implementation

## Batch 1 · 2026-12-22 · T01, T02, T03 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| T01 | `application-aws.yaml`, `StorageConfig.java`, `FakeAdapterGuard.java`, `AwsProfileConfigTest`, `FakeAdapterGuardTest`, `StorageConfigTest` (new), tab 8 | Before: `Tests run: 20, Failures: 11`; after: `Tests run: 20, Failures: 0` |
| T02 | `infra/tests/app-smoke.test.sh`, `infra/tests/render-env.test.sh`, `infra/tests/fixtures/ssm-params.tsv` (new), `pr.yml` (step name) | `app-smoke.test.sh`: exit 0; TC-002-I1 and TC-002-I2: exit 1, as required |
| T03 | `infra/bin/smoke.sh`, `infra/tests/smoke.test.sh` (new), `infra/tests/fixtures/smoke_api.py` (new), `app-smoke.test.sh`, `main.yml`, `deploy-prod.yml`, `pr.yml`, `deploy.md`, `aws-first-apply.md`, tab 8 | `smoke.test.sh`: 18 checks `ok`; `app-smoke.test.sh` with the real `smoke.sh`: exit 0 |

The container tests ran on this machine with Docker Engine in WSL. The statement "no Docker on this machine" in the rules is no longer exact; `*IT` still run only in CI.

TC-002-I1 and I2 ran in temporary copies: the first JAR without `mode: s3`, the second environment file without `S3_BUCKET_PROOFS`.

Deviations from the plan:

- T02 does not repeat the upload steps. It runs the real `smoke.sh` of T03 against the container and then checks the object in the bucket with `head-object`. curl gets the published RustFS port through `CURL_HOME/.curlrc`; the signed address is not changed.
- T03 has its own script test (`smoke.test.sh`) and a step in `pr.yml`, because the failure cases need a fake API.
- `application-local.yaml` keeps its unused `bucket-static` key: the plan names only the `aws` profile.

Defect found and corrected in T03: the driver check of `smoke.sh` posted `events:batch` without the CSRF header, so it could only answer 403. Nobody saw it because no workflow set `SMOKE_DRIVER_*`.

## Batch 2 · 2026-12-22 · T04 · not committed

| Task | Files changed | Tests (command, result line) |
| --- | --- | --- |
| T04 | `FakeAdapterGuard.java`, `FakeAdapterGuardTest`, `render-env.sh`, `render-env.test.sh`, `deploy.test.sh`, `ssm-params.tsv`, `.env.server.example`, Terraform module `tms-env` with tests, `envs/staging`, `envs/prod`, `deploy.md`, `aws-first-apply.md`, tab 6 | `FakeAdapterGuardTest`: before `Tests run: 11, Failures: 5`, after `Failures: 0`; script tests exit 0; see section 11 of the plan for Terraform |

Deviations from the plan:

- `application-aws.yaml` did not change for T04: the guard reads the environment variables (EP-001-V02).
- Terraform also validates the values, with the same sets as the guard; simulated values are allowed only on staging.
- Both environments start with `none` for all four integrations. That is the behaviour of today, now written down.

Open issues:

- Condition EP-001-V04: the workflows pass the `SMOKE_*` secrets. The owner still decides whether test accounts may exist in production; without them the script prints `bỏ qua`.
- T03-AC1 and T03-AC2 need staging (DEC-01).
- Observation, not changed: `infra/ci/e2e-stack.sh` waits for the policy reload with `GET /me`, but `/me` reads permissions from the database and not from the enforcer. The wait can end up to 60 s too early and may cause a 403 in the first Playwright flow.

Next task: none. `/review-plan EP-001`.
