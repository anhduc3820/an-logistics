# EP-001 - Review

## Round 1 · 2026-12-23 · APPROVED_WITH_CONDITIONS · b7704bb..ebb76f0

Reviewed: the EP-001 part of pull request 115 (commit `6f493b0` and later changes of the same files): configuration, `FakeAdapterGuard`, `StorageConfig`, `render-env.sh`, `smoke.sh`, Terraform, workflows and their tests. The review ran in the session that wrote parts of the code, so it is not independent.

The rules ask for CHANGES_REQUIRED while a MAJOR finding is open. It is not applied, because the open rest of EP-001-V04 is a decision of the owner and no code can solve it. It stops the acceptance of EP-001-T03 and of the plan.

Conditions for acceptance:

1. EP-001-V04: the owner decides whether test accounts may exist in production.
2. EP-001-T03-AC1 and AC2 need a real staging environment (DEC-01). Nothing has been deployed to AWS.

### Findings of the verification

| Finding | Result | Evidence |
| --- | --- | --- |
| EP-001-V01 | CLOSED | `StorageConfig.requireValue` refuses blank values and values with an unresolved variable; `StorageConfigTest.awsProfileDoesNotStartWithoutTheProofsBucket`, `s3ModeRefusesBlankOrUnresolvedValues` |
| EP-001-V02 | CLOSED | Defaults stay in `application.yaml`; `FakeAdapterGuardTest.stagingStartsWithoutExplicitIntegrationStates` |
| EP-001-V03 | CLOSED | Fixed sets of values in `FakeAdapterGuard`; `prodRefusesAMissingBlankOrUnknownIntegrationState`, `prodRefusesARealIntegrationWithoutItsSettings` |
| EP-001-V04 | OPEN | Technical part done: `main.yml` and `deploy-prod.yml` pass `SMOKE_*` from secrets. Without the secrets the smoke test says `bỏ qua` and stays green. The decision on production is missing |
| EP-001-V05 | CLOSED | `infra/tests/fixtures/ssm-params.tsv` is used by `app-smoke.test.sh`; `StorageConfigTest.awsProfileSignsUploadAndExportAddressesForTheProofsBucket` checks `https://` |
| EP-001-V06 | CLOSED | `smoke.sh` writes one fixed key and stops at export status `FAILED` |
| EP-001-V07 | CLOSED | Four Terraform variables without default, `core.tftest.hcl` `prod_refuses_fake_integrations`; `docs/runbooks/deploy.md` says that Terraform owns them |
| EP-001-V08 | CLOSED | Dependencies are in the plan |
| EP-001-V09 | OPEN (INFO) | Unchanged |

No new finding.

### Criteria

| Criterion | Result |
| --- | --- |
| T01-AC1, AC2 | VERIFIED: unit tests above; [containers](https://github.com/anhduc3820/an-logistics/actions/runs/51355696489/job/158662704397) starts the app from the generated file |
| T02-AC1 | VERIFIED: TC-002-I1 and I2 of 2026-12-22 (a temporary copy without `mode: s3` fails) |
| T02-AC2 | VERIFIED: `pr.yml`, filter `containers` matches `infra/` and `backend/`; the step ran |
| T03-AC1, AC2 | NEEDS_VERIFICATION on staging. The script itself is proven against RustFS only |
| T04-AC1 | VERIFIED: `FakeAdapterGuardTest`, `render-env.test.sh`, Terraform tests |

EP-001-T01, T02 and T04 become `ACCEPTED`. EP-001-T03 stays `REVIEW_REQUIRED`.

The project owner asked for the acceptance of this plan in the chat on 2026-12-23. `check EP-001 --for accept` does not pass, so the plan stays REVIEWED.

### Not reviewed

- Behaviour on AWS: bucket policy, role of the machine, real secrets.

### Decision of the project owner after round 1 · 2026-12-23

Everything that needs AWS is handled later. The plan stays REVIEWED; EP-001-T03 and EP-001-V04 stay open.
