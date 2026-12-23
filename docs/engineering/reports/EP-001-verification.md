# EP-001 - Verification

## Round 1 · 2026-12-22 · APPROVED_WITH_CONDITIONS · commit b7704bb

| Check | Result | Evidence |
| --- | --- | --- |
| 1 Requirements | OK | Same wording as ENG-001, 002, 003, 504 in the backlog; exports in the proofs bucket follow Đ-35 |
| 2 Existing implementation | OK, one wrong line number (V08) | Files and lines in section 3 of the plan; probe below |
| 3 Reuse | OK | Extends `StorageConfig`, `FakeAdapterGuard`, `smoke.sh` and `app-smoke.test.sh`; nothing is built twice |
| 4 Feasibility, architecture | Corrected (V01, V02, V03, V07) | Probe below |
| 5 Database | Not affected | No migration |
| 6 API | Not affected | T03 uses existing endpoints: `POST /driver/uploads`, `GET /me`, `GET /orders/export`, `GET /exports/{id}` |
| 7 Security | Corrected (V06) | The workflow log is public (Đ-33); no new endpoint, so no new permission test |
| 8 Transactions, failure | Corrected (V01, V06) | Partial failure at startup and in the export |
| 9 Tests | Corrected (V05) | `https://` addresses had no test |
| 10 Criteria | OK with condition (V04) | T03-AC1 and T03-AC2 need staging (DEC-01) |
| 11 Tasks | Corrected (V08) | T02, T03 and T04 share `app-smoke.test.sh` or its test |

### Probe

A minimal Spring context outside the repository loaded the compiled `StorageConfig`, `FakeAdapterGuard` and the real `application.yaml` and `application-aws.yaml`, with profile `aws`. The push beans of the probe copy the conditions of `NoPushSender` and `WebPushSender`. The two YAML files of the build are identical to the source.

| Settings | Result |
| --- | --- |
| As today, `staging` and `prod` | Starts with `LocalFileStorage`; upload address `local://…` |
| Mode `s3` | `https://ex-proofs.s3.ap-southeast-1.amazonaws.com/…`; exports go to the default name `anl-tms-proofs`, not to the configured bucket |
| Mode `s3`, `S3_BUCKET_PROOFS` missing | **Starts**; address contains `%24%7BS3_BUCKET_PROOFS%7D` |
| Push default removed, variable missing | Does not start, on `staging` as well as on `prod` |
| Push default empty, variable missing | Starts without any push sender |
| `WebPushSender` with empty keys | Refused, with an unclear `ArrayIndexOutOfBoundsException` |
| `SesEmailSender` with an empty sender address | Created without an error |

### Findings

**EP-001-V01 · MAJOR · FIXED** – The plan expected that a missing bucket variable stops the app. Binding of `StorageProperties` keeps an unresolved placeholder as text (probe). Effect: uploads fail only when a driver sends a photo. `render-env.sh:34` protects the normal path, but TC-002-I2 would not have failed for a missing bucket. Correction: check in `StorageConfig`, and a test.

**EP-001-V02 · MAJOR · FIXED** – The `aws` profile serves staging and production. Without defaults, `@ConditionalOnProperty` cannot resolve the value and staging does not start either, although the requirement is limited to production. Correction: the guard reads the four environment variables in `prod`; the defaults stay.

**EP-001-V03 · MAJOR · FIXED** – `PushDeliveryListener.java:31` takes a list of senders and `DevicePollJob.java:55` an optional provider, so a typing error means "off" without a message. This contradicts T04-AC1. Correction: the guard accepts only known values, and `ses` needs a sender address. EP-016 must extend the list for tracking.

**EP-001-V04 · MAJOR · OPEN** – `smoke.sh:16,41` runs the account checks only with `SMOKE_*`, and neither `main.yml`, `deploy-prod.yml` nor `deploy.sh:122` sets them. The new checks would always be skipped, so T03-AC2 could not be met. The plan now contains the workflow change. **Condition for EP-001-T03:** the workflows pass the variables, and the owner decides whether production gets one driver and one office test account. Without them production prints "skipped", and only staging is proven.

**EP-001-V05 · MAJOR · FIXED** – `infra/tests/fixtures` holds no parameters; `docker run --env-file` keeps the quotes that `render-env.sh:61` writes; S3 credentials, a non-secure cookie and the seed are needed as well. T01-AC1 asks for `https://` addresses, but the RustFS test uses HTTP. Correction: T02 lists the exact overrides, and the new unit test TC-001-U4 covers the address.

**EP-001-V06 · MAJOR · FIXED** – `DriverUploadKeyPolicy` allows no own prefix, and `ProofObjectRetentionJob` finds only objects with a database row, so test photos would stay for ever. `ExportOrdersUseCase` answers normally with status `FAILED`. A real export would also copy customer data to the runner. Correction: one fixed key, a check of the status, and an empty export.

**EP-001-V07 · MAJOR · FIXED** – T04 asked for Terraform parameters but listed no Terraform file. `docs/runbooks/deploy.md` lets the owner set `config/push-sender` and `config/geocoding-provider` by hand; Terraform would reset them. `render-env.test.sh:63,81,86` expects that the lines are absent. A missing value found only by the guard would stop the running version, so `render-env.sh` has to refuse it first. Correction: files, variables without default, runbook.

**EP-001-V08 · MINOR · FIXED** – The storage mode is in line 94 of `application.yaml`, not 92. T03 and T04 now depend on T02.

**EP-001-V09 · INFO · OPEN** – `bucket-documents` falls back to `anl-tms-documents` on AWS. No code uses `Bucket.DOCUMENTS`. Whoever uses it first must set the bucket.

### Not checked

- NEEDS_VERIFICATION: behaviour on real AWS (instance role, bucket policy, encryption header). RustFS runs without the encryption header, because `S3FileStorage` omits it when an endpoint is set. Evidence comes with the first staging deployment (EP-009).
- NEEDS_VERIFICATION: scripts that need Docker or Terraform; they run only in CI. That `docker run --env-file` keeps quotes is known behaviour of Docker, not tried here.
