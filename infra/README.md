# infra/

Hạ tầng mức A (ADR-10, tab 8 `docs/08-ha-tang-van-hanh.md`). Việc dựng lần đầu trên AWS là của chủ dự án; agent không `apply`.

## Bố cục

| Đường dẫn | Nội dung |
| --- | --- |
| `terraform/global/` | Dùng chung hai môi trường: hosted zone, kho ECR `tms-app` và `tms-postgres`, nhà cung cấp OIDC của GitHub, ngân sách cảnh báo chi phí |
| `terraform/modules/tms-env/` | Mọi tài nguyên của một môi trường |
| `terraform/envs/staging/`, `terraform/envs/prod/` | Mỗi môi trường một state, cùng gọi module `tms-env` |
| `compose.yaml`, `Caddyfile`, `.env.server.example` | Bốn container trên máy chủ |
| `postgres/` | Ảnh `tms-postgres` (PostGIS + pgBackRest, cấu hình sao lưu); `initdb/` tạo ba vai trò cơ sở dữ liệu, dùng chung cho máy chủ và máy lập trình |
| `bootstrap.sh`, `cloudwatch-agent.json` | Dựng máy EC2 mới: Docker, Compose, CloudWatch agent |
| `compose.local.yaml` | Môi trường máy lập trình |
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

## Kiểm tra không cần AWS

```bash
bash infra/tests/terraform-check.sh   # fmt, validate, terraform test với nhà cung cấp giả
```

`terraform plan` và `apply` cần tài khoản thật, chỉ chủ dự án chạy.
