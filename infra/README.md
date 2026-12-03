# infra/

Hạ tầng mức A (ADR-10, tab 8 `docs/08-ha-tang-van-hanh.md`). Việc dựng lần đầu trên AWS là của chủ dự án; agent không `apply`.

## Bố cục

| Đường dẫn | Nội dung |
| --- | --- |
| `terraform/global/` | Dùng chung hai môi trường: hosted zone, kho ECR `tms-app` và `tms-postgres`, nhà cung cấp OIDC của GitHub, ngân sách cảnh báo chi phí |
| `terraform/modules/tms-env/` | Mọi tài nguyên của một môi trường, kể cả cảnh báo (`alarms.tf`) |
| `terraform/envs/staging/`, `terraform/envs/prod/` | Mỗi môi trường một state, cùng gọi module `tms-env` |
| `compose.yaml`, `Caddyfile`, `.env.server.example` | Bốn container trên máy chủ |
| `postgres/` | Ảnh `tms-postgres` (PostGIS + pgBackRest, cấu hình sao lưu); `initdb/` tạo ba vai trò cơ sở dữ liệu, dùng chung cho máy chủ và máy lập trình |
| `bootstrap.sh`, `cloudwatch-agent.json` | Dựng máy EC2 mới: Docker, Compose, CloudWatch agent |
| `compose.local.yaml` | Môi trường máy lập trình |
| `bin/` | Đi trong gói phát hành: `deploy.sh`, `render-env.sh`, `smoke.sh`, `backup.sh`, `backup-failed.sh`, `wal-age.sh` (chạy trên máy chủ), `deploy-window.sh` (khung giờ và dạng tag của triển khai chính thức) |
| `ci/` | Chạy trên GitHub Actions: đóng gói phát hành, chạy `deploy.sh` qua SSM, kiểm điều kiện của tag, đưa gói từ `staging` sang `prod`, snapshot trước triển khai |
| `systemd/` | Hẹn giờ sao lưu full/differential, báo khi sao lưu thất bại và đo tuổi WAL; `deploy.sh` cài lên máy |
| `tests/` | Kiểm tra chạy được không cần tài khoản AWS (CI của PR) |

## State Terraform

State nằm trên một bucket S3 **tạo bằng tay** trước lần `init` đầu (Terraform không tự dựng được thứ nó cần để chạy): bật versioning, mã hoá, chặn truy cập công khai. Khoá state bằng file trong cùng bucket (`use_lockfile`), không cần DynamoDB. Tên bucket truyền khi `init`, không ghi trong repo:

```bash
terraform -chdir=infra/terraform/global init \
  -backend-config="bucket=<bucket state>" -backend-config="region=ap-southeast-1"
```

Thứ tự `apply`: `global` trước, rồi `envs/staging`, rồi `envs/prod`. Biến của mỗi gốc chép từ `terraform.tfvars.example` thành `terraform.tfvars` (không commit).

Sau `apply` mỗi môi trường, bấm xác nhận trong thư đăng ký SNS gửi tới `alarm_email`; chưa bấm thì không có cảnh báo nào tới.

## OIDC của GitHub

Kho tạo sau 15/07/2026 nên claim `sub` ở dạng bất biến `repo:<chủ>@<id chủ>/<kho>@<id kho>:…`. Giá trị mặc định của biến `github_oidc_repository` (module `tms-env`) là của kho này; chuyển kho sang chủ khác hoặc tạo lại kho thì đổi biến, nếu không vai trò triển khai không assume được.

## Triển khai (`.github/workflows/main.yml`)

Chỉ chạy khi kho có biến `AWS_DEPLOY_ENABLED=true`. Các biến khác (Settings → Secrets and variables → Actions → Variables): `AWS_REGION`, `AWS_STAGING_STATIC_BUCKET`, `STAGING_DOMAIN`. Riêng `AWS_STAGING_DEPLOY_ROLE_ARN` (đầu ra `deploy_role_arn` của `envs/staging`) đặt ở tab **Secrets**: ARN mang mã tài khoản, đặt ở biến thì hiện trong log của kho công khai. Không có khoá AWS nào trong GitHub: vai trò nhận qua OIDC.

Mỗi lần triển khai là một gói ở `s3://<bucket static>/releases/<mã commit>/` (`release.tgz`, `release.sha256`, `deploy.sh`) cộng ảnh `tms-app:<mã commit>` và `tms-postgres:18-3.6-<mã băm infra/postgres>`.

## Kiểm tra không cần AWS

```bash
bash infra/tests/terraform-check.sh   # fmt, validate, terraform test với nhà cung cấp giả
```

`terraform plan` và `apply` cần tài khoản thật, chỉ chủ dự án chạy.
