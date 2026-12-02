# Dựng hạ tầng AWS lần đầu

Việc của **chủ dự án**, làm theo thứ tự. Quy định ở `docs/08-ha-tang-van-hanh.md`; bố cục `infra/` ở `infra/README.md`.

Chưa mã nào trong `infra/` được `plan` hay `apply` với tài khoản thật, và `main.yml`, `deploy-prod.yml` chưa chạy lần nào. Lần dựng đầu là lần kiểm đầu tiên: đọc kỹ kết quả `plan` trước khi `apply`.

## 0. Chuẩn bị

1. **Merge các PR của P03** vào `master`, theo thứ tự số (từ #25). Trước đó `master` chưa có `infra/terraform`, `bootstrap.sh` và `main.yml`. Merge lúc này chưa triển khai gì, vì chưa đặt `AWS_DEPLOY_ENABLED`.
2. **Quyết cách xử lý Trivy của ảnh `tms-postgres`.** Bản quét xem trước ngày 2026-12-02 thấy 95 lỗ hổng High/Critical ở gói Debian (phần lớn chưa có bản vá) và 26 ở `gosu`; `tms-app` sạch. Chưa xử lý thì lần triển khai đầu (bước 7) đỏ. Các lựa chọn ở `docs/plan/P03-ha-tang-aws-cicd.md` § Điểm chặn.
3. Tài khoản AWS đứng tên khách, bật MFA cho tài khoản gốc, **không** tạo access key cho tài khoản gốc. Tạo một danh tính quản trị riêng có MFA (IAM Identity Center, hoặc IAM user) để chạy Terraform.
4. Tên miền (chốt ở M1) và email người vận hành nhận cảnh báo.
5. Máy chạy lệnh có `git`, Terraform 1.17, AWS CLI v2 và `bash` (trên Windows dùng Git Bash). Đăng nhập bằng danh tính ở mục 3 (`aws configure sso` hoặc `aws configure`), kiểm bằng `aws sts get-caller-identity`. Clone kho, đứng ở **gốc kho**, rồi:

```bash
export AWS_REGION=ap-southeast-1
```

6. Kho GitHub là **công khai**: không ghi mã tài khoản, ARN hay mật khẩu vào mã, biến (Variables), PR hoặc issue.
7. S3 → **Block Public Access settings for this account**: nếu đang chặn chính sách công khai ở mức tài khoản thì `apply` môi trường sẽ lỗi ở chính sách bucket `static`. Tab 8 cần riêng đường `basemap/` công khai; chỉ nới nếu bạn chấp nhận, và từng bucket vẫn có chặn riêng.

## 1. Bucket state của Terraform

Tạo bằng tay (thay `<bucket state>` bằng tên riêng, duy nhất toàn cầu):

```bash
aws s3api create-bucket --bucket <bucket state> --region ap-southeast-1 \
  --create-bucket-configuration LocationConstraint=ap-southeast-1
aws s3api put-bucket-versioning --bucket <bucket state> --versioning-configuration Status=Enabled
aws s3api put-public-access-block --bucket <bucket state> \
  --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
```

Bucket mới được S3 mã hoá sẵn (SSE-S3).

## 2. `global`: hosted zone, ECR, OIDC, ngân sách

Chép `terraform.tfvars.example` thành `terraform.tfvars` trong `infra/terraform/global` rồi điền, sau đó:

```bash
terraform -chdir=infra/terraform/global init -backend-config="bucket=<bucket state>" -backend-config="region=ap-southeast-1"
terraform -chdir=infra/terraform/global plan
terraform -chdir=infra/terraform/global apply
terraform -chdir=infra/terraform/global output
```

Chuyển DNS sang `name_servers`. **Cẩn thận, tuỳ `domain_name`:**

- Là **miền con** (ví dụ `tms.example.vn`): thêm bản ghi `NS` tên `tms`, giá trị là `name_servers`, trong DNS của `example.vn`. **Không** đổi name server ở nơi đăng ký: làm vậy chuyển cả miền của khách, mất email và website đang có.
- Là **miền gốc**: nếu miền đang có bản ghi (email, website), chép chúng sang hosted zone mới trước, rồi mới đổi name server ở nơi đăng ký.

Chép `zone_id`, `ecr_registry`, `ecr_app_arn`, `ecr_postgres_arn`, `oidc_provider_arn` để điền cho bước 3.

Nếu tài khoản đã có sẵn nhà cung cấp OIDC `token.actions.githubusercontent.com`, `import` nó vào state thay vì tạo mới.

## 3. `staging`

Điền `infra/terraform/envs/staging/terraform.tfvars` theo mẫu (`domain_name` là `staging.<miền>`), rồi:

```bash
terraform -chdir=infra/terraform/envs/staging init -backend-config="bucket=<bucket state>" -backend-config="region=ap-southeast-1"
terraform -chdir=infra/terraform/envs/staging plan
terraform -chdir=infra/terraform/envs/staging apply
terraform -chdir=infra/terraform/envs/staging output
```

Sau `apply`: mở thư "AWS Notification - Subscription Confirmation" và bấm **Confirm subscription**. Chưa bấm thì không cảnh báo nào tới.

**`staging` tự tắt ngoài 7:00–19:00 ngày làm việc.** Làm bước 5 và bước 7 trong khung đó, hoặc bật máy bằng tay (EC2 → Start instance); ngoài khung, Session Manager và URL không vào được.

## 4. Mật khẩu trong SSM

Terraform đã đặt các tham số cấu hình `/tms/staging/config/*`. Năm mật khẩu do bạn đặt, nên state không bao giờ chứa chúng. Lệnh dưới sinh ngẫu nhiên và không in ra (`MSYS_NO_PATHCONV=1` để Git Bash không đổi tên tham số thành đường dẫn Windows):

```bash
for name in db/postgres-password db/owner-password db/app-password db/readonly-password redis/password; do
  MSYS_NO_PATHCONV=1 aws ssm put-parameter --region ap-southeast-1 --type SecureString \
    --name "/tms/staging/$name" --value "$(openssl rand -hex 24)" >/dev/null && echo "đã đặt $name"
done
```

Không thêm `--overwrite`: cơ sở dữ liệu giữ mật khẩu từ lần khởi tạo đầu, đổi tham số sau đó làm ứng dụng không đăng nhập được.

## 5. Dựng máy (`bootstrap.sh`)

EC2 → máy `tms-staging` → **Connect → Session Manager**. Thay `<mã commit>` bằng commit trên `master` bạn đã đọc và tin (đủ 40 ký tự):

```bash
sudo -i
```

```bash
sha=<mã commit>
mkdir -p /tmp/bootstrap && cd /tmp/bootstrap
for file in bootstrap.sh cloudwatch-agent.json compose.yaml; do
  curl -fsSLO "https://raw.githubusercontent.com/anhduc3820/an-logistics/$sha/infra/$file"
done
TMS_ENV=staging bash bootstrap.sh
```

Kiểm: `docker compose version` và `systemctl is-active docker amazon-cloudwatch-agent`.

## 6. DNS và GitHub

Kiểm miền đã trỏ về máy: lệnh dưới phải ra đúng đầu ra `elastic_ip` của `envs/staging`. Chưa đúng thì chờ, vì Caddy chỉ xin được chứng chỉ khi miền đã phân giải và lần triển khai đầu sẽ đỏ ở bước kiểm tra nhanh.

```bash
nslookup <miền staging>
```

**Settings → Secrets and variables → Actions**:

| Loại | Tên | Giá trị |
| --- | --- | --- |
| Secret | `AWS_STAGING_DEPLOY_ROLE_ARN` | đầu ra `deploy_role_arn` của `envs/staging` |
| Variable | `AWS_REGION` | `ap-southeast-1` |
| Variable | `AWS_STAGING_STATIC_BUCKET` | đầu ra `buckets.static` của `envs/staging` |
| Variable | `STAGING_DOMAIN` | miền của `staging` |
| Variable | `AWS_DEPLOY_ENABLED` | `true`, đặt sau cùng, khi đã xử lý xong mục 0.2 |

## 7. Triển khai `staging` lần đầu

1. Merge một PR nhỏ vào `master` (`main.yml` chỉ chạy khi có push).
2. **Job đỏ ở bước Trivy:** nâng phiên bản trước; chỉ khi chưa có bản vá mới thêm một dòng vào `.trivyignore` kèm ngày hết hạn và lý do (tab 7).
3. **Job đỏ ở bước nhận vai trò AWS:** CloudTrail → Event history → `AssumeRoleWithWebIdentity`, xem `userName` (chính là claim `sub`). Phải là `repo:<chủ>@<id>/<kho>@<id>:ref:refs/heads/master`. Khác thì sửa `default` của biến `github_oidc_repository` trong `infra/terraform/modules/tms-env/variables.tf`, **`apply` lại** `envs/staging` (và `prod` nếu đã dựng), rồi chạy lại job.
4. Job xanh: mở `https://<miền staging>/actuator/health`, trang quản trị và `/driver/`.
5. Trên máy (Session Manager), chạy bản sao lưu đầy đủ đầu tiên (hẹn giờ chỉ chạy Chủ nhật):

```bash
sudo -i
```

```bash
bash /opt/tms/bin/backup.sh full
```

Trước P04, API còn bị chặn nên kiểm nhanh chỉ gồm health; không đăng nhập được là đúng.

## 8. Khôi phục thử

Chạy `ops/restore-check` cho `staging` (tốn tiền, xem `ops/restore-check/README.md`), rồi ghi một dòng vào bảng cuối `docs/runbooks/restore.md`. Đây là một tiêu chí ra phase P03.

## 9. `production` (khi sẵn sàng)

1. Lặp bước 3–5 với `envs/prod` và `prod`: `domain_name` là miền chính; `staging_static_bucket` là bucket `static` của `staging`; tên tham số mật khẩu là `/tms/prod/…`; `TMS_ENV=prod`. `prod` chạy cả ngày.
2. `prod` gửi **hai** thư xác nhận SNS: kênh ở `ap-southeast-1` và kênh ở `us-east-1` (cảnh báo health check). Bấm cả hai.
3. Từ lúc `apply` tới lần triển khai đầu, `tms-prod-sev1-health-check` và `tms-prod-sev1-wal-archive` ở trạng thái báo động vì chưa có gì chạy; việc này đúng như thiết kế.
4. Kiểm `nslookup <miền chính>` ra `elastic_ip` của `prod`.
5. Cấu hình môi trường `production`, ruleset tag, secret và biến theo `docs/runbooks/deploy.md`, rồi triển khai bằng tag.
6. Sau lần triển khai đầu, trên máy `prod`: `sudo -i` rồi `bash /opt/tms/bin/backup.sh full`.

## Cần theo dõi sau khi dựng

- Bộ nhớ trên `staging` (`t4g.small`, Đ-33): xem cảnh báo bộ nhớ và `docker stats` trong tuần đầu.
- Chỉ tuổi WAL được cảnh báo; bản full hoặc differential **thất bại** chưa có cảnh báo. Xem định kỳ trên máy (sau `sudo -i`):

```bash
systemctl list-units --failed
```

```bash
docker compose --project-directory /opt/tms -f /opt/tms/compose.yaml --env-file /opt/tms/.env exec -T -u postgres db pgbackrest --stanza=tms info
```

  Luôn giữ `-u postgres`: chạy `pgbackrest` bằng root để lại file khoá làm hỏng việc đẩy WAL.
- Chi phí: Budgets báo ở 80% và 100% của `monthly_budget_usd`.
