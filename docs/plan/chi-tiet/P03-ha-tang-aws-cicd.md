# P03 · Hạ tầng AWS, triển khai, sao lưu, giám sát – plan chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Viết đủ và đúng mọi tệp hạ tầng của P03 (Terraform mức A cho `staging` và `prod`, Compose, Caddy, ảnh PostgreSQL + pgBackRest, ảnh ứng dụng, workflow triển khai `staging` và `production`, sao lưu, khôi phục thử, cảnh báo) để chủ dự án chỉ còn phải `terraform apply`, đặt khoá bí mật vào SSM và cấu hình GitHub. Vì máy dev chưa có Docker, Terraform, AWS CLI, mọi phần kiểm tra được máy của CI chạy trên mỗi PR.

**Architecture:** Ba thư mục gốc Terraform dùng chung một module: `infra/terraform/global/` (thứ dùng chung hai môi trường: hosted zone, hai kho ECR, nhà cung cấp OIDC của GitHub), `envs/staging/` và `envs/prod/` (mỗi nơi một state, cùng gọi `modules/tms-env/`). Trên máy EC2, `/opt/tms/` có `compose.yaml`, `Caddyfile`, `web/`, `bin/` và `.env` sinh từ SSM mỗi lần triển khai. Một lần triển khai là một **gói phát hành** (`release.tgz`: file tĩnh hai SPA, `compose.yaml`, `Caddyfile`, script) đặt ở S3 theo mã commit, cộng một ảnh ECR cùng mã commit; `production` dùng lại đúng hai thứ đó, không build lại.

**Tech Stack:** Terraform (nhà cung cấp `hashicorp/aws` 6.x, state trên S3 với khoá file `use_lockfile`), `terraform test` với `mock_provider`, Docker Compose, Caddy 2, PostgreSQL 18 + PostGIS 3.6 + pgBackRest, Amazon Corretto 25 AL2023, GitHub Actions (OIDC), systemd timer, CloudWatch agent, Micrometer CloudWatch. Phiên bản cụ thể của từng công cụ và action **ghim ở bước cài**, tra trên trang phát hành, chọn bản đã phát hành ≥ 7 ngày (khớp `cooldown` của Dependabot); ghim action theo mã commit như `pr.yml`, ảnh Docker theo digest.

## Global Constraints

- **Agent không** `terraform apply`, không tạo tài nguyên tốn tiền, không đặt giá trị vào SSM Parameter Store (trừ tham số cấu hình **không bí mật** do Terraform ghi), không cấu hình tài khoản AWS hay GitHub. Việc đó là của chủ dự án, ghi thành từng bước trong `docs/runbooks/aws-first-apply.md`. Không chạy `terraform plan` cần thông tin AWS thật.
- Không có khoá, mật khẩu, mã tài khoản AWS trong repo. Mã tài khoản, tên miền, địa chỉ email, tên bucket nhập qua biến Terraform (`*.tfvars` không commit; có `*.tfvars.example`) hoặc biến của GitHub (`vars`; riêng ARN vai trò triển khai là `secrets` vì mang mã tài khoản và log của kho công khai). gitleaks vẫn chạy.
- Mọi tên theo tab 8: tham số `/tms/{env}/…`, `env` ∈ {`staging`, `prod`} (khớp `tms.env` ở `application.yaml` và khoá Redis `tms:{env}:…`); môi trường GitHub để duyệt tay tên `production`.
- Terraform không tạo giá trị bí mật nên state không chứa bí mật. Chính sách IAM viết bằng `jsonencode` (không dùng `data.aws_iam_policy_document`) để `terraform test` đọc được ở bước `plan` với nhà cung cấp giả.
- Action GitHub ghim theo mã commit (ghi tag ở comment); công cụ tải trong CI ghim phiên bản và kiểm checksum; ảnh Docker dùng trong CI ghim digest.
- Không đưa thư viện Java mới nào vào ngoài `micrometer-registry-cloudwatch2` + `software.amazon.awssdk:cloudwatch` (BOM `awssdk` đã có trong `pom.xml`); lý do ghi trong PR của T06b.
- Không đổi quyết định nào của ADR-10, ADR-11, ADR-20. Chỗ nào lệch chữ trong tab 8 thì nằm ở mục "Lệch so với đặc tả" và chờ chủ dự án duyệt.
- Máy dev: chỉ chạy được `./mvnw verify -DskipITs` (T06b), `git diff --check` và đọc lại bằng mắt; mọi kiểm tra khác do CI của PR chạy. Plan ghi rõ ở bảng "Kiểm ở đâu".
- PR dưới ~400 dòng, không tính `.terraform.lock.hcl`, file plan này và `api/openapi.yaml`.

---

**Duyệt:** chủ dự án duyệt plan này và các mục "Lệch so với đặc tả" theo phương án đề xuất ngày 2026-12-02 (làm lần lượt cả phase, được push và mở PR, không merge).

---

## Căn cứ

| Nội dung | Nguồn |
| --- | --- |
| Ba môi trường; `staging` t4g.small tắt/bật 7:00–19:00 ngày làm việc; dùng chung một tài khoản, tách bằng tag `env`, bucket, IAM role, đường dẫn tham số | `docs/08-ha-tang-van-hanh.md:7-13` |
| Bảng tài nguyên AWS (VPC, SG 80/443, EC2, IMDSv2, EBS gp3 60 GB, EIP, IAM tối thiểu, 3 bucket, ECR 20 ảnh, SSM, Route 53 + health check 30 giây, CloudWatch 30 ngày, Budgets, DLM 01:00 giữ 14) | `docs/08-ha-tang-van-hanh.md:15-29` |
| `compose.yaml` rút gọn (caddy, app, db, redis; `JAVA_TOOL_OPTIONS`; tham số PostgreSQL; Redis không mở cổng) | `docs/08-ha-tang-van-hanh.md:31-62` |
| `Caddyfile` rút gọn; SPA chép vào `/opt/tms/web`; `no-cache` cho `index.html`, `sw.js`; cache 1 năm cho file có mã băm | `docs/08-ha-tang-van-hanh.md:64-81` |
| CI/CD: khi mở PR, khi merge `master`, triển khai chính thức (tag, duyệt tay, khung 22:00–05:00, snapshot EBS, không build lại), quay lại bản cũ | `docs/08-ha-tang-van-hanh.md:83-108` |
| Sao lưu: WAL ≤ 15 phút, full chủ nhật 02:00, differential, giữ 2 full, 14 ngày WAL, DLM, Redis không sao lưu, bốn bước dựng lại, khôi phục thử mỗi quý | `docs/08-ha-tang-van-hanh.md:110-131`; `docs/adr/ADR-11-sao-luu-pgbackrest.md:17-23,32-36` |
| Mười một cảnh báo, SNS email, Redis không làm `/actuator/health` DOWN | `docs/08-ha-tang-van-hanh.md:133-151` |
| Lộ trình A → B (đổi `DB_URL`), C (đổi `REDIS_URL`) | `docs/08-ha-tang-van-hanh.md:166-173`; `docs/adr/ADR-10-mot-ec2-docker-compose-terraform.md:40-42` |
| Mức A: bốn container, ba bucket, không mở cổng 22, Terraform, `bootstrap.sh`, staging cùng cấu trúc | `docs/adr/ADR-10-mot-ec2-docker-compose-terraform.md:17-27` |
| Redis: không mở cổng, `requirepass` từ SSM, `maxmemory 128mb`, không lưu đĩa; mất Redis không làm ứng dụng DOWN; cảnh báo > 5 phút | `docs/adr/ADR-20-redis-cache-va-kenh-tin.md:36-49` |
| Ghim `redis:8.12.0`, `compose.yaml` trên EC2 cùng bản với `compose.local.yaml` | `docs/dinh-chinh-dac-ta.md:1231` (Đ-30, mục Ảnh Redis); `infra/compose.local.yaml:24` |
| Ngân sách bộ nhớ t4g.medium | `docs/01-kien-truc.md:105-118` |
| Header bảo mật Caddy, CSP chặt; chỉ `/actuator/health` ra ngoài; khoá trong SSM; Trivy ảnh High trở lên là lỗi; Dependabot cho Docker | `docs/07-bao-mat.md:108-113` |
| Bucket `…-static`: PMTiles, CORS cho tên miền | `docs/06-tich-hop-ben-ngoai.md:58-59` |
| Ảnh tải lên bằng URL ký sẵn `PUT` thẳng lên S3 (kéo theo CORS và CSP cho bucket `…-proofs`) | `docs/05-ung-dung-tai-xe.md:44,127` |
| Số đo đã có: `tms.events.failed`, `tms.events.exhausted`, `tms.cache.errors` | `backend/src/main/java/vn/anlogistics/tms/shared/application/EventRepublisher.java:36-42`; `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/LoggingCacheErrorHandler.java:21-24` |
| Cấu hình đang có: profile `local`, health-only, log JSON, Redis timeout 500 ms | `backend/src/main/resources/application.yaml`, `application-local.yaml` |
| Ba vai trò cơ sở dữ liệu, `01-roles.sh` | `infra/local/db-init/01-roles.sh`; `docs/03-co-so-du-lieu.md` § Quyền cơ sở dữ liệu |
| Bố cục thư mục `infra/`, `ops/` | `docs/09-quy-chuan-phat-trien.md:21-22` |
| `master` là nhánh chính; `pr.yml`, Dependabot hiện có | `docs/dinh-chinh-dac-ta.md:1231` (Đ-30); `.github/workflows/pr.yml`; `.github/dependabot.yml` |
| Phase P03 (task, tiêu chí, điểm chặn) | `docs/plan/P03-ha-tang-aws-cicd.md` |

## Tài liệu im lặng, plan tự đề xuất (duyệt cùng)

1. **Cách chuyển file tĩnh lên máy** (tab 8 chỉ nói "SSM Run Command chép file tĩnh"): Run Command không tải file lên được, nên workflow đẩy `release.tgz` lên bucket `…-static` của môi trường, tiền tố `releases/<mã commit>/` (riêng tư; chỉ `basemap/` đọc công khai), rồi lệnh SSM bảo máy `aws s3 cp` về và chạy `deploy.sh` trong gói. `production` lấy gói từ bucket `staging` (vai trò OIDC của `production` được đọc đúng tiền tố đó) và chép sang bucket của mình, không build lại.
2. **`.env` trên máy**: tham số bí mật (`SecureString`) đọc từ `/tms/{env}/…`; tham số cấu hình không bí mật (tên bucket, tên miền, kích thước bộ nhớ) do Terraform ghi vào `/tms/{env}/config/…` kiểu `String`. `render-env.sh` ghép hai nhóm, không có tham số bắt buộc thì dừng. `DB_URL` đọc từ `/tms/{env}/config/db-url` (Terraform đặt giá trị đầu rồi `ignore_changes`, để lên mức B chỉ sửa tham số, tab 8); `REDIS_URL` ghép từ mật khẩu Redis, trừ khi có tham số `SecureString` `/tms/{env}/redis/url` (mức C).
3. **Tham số bí mật bắt buộc ở P03** (chủ dự án đặt bằng `aws ssm put-parameter --type SecureString`): `db/postgres-password`, `db/owner-password`, `db/app-password`, `db/readonly-password`, `redis/password`. Khoá VAPID (P09), khoá bản đồ, khoá thiết bị (P12/P14) tùy chọn, thêm sau.
4. **Gói phát hành**: `release.tgz` gồm `web/admin/`, `web/driver/`, `compose.yaml`, `Caddyfile`, `bin/*.sh`, `VERSION`. Caddy phục vụ `driver` bằng `handle_path /driver/*` (cắt tiền tố rồi `try_files {path} /index.html`), vì bản rút gọn ở tab 8 sẽ tìm file ở `/srv/driver/driver/…`.
5. **Caddy cho health check ngoài**: thêm `handle /actuator/health` chuyển vào ứng dụng (Route 53 gọi từ ngoài) và `handle /actuator/*` trả 404; nếu không, đường dẫn này rơi vào nhánh SPA cuối và trả `index.html` 200, tức là health check luôn xanh giả.
6. **IMDSv2 `http_put_response_hop_limit = 2`**: container (ứng dụng gọi S3/CloudWatch, pgBackRest ghi S3) không với tới IMDS khi giới hạn là 1.
7. **Backups**: IAM role của máy được `s3:DeleteObject` trên bucket backups vì pgBackRest cần xoá bản hết hạn; "người dùng IAM thường không có quyền xoá" thực hiện bằng bucket policy `Deny` xoá cho `aws:PrincipalType = User`; phiên bản cũ hết hạn sau 30 ngày (lấy theo bucket `proofs`).
8. **Cảnh báo `staging`**: máy tắt ban đêm nên không có health check và cảnh báo mất dữ liệu cho `staging` (biến `alarms_enabled = false`); `production` đủ 11 cảnh báo nếu số đo đã tồn tại (bảng ở T06a).
9. **Mức độ**: Nghiêm trọng / Cao / Thường đặt thành tiền tố tên cảnh báo `tms-{env}-sev1|sev2|sev3-…`.
10. **Trước khi chủ dự án đặt biến `AWS_DEPLOY_ENABLED=true`** trong GitHub, `main.yml` bỏ qua mọi bước triển khai (job `if:`), để merge vào `master` vẫn xanh khi AWS chưa dựng.
11. **Bước kiểm sau triển khai** ở P03 chỉ có `/actuator/health` (qua HTTPS bên ngoài và qua máy). Đăng nhập tài khoản kiểm thử, màn hình điều phối, sự kiện tài xế giả, tham số `sos.hotline` (Đ-19) cần P04+ nên `smoke.sh` có chỗ cắm và ghi vào "Điểm chặn" của P04, P07 (không làm ở đây).

## Lệch so với đặc tả

Chờ chủ dự án duyệt; sau khi duyệt, ghi vào **Đ-33** (hoặc ADR) trong PR của task nêu ở cột cuối. Docs im lặng hay mâu thuẫn thì **không** tự chọn: các dòng dưới đây có sẵn phương án đề xuất để duyệt.

| # | Chỗ | Làm khác thế nào, vì sao | Cần chốt | Task |
| --- | --- | --- | --- | --- |
| 1 | Phase file T06 ghi cảnh báo "bộ nhớ > 85%"; tab 8 ghi "> 90% trong 10 phút" (85% là ngưỡng **xem lại** ADR-10, không phải cảnh báo) | Theo tab 8: 90% trong 10 phút. Sửa file phase ở PR cuối | Không (tab 8 thắng) | T06a |
| 2 | Tab 8 § Tài nguyên: "một repository `tms-app`"; `compose.yaml` cùng tab dùng `${ECR}/tms-postgres:18-3.6` | Hai repository: `tms-app` (giữ 20 ảnh, tag bất biến = mã commit) và `tms-postgres` (giữ 10 ảnh, xem #14). Sửa chữ ở tab 8 | Có: chấp nhận hai repository | T01a |
| 3 | Tab 8 § Quy trình CI: "CloudWatch agent đẩy log lên CloudWatch Logs" | Log container đi bằng **log driver `awslogs` của Docker** (chế độ `non-blocking`), mỗi dịch vụ một log group riêng (`/tms/{env}/app`, `caddy`, `db`, `redis`; 30 ngày). CloudWatch agent chỉ đẩy số đo máy (bộ nhớ, đĩa). Lý do: agent đọc log container chỉ qua `json-file` (mọi container trộn một luồng, JSON lồng JSON, khó đặt bộ lọc số đo) hoặc `journald` (mới có từ 08/2026, bản trong kho AL2023 có thể cũ hơn). Phương án thay: journald + agent mới; làm được nếu chủ dự án muốn giữ đúng chữ của tab 8 | **Có** (đề xuất: `awslogs`) | T02a, T06a |
| 4 | Cấu trúc Terraform "module dùng chung cho staging và production" | Thêm gốc thứ ba `global/` cho thứ dùng chung hai môi trường (hosted zone, hai ECR, nhà cung cấp OIDC), vì bản triển khai `production` dùng đúng ảnh `staging` đã chạy. Không đổi nội dung tab 8 | Không | T01a |
| 5 | Tab 8: pgBackRest giữ 2 bản full **và** 14 ngày WAL | pgBackRest giữ WAL theo số bản full (`repo1-retention-archive-type=full`, `repo1-retention-archive=2`) chứ không theo ngày: với full hằng tuần, cửa sổ khôi phục theo thời điểm là 7–14 ngày, không phải chính xác 14. Giữ 2 full theo ADR-11. Muốn ≥ 14 ngày đảm bảo thì giữ 3 full (đổi một số) | Đã duyệt: giữ 2 full, chấp nhận 7–14 ngày. Trái chữ "giữ 14 ngày" của ADR-11 nên T02b viết **ADR-26** (`docs/adr/ADR-26-giu-wal-theo-ban-full-va-snapshot-truoc-trien-khai.md`) và đánh dấu ADR-11 | T02b |
| 6 | Tab 8: `staging` chạy t4g.small (2 GB), "cùng cấu trúc" với production, nhưng tham số PostgreSQL và Java ở tab 8 tính cho t4g.medium (`shared_buffers=1GB` + `-Xmx768m` + OS vượt 2 GB) | Bộ nhớ đi qua biến (`PG_SHARED_BUFFERS`, `JAVA_XMX`, `REDIS_MAXMEMORY`); mặc định đúng tab 8, `staging` đặt `256MB`, `512m`, `64mb` và `bootstrap.sh` thêm 2 GB swap. Vẫn có thể thiếu bộ nhớ khi chạy Flyway + kiểm thử tải; khi đó nâng `staging` lên t4g.medium trong lúc demo (≈ +9 USD/tháng ở 12 giờ/ngày × 22 ngày) | Có (đề xuất: giữ t4g.small, đo ở lần apply đầu) | T01b, T02a |
| 7 | Tab 8: Route 53 health check; cảnh báo "2 lần liên tiếp" | Chỉ số `HealthCheckStatus` của Route 53 **chỉ có ở us-east-1**: Terraform thêm nhà cung cấp `aws.use1`, một chủ đề SNS thứ hai ở đó (hai email xác nhận). Chỉ tạo cho `prod` | Không | T06a |
| 8 | Tab 8 § Sao lưu: DLM "01:00 hằng ngày và trước mỗi lần triển khai" | DLM chạy theo giờ UTC: 01:00 giờ Việt Nam = `18:00` UTC. Snapshot trước triển khai do `deploy-prod.yml` tạo, gắn tag `Snapshot=pre-deploy`, và chính workflow xoá bản cũ (giữ 14), vì DLM không quản được snapshot nó không tạo | Không | T01c |
| 9 | Phase file: "Số đo … việc dọn dữ liệu không chạy (P17)" | P03 dựng đường ống và cảnh báo cho số đo **đã có** (`tms.events.failed`, `tms.cache.errors`); ba cảnh báo còn lại (nguồn vị trí, `REJECTED`, dọn dữ liệu) thêm bằng biến `extra_alarms` ở phase có số đo (P07, P12/P14, P17), vì tạo trước sẽ báo giả khi chưa có số liệu | Không | T06a |
| 10 | Trạng thái P03 | Ba tiêu chí ra phase cần tài khoản AWS của khách nên agent không đóng được; đề xuất đặt `CHẶN (chờ chủ dự án: apply staging, SSM, GitHub)` khi mã xong, `XONG` khi chủ dự án xác nhận | Có | T07 |
| 11 | Tab 8 § Dựng lại, bước 2: `bootstrap.sh` "kéo ảnh từ ECR" | `bootstrap.sh` chỉ cấu hình `amazon-ecr-credential-helper` và kéo ảnh không đổi theo bản (`tms-postgres`, `redis`, `caddy`); ảnh `tms-app` do lần `deploy.sh` đầu kéo, vì cần biết tag | Không (chi tiết) | T02b |
| 12 | Tab 7: CSP "chặt"; antd 6 (CSS-in-JS) chèn thẻ `<style>` | `script-src 'self'` không `unsafe-inline`; riêng `style-src` giữ `'unsafe-inline'` tới khi P06 chuyển sang nonce hoặc CSS tách; ghi vào "Điểm chặn" của P06. CSP cũng phải có nguồn bucket `…-proofs` (tải ảnh bằng URL ký sẵn, tab 5) trong khi tab 7 mới ghi bucket bản đồ; T07 sửa tab 7 cho cả hai | Có (chấp nhận tạm) | T02a |
| 13 | Tab 8 `compose.yaml`: `pgdata:/var/lib/postgresql/data` | Ảnh PostgreSQL 18 lưu dữ liệu ở `/var/lib/postgresql/18/docker`: gắn `pgdata:/var/lib/postgresql` (như `compose.local.yaml`), nếu không dữ liệu nằm trong volume ẩn danh. Sửa tab 8 | Không (lỗi của bản rút gọn) | T02a |
| 14 | Tab 8: ảnh `tms-postgres:18-3.6` | Tag là `18-3.6-<mã băm thư mục infra/postgres>`, bất biến, ghi vào gói phát hành. Build lại tag cố định ở mỗi lần merge sẽ làm `compose pull` thay container cơ sở dữ liệu dù không đổi gì. Giữ 10 ảnh để `production` đi chậm vẫn còn ảnh | Không (chi tiết) | T01a, T03b |

## Kiểm ở đâu

Cột "máy" = máy dev hiện tại (không Docker/Terraform/AWS CLI); "CI" = job của PR trong `pr.yml`; "chủ dự án" = chỉ làm được với tài khoản AWS và GitHub thật.

| Việc kiểm | Máy | CI (PR) | Chủ dự án (sau `apply`) |
| --- | --- | --- | --- |
| `terraform fmt -check`, `init -backend=false`, `validate` cho `global`, `staging`, `prod` | – | `terraform` job | – |
| Thuộc tính tài nguyên (SG chỉ 80/443, IMDSv2, EBS, S3, vòng đời, DLM, scheduler, OIDC, alarm) | – | `terraform test` (nhà cung cấp giả) | `terraform plan`/`apply` cho thấy đúng |
| `terraform plan` sạch, `apply` | – | – | **Có** |
| `.terraform.lock.hcl` khớp | – | CI so với bản commit | – |
| Hadolint, `docker build` hai Dockerfile ARM64, `curl` có trong ảnh app | – | `containers` job | – |
| `docker compose config` với `.env` mẫu | – | `containers` job | – |
| Caddy: `caddy validate`, header, cache, `/actuator/*`, SPA fallback, mặt nạ log | – | `containers` job (`caddy.test.sh`) | Mở bằng trình duyệt qua HTTPS |
| pgBackRest cấu hình đọc được (`pgbackrest version`, `--config` hợp lệ) trong ảnh | – | `containers` job | Sao lưu thật, `pgbackrest check` |
| Shellcheck; test shell (`deploy-window`, `render-env`, `wal-age`, `restore-check --dry-run`) | – | `scripts` job | – |
| `actionlint` cho workflow | – | `scripts` job | – |
| Mã Java (bộ lọc số đo, cấu hình `aws`) | `./mvnw verify -DskipITs` | `./mvnw -B verify` | – |
| Workflow triển khai chạy thật, `/actuator/health` UP qua HTTPS | – | – | **Có** |
| Cảnh báo bắn email thật | – | – | **Có** (thử tay) |
| Khôi phục thử và đo thời gian (RTO ≤ 4 giờ) | – | `restore-check --dry-run` | **Có** |

## Cách chia nhánh

Mỗi task mới tách từ `master` nếu PR trước đã merge, chưa thì tách từ nhánh trước (merge theo thứ tự, như P01/P02). Trong mỗi PR có **hai commit**: commit đầu chỉ có kiểm thử (CI đỏ, thấy được trong lịch sử PR), commit sau là mã (CI xanh). Trước mỗi commit: subagent `spec-reviewer` và skill `tms-done-check`. Mô tả PR theo `.github/pull_request_template.md`. Agent push và mở PR chỉ sau khi chủ dự án duyệt plan; không merge.

| Task | Nhánh | Nội dung | Quy mô dự kiến |
| --- | --- | --- | --- |
| T00 | `chore/P03-plan` | Plan này; sửa `docs/plan/README.md` (P02 đã merge, P03 ĐANG LÀM) | tài liệu |
| T01a | `chore/P03-terraform-global` | `global/`, job `terraform` trong `pr.yml`, `.gitattributes`, README infra | ~300 |
| T01b | `chore/P03-terraform-env-core` | module `tms-env`: mạng, EC2, IAM, EIP, Route 53, scheduler; hai gốc `staging`, `prod` | ~380 |
| T01c | `chore/P03-terraform-env-data` | S3 ×3, DLM, Budgets, log group, SNS; vai trò `restore-check` | ~350 |
| T02a | `chore/P03-compose-caddy` | `compose.yaml`, `Caddyfile`, `caddy.test.sh`, job `containers` | ~380 |
| T02b | `chore/P03-postgres-image` | `infra/postgres/` (Dockerfile, pgBackRest, initdb), `bootstrap.sh`, CloudWatch agent | ~330 |
| T03a | `chore/P03-backend-image` | `backend/Dockerfile`, `application-aws.yaml`, Dependabot `docker`, `AwsProfileConfigTest` | ~200 |
| T03b | `chore/P03-deploy-staging` | `main.yml`, `deploy.sh`, `render-env.sh`, `smoke.sh`, vai trò OIDC, `actionlint` | ~400 |
| T04 | `chore/P03-deploy-prod` | `deploy-prod.yml`, `deploy-window.sh` + test, runbook triển khai | ~300 |
| T05 | `chore/P03-backup-restore` | hẹn giờ sao lưu, số đo tuổi WAL, `restore.md`, `ops/restore-check` | ~380 |
| T06a | `chore/P03-alarms` | cảnh báo và bộ lọc số đo bằng Terraform, cấu hình CloudWatch agent | ~350 |
| T06b | `feat/P03-micrometer-cloudwatch` | `micrometer-registry-cloudwatch2`, bộ lọc `tms.*`, cấu hình | ~150 |
| T07 | `chore/P03-exit` | `aws-first-apply.md`, Đ-33, sửa tab 8 và file phase, trạng thái P03 | tài liệu |

Lệnh trên máy (PowerShell), cho các bước Java:

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\scoop\apps\corretto25-jdk\current"; cd D:\code\an-logistics\.claude\worktrees\p03-ha-tang-eb1dba\backend; .\mvnw.cmd -B verify -DskipITs
```

Lệnh trong CI cho Terraform (đặt trong job, mỗi gốc một lần; `$ROOT` ∈ `global`, `envs/staging`, `envs/prod`):

```bash
terraform -chdir=infra/terraform/$ROOT fmt -check -recursive
terraform -chdir=infra/terraform/$ROOT init -backend=false -input=false
terraform -chdir=infra/terraform/$ROOT validate
terraform -chdir=infra/terraform/modules/tms-env init -backend=false -input=false && terraform -chdir=infra/terraform/modules/tms-env test
```

---

### Task P03-T00: Plan và sửa bảng trạng thái

**Files:**
- Create: `docs/plan/chi-tiet/P03-ha-tang-aws-cicd.md` (file này)
- Modify: `docs/plan/README.md` (dòng P02: "XONG (2026-12-02; PR #16…#24 đã merge vào `master`, mã `34f8312`; CI PR #24 xanh: 278 kiểm thử đơn vị, 104 kiểm thử tích hợp)"; dòng P03: `ĐANG LÀM (P03-T00)`)

- [ ] **Step 1:** Đổi tên nhánh worktree: `git branch -m claude/p03-ha-tang-eb1dba chore/P03-plan`.
- [ ] **Step 2:** Sửa hai dòng README. Kiểm `git diff --check`.
- [ ] **Step 3:** Commit `docs(plan): P03-T00 plan chi tiết hạ tầng, cập nhật trạng thái P02 đã merge` kèm dòng `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`. Push/mở PR **chỉ khi chủ dự án duyệt**; mô tả PR kết thúc bằng `🤖 Generated with [Claude Code](https://claude.com/claude-code)`.

---

### Task P03-T01a: Terraform `global/`, khung kiểm Terraform trong CI

**Files:**
- Create: `infra/terraform/global/{main.tf,variables.tf,outputs.tf,versions.tf,backend.tf,ecr.tf,oidc.tf,dns.tf,terraform.tfvars.example}`
- Create: `infra/terraform/global/tests/global.tftest.hcl`
- Create: `infra/README.md` (bố cục, cách dựng state, thứ tự `apply`, ai làm gì)
- Create: `infra/terraform/.gitignore` (`*.tfvars`, `.terraform/`, giữ `.terraform.lock.hcl`)
- Modify: `.gitattributes` (`*.sh text eol=lf`, `*.tf`, `*.tfvars*`, `*.hcl`, `Dockerfile*`, `Caddyfile` đều `eol=lf`), `.github/workflows/pr.yml` (job `terraform`)

**Interfaces – Produces:** đầu ra `ecr_registry`, `ecr_app_arn`, `ecr_postgres_arn`, `zone_id`, `name_servers`, `oidc_provider_arn`; biến `domain_name`, `region`. Biến `github_oidc_repository` nằm ở module `tms-env` (T01b), nơi có vai trò triển khai. PR này cũng mở Đ-33 và sửa dòng ECR của tab 8.

- [ ] **Step 1: Kiểm thử đỏ** `global.tftest.hcl` (`mock_provider "aws" {}`, `command = plan`, `variables { domain_name = "tms.example.vn" github_repository = "anhduc3820/an-logistics" }`):
  - `ecr_app_keeps_20_images`: `aws_ecr_lifecycle_policy.app.policy` giải mã JSON có `countNumber = 20`, `countType = "imageCountMoreThan"`.
  - `ecr_app_tags_are_immutable`: `image_tag_mutability = "IMMUTABLE"`; `scan_on_push = true`.
  - `ecr_postgres_keeps_10_images`, `image_tag_mutability = "IMMUTABLE"` (tag theo mã băm nội dung, Lệch #14).
  - `oidc_provider_targets_github`: `url = "https://token.actions.githubusercontent.com"`, `client_id_list = ["sts.amazonaws.com"]`.
  - `zone_matches_domain`: `aws_route53_zone.main.name = var.domain_name`.
  - `ecr_repos_encrypted`: `encryption_configuration` có `AES256`.
- [ ] **Step 2: Khung CI** (cùng commit): thêm vào `pr.yml` job `terraform` (`ubuntu-latest`, `timeout-minutes: 20`): checkout (ghim như hiện có), `hashicorp/setup-terraform` (ghim mã commit, bản Terraform ghim), rồi vòng lặp ba gốc chạy các lệnh trên; thêm bước "`.terraform.lock.hcl` khớp": `terraform providers lock -platform=linux_amd64 -platform=linux_arm64 -platform=darwin_arm64 -platform=windows_amd64`, sau đó `git status --porcelain -- '*.terraform.lock.hcl'` khác rỗng thì in file và lỗi (cùng kiểu bước `api/openapi.yaml`). Job lỗi ở commit này vì chưa có `main.tf`: đây là "đỏ".
- [ ] **Step 3: Viết mã** để xanh. Điểm cần đúng:
  - `versions.tf`: `required_version` ghim khoảng, `aws ~> 6.0`; `backend.tf`: `backend "s3" { use_lockfile = true }` với `bucket`, `key`, `region` truyền bằng `-backend-config` (README ghi lệnh), **không** có tên bucket thật trong repo.
  - ECR: `aws_ecr_repository.app` (`tms-app`) và `postgres` (`tms-postgres`), `aws_ecr_lifecycle_policy` bằng `jsonencode`.
  - `.terraform.lock.hcl` tạo bằng `terraform init` trên máy (hash `zh:` phủ mọi nền tảng); CI chạy `init -lockfile=readonly` qua `infra/tests/terraform-check.sh` (thay cho bước `providers lock` ở Step 2).
  - OIDC: `aws_iam_openid_connect_provider.github`; vai trò triển khai nằm ở `modules/tms-env` (T01b) vì cần ARN máy.
  - `aws_route53_zone.main`; đầu ra `name_servers` để chủ dự án trỏ tên miền.
  - README infra ghi: tạo bucket state **bằng tay** (versioning, mã hoá, chặn truy cập công khai) vì Terraform không tự dựng được thứ nó cần để chạy; tên bucket state nhập qua `-backend-config`.
- [ ] **Step 4:** Chạy `git diff --check`; không chạy được Terraform trên máy (ghi trong mô tả PR). Đẩy lên CI sau khi được duyệt, xem job xanh. Nếu `.terraform.lock.hcl` lệch: chép file CI in ra, commit.
- [ ] **Step 5:** `spec-reviewer`, `tms-done-check`, commit hai lần: `test(infra): P03-T01 kiểm thử ECR, OIDC, DNS toàn cục (ADR-10)` rồi `chore(infra): P03-T01 Terraform global (ADR-10)`.

---

### Task P03-T01b: Module `tms-env` – mạng, máy EC2, IAM, DNS, lịch tắt/bật

**Files:**
- Create: `infra/terraform/modules/tms-env/{versions.tf,variables.tf,outputs.tf,network.tf,compute.tf,iam.tf,dns.tf,scheduler.tf,github_oidc.tf}`
- Create: `infra/terraform/modules/tms-env/tests/core.tftest.hcl`
- Create: `infra/terraform/envs/staging/{main.tf,backend.tf,variables.tf,terraform.tfvars.example}`, `infra/terraform/envs/prod/…` (cùng bộ)
- Modify: `.github/workflows/pr.yml` (thêm `envs/staging`, `envs/prod`, chạy `terraform test` trong module), `docs/runbooks/` (chưa; ở T07)

**Interfaces – Consumes:** đầu ra `global` (`zone_id`, `ecr_*_url`, `oidc_provider_arn`) qua `terraform_remote_state` hoặc biến (chọn biến, dễ kiểm bằng nhà cung cấp giả). **Produces:** đầu ra `instance_id`, `volume_id`, `elastic_ip`, `instance_role_arn`, `deploy_role_arn`.

Biến chính: `env` (`staging`|`prod`, kiểm bằng `validation`), `instance_type`, `domain_name`, `record_name`, `bucket_prefix`, `alarm_email`, `github_oidc_repository` (kho tạo sau 15/07/2026 nên claim `sub` là dạng bất biến `<chủ>@<id>/<kho>@<id>`), `monthly_budget_usd`, `alarms_enabled`, `schedule_enabled`.

- [ ] **Step 1: Kiểm thử đỏ** `core.tftest.hcl` (mỗi `run` dùng `override_data` cho `aws_ssm_parameter` AMI và `aws_caller_identity`):
  - `SG_only80and443`: `aws_security_group.app` có đúng hai `ingress` (80, 443, TCP, `0.0.0.0/0`); không có cổng 22; không `ingress` `-1`.
  - `EC2_imdsv2_hop2`: `metadata_options.http_tokens = "required"`, `http_put_response_hop_limit = 2`, `http_endpoint = "enabled"`.
  - `EC2_ebs_gp3_60gb_encrypted`: `root_block_device` `volume_type = "gp3"`, `volume_size = 60`, `encrypted = true`.
  - `EC2_ami_is_al2023_arm64`: tham số SSM của AMI chứa `al2023` và `arm64`.
  - `EC2_type_staging_small_prod_medium`: hai `run` với `env` khác nhau.
  - `EIP_attached`: `aws_eip` gắn vào máy.
  - `IAM_ssm_read_only_own_env`: `jsondecode(aws_iam_role_policy.instance.policy)` có `ssm:GetParameter*` chỉ trên `…:parameter/tms/<env>/*`; không `Resource = "*"` cho `ssm`, `s3`, `ecr:Put*`.
  - `IAM_s3_only_three_buckets`: ARN S3 trong chính sách đúng ba bucket của môi trường.
  - `IAM_no_admin`: không có `iam:*`, `ec2:*`, `*:*`.
  - `IAM_session_manager_attached`: có `AmazonSSMManagedInstanceCore` (không mở cổng 22).
  - `DNS_a_record_points_to_eip`: bản ghi A trỏ `aws_eip.app.public_ip`.
  - `Route53_health_check_prod`: `env = prod` có `aws_route53_health_check` `type = "HTTPS"`, `resource_path = "/actuator/health"`, `request_interval = 30`, `failure_threshold = 2`; `staging` không có (máy tắt ban đêm).
  - `IAM_other_env_parameters_denied`: có câu `Deny` `ssm:GetParameter*` với `NotResource` là đúng `…/tms/<env>/*` (vì `AmazonSSMManagedInstanceCore` cấp đọc tham số trên `*`).
  - `EC2_prod_protected`: `prod` bật `disable_api_termination`, giữ ổ gốc khi huỷ máy; `ami` nằm trong `ignore_changes` (AMI mới nhất không được thay máy).
  - `Scheduler_staging_has_stop_and_start`: `env = staging` thì có hai `aws_scheduler_schedule`: dừng `cron(0 19 ? * MON-FRI *)`, bật `cron(0 7 ? * MON-FRI *)`, `schedule_expression_timezone = "Asia/Ho_Chi_Minh"`, đích `arn:aws:scheduler:::aws-sdk:ec2:stopInstances|startInstances`.
  - `Scheduler_prod_none`: `env = prod` thì không có lịch.
  - `OIDC_staging_trusts_master_only`: điều kiện `sub = repo:<repo>:ref:refs/heads/master`; `OIDC_prod_trusts_environment_production_only`: `sub = repo:<repo>:environment:production`; cả hai có `aud = sts.amazonaws.com`.
  - `OIDC_deploy_permissions_scoped`: `ssm:SendCommand` chỉ cho `AWS-RunShellScript` và máy có tag `env`; `ecr:PutImage` chỉ ở hai repository; vai trò `prod` thêm `ec2:CreateSnapshot` chỉ cho ổ của máy `prod` và đọc `releases/*` ở bucket `staging`.
  - `Tags_env_everywhere`: `default_tags` có `env`.
- [ ] **Step 2:** Mở rộng job `terraform` trong CI; chạy: kỳ vọng đỏ (module chưa có).
- [ ] **Step 3: Viết mã.** Lưu ý riêng:
  - VPC `10.20.0.0/16` (`staging`) / `10.10.0.0/16` (`prod`), một subnet public, Internet Gateway, bảng định tuyến; không NAT (tốn tiền, không cần).
  - Không `key_name` (không SSH); `user_data` rỗng — chép `bootstrap.sh` qua SSM ở lần dựng đầu (runbook, T07), để `user_data` không mang cấu hình.
  - `aws_ssm_parameter` kiểu `String` ở `/tms/{env}/config/*`: `domain`, `bucket-proofs`, `bucket-static`, `bucket-backups`, `ecr-registry`, `region`, `java-xmx`, `pg-shared-buffers`, `redis-maxmemory` (giá trị theo `env`, xem Lệch #6). Không có `SecureString` trong Terraform.
  - Vai trò triển khai `deploy` (cho OIDC) và `instance`: lấy `tag:env` làm điều kiện `ssm:SendCommand`.
  - Bảo vệ dữ liệu: `prevent_destroy` không đặt được theo biến trong module, nên dùng `disable_api_termination` và `delete_on_termination = false` cho `prod`; `lifecycle { ignore_changes = [ami] }` cho máy.
- [ ] **Step 4:** `spec-reviewer`, `tms-done-check`; commit hai lần: `test(infra): P03-T01 kiểm thử mạng, máy, IAM, lịch staging (ADR-10)`, `chore(infra): P03-T01 module tms-env lõi (ADR-10)`.

---

### Task P03-T01c: Module `tms-env` – dữ liệu: S3, snapshot, ngân sách, log, cảnh báo qua email

**Files:**
- Create: `infra/terraform/modules/tms-env/{s3.tf,dlm.tf,logs.tf,sns.tf,restore_check_iam.tf}`, `infra/terraform/global/budgets.tf`
- Create: `infra/terraform/modules/tms-env/tests/data.tftest.hcl`
- Modify: `infra/terraform/modules/tms-env/iam.tf` (chặn ghi `releases/`)

- [ ] **Step 1: Kiểm thử đỏ** `data.tftest.hcl`:
  - `S3_three_buckets_named`: tên `${bucket_prefix}-${env}-proofs|static|backups`.
  - `S3_proofs_private_versioned_encrypted`: `block_public_acls`, `block_public_policy`, `ignore_public_acls`, `restrict_public_buckets` đều true; versioning `Enabled`; SSE `AES256`.
  - `S3_proofs_lifecycle`: chuyển `STANDARD_IA` ở 90 ngày; `noncurrent_version_expiration` 30 ngày.
  - `S3_proofs_cors_allows_direct_put`: `PUT`, `GET` cho `https://<tên miền>` (URL ký sẵn, tab 5 § 44).
  - `S3_static_public_read_only_basemap`: chính sách bucket cho `s3:GetObject` Principal `*` chỉ trên `…/basemap/*`; CORS cho tên miền `GET`, `HEAD` kèm `Range` (PMTiles).
  - `S3_backups_private_versioned_encrypted`; `S3_backups_deny_user_delete`: `Deny` `s3:DeleteObject*` khi `aws:PrincipalType = User`; `S3_backups_noncurrent_30d`.
  - `DLM_daily_0100_vn`: `times = ["18:00"]` (UTC), `count = 14`, đích tag `env`. Snapshot trước triển khai: DLM chỉ dọn bản do chính nó tạo, nên `deploy-prod` tự xoá bản `pre-deploy` cũ, giữ 14 (vai trò `prod` được `ec2:DeleteSnapshot` chỉ với tag `Snapshot=pre-deploy`).
  - `Logs_30_days`: bốn log group `/tms/<env>/app|caddy|db|redis`, `retention_in_days = 30`.
  - `SNS_email_subscription`: có `aws_sns_topic_subscription` giao thức `email` tới `var.alarm_email`.
  - `Budget_80_and_100` (ở `global/`): một ngân sách cả tài khoản (mặc định 75 USD), hai thông báo `ACTUAL` 80 và 100 phần trăm; không cần bật tag chi phí.
  - `RestoreCheck_role_read_only`: vai trò `restore-check` chỉ đọc bucket backups, kéo ECR, `AmazonSSMManagedInstanceCore`; không có quyền ghi hay xoá S3.
- [ ] **Step 2:** Chạy trong CI (đỏ) → viết mã → xanh. Điểm cần đúng: DLM cần vai trò dịch vụ riêng; bucket `static` phải để `block_public_policy = false` (chỉ riêng bucket này, kèm chú thích lý do).
- [ ] **Step 3:** `spec-reviewer`, `tms-done-check`; commit `test(infra): P03-T01 …` rồi `chore(infra): P03-T01 S3, DLM, ngân sách, log, SNS (ADR-10, ADR-11)`.

---

### Task P03-T02a: `compose.yaml` và `Caddyfile`

**Files:**
- Create: `infra/compose.yaml`, `infra/Caddyfile`, `infra/.env.server.example` (khoá mẫu cho máy chủ, không giá trị thật)
- Create: `infra/tests/caddy.test.sh`, `infra/tests/fixtures/web/{admin/index.html,admin/sw.js,admin/assets/app-3f9a2c1b.js,driver/index.html,driver/sw.js,driver/manifest.webmanifest,driver/assets/main-9d41e0aa.js}`, `infra/tests/fixtures/caddy-upstream.Caddyfile`
- Modify: `.github/workflows/pr.yml` (job `containers`: `docker compose config`, Caddy), `.github/dependabot.yml` (đã có `docker-compose` cho `/infra`)

**Kiểm thử đỏ trước** (`caddy.test.sh`): dựng mạng Docker tạm; một Caddy `app` làm thượng nguồn giả (`:8080`, trả `respond "upstream-ok"`; đường `/api/sse` trả `text/event-stream`), Caddy thật nạp `Caddyfile` với `TMS_SITE_ADDRESS=:80` và `TMS_ENABLE_HSTS` không cần (HSTS vẫn có ở HTTP trong thử nghiệm), gắn `fixtures/web` vào `/srv`. Ảnh Caddy ghim digest. Mỗi `check` dùng `curl -s -D -`:

- [ ] `caddy validate` thành công với biến mẫu.
- [ ] `/api/anything` và `/p/abc123` → thượng nguồn (`upstream-ok`); `/actuator/health` → thượng nguồn; `/actuator/env` và `/actuator/prometheus` → **404** (không phải `index.html`).
- [ ] `/` → `admin/index.html` có `Cache-Control: no-cache`; `/sw.js` → `no-cache`; `/assets/app-3f9a2c1b.js` → `public, max-age=31536000, immutable`; `/driver/` và `/driver/sw.js` và `/driver/manifest.webmanifest` → `no-cache`; `/driver/assets/main-9d41e0aa.js` → 1 năm.
- [ ] SPA fallback: `/orders/123` (admin) → `admin/index.html`; `/driver/trips/1` → `driver/index.html`.
- [ ] Header ở mọi phản hồi: `Strict-Transport-Security: max-age=31536000; includeSubDomains`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy: camera=(self), geolocation=(self)`, `Content-Security-Policy` chứa `default-src 'self'`, `frame-ancestors 'none'`, `object-src 'none'`, `base-uri 'self'`, `script-src 'self'` **không** `unsafe-inline`/`unsafe-eval` cho script, `worker-src 'self' blob:`, `connect-src` có nguồn bucket `static` và `proofs`, `img-src` có `data:`, `blob:`, hai bucket; không có `*` đứng một mình.
- [ ] SSE: phản hồi `/api/sse` đến theo từng dòng (đọc bằng `curl -N` thấy dòng đầu trước khi thượng nguồn đóng) — chứng minh `flush_interval -1`.
- [ ] Nén: `Accept-Encoding: zstd` nhận `Content-Encoding: zstd` cho JS.
- [ ] Nhật ký truy cập là JSON một dòng, **không** chứa giá trị `Cookie`, `Authorization`, và đường dẫn `/p/<mã>` bị che (`/p/***`), chuỗi truy vấn (`?…`) bị cắt.
- [ ] Bất kỳ `X-Forwarded-For` giả từ ngoài không vào thượng nguồn như tin cậy (Caddy ghi đè) — kiểm bằng thượng nguồn trả lại header nhận được.

**Mã (sau khi đỏ):**
- [ ] `Caddyfile`: địa chỉ `{$TMS_SITE_ADDRESS}`; `encode zstd gzip`; khối `header` như tab 8 + `Content-Security-Policy` ghép từ `{$TMS_STATIC_ORIGIN}`, `{$TMS_PROOFS_ORIGIN}`; `log { output stdout; format filter { request>headers delete; resp_headers delete; request>uri regexp ... } }`; `handle /api/*` (kèm `flush_interval -1`), `/p/*`, `/actuator/health`, `handle /actuator/* { respond 404 }`, `handle_path /driver/*`, `handle` cuối cho admin; khối `@hashed path /assets/*` đặt `Cache-Control`; ghi chú CSP: `style-src 'self' 'unsafe-inline'` vì antd (CSS-in-JS) chèn thẻ `<style>`; bỏ `unsafe-inline` khi P06 chuyển sang nonce/CSS tách, ghi vào "Điểm chặn" P06.
- [ ] `compose.yaml`: bốn dịch vụ theo tab 8, ảnh `caddy:2.x` ghim, `redis:8.12.0` (như `compose.local.yaml`), `${ECR}/tms-app:${APP_TAG}`, `${ECR}/tms-postgres:${DB_IMAGE_TAG}`. `JAVA_TOOL_OPTIONS: "-Xmx${JAVA_XMX:-768m} -XX:+UseCompactObjectHeaders -XX:+ExitOnOutOfMemoryError"`; PostgreSQL `-c shared_buffers=${PG_SHARED_BUFFERS:-1GB} -c work_mem=16MB -c max_connections=50 -c archive_mode=on -c archive_timeout=900 -c archive_command='pgbackrest --stanza=tms archive-push %p'`, `shm_size: 256mb`; Redis `--requirepass ${REDIS_PASSWORD} --maxmemory ${REDIS_MAXMEMORY:-128mb} --maxmemory-policy allkeys-lru --save "" --appendonly no`, không `ports`; `healthcheck` cho app (`curl -fs localhost:8080/actuator/health`), db (`pg_isready`), redis; `depends_on` với `condition: service_healthy`; `restart: unless-stopped`; `mem_limit` (db 1536m, app 1280m, redis 192m, caddy 128m; chỉ là trần, bộ nhớ `staging` điều khiển bằng heap, `shared_buffers`, `maxmemory`); `logging: driver: awslogs` với `awslogs-group: /tms/${TMS_ENV}/<dịch vụ>`, `awslogs-region`, `mode: non-blocking`, `max-buffer-size: 4m` (Lệch #3; nếu chủ dự án chọn phương án khác thì đổi ở bước này); mạng nội bộ mặc định, chỉ Caddy mở 80/443. Volume: `pgdata:/var/lib/postgresql` (Lệch #13), `caddy_data:/data`, `./web:/srv`. PostgreSQL không ghi dữ liệu người dùng vào log: `-c log_error_verbosity=terse -c log_min_error_statement=panic -c log_statement=none -c log_min_duration_statement=-1` (tab 7). `docker compose config` trong CI kiểm đường dẫn volume và các tham số này.
- [ ] Chuyển `infra/local/db-init/01-roles.sh` thành `infra/postgres/initdb/01-roles.sh` (`git mv`) và đổi đường dẫn mount trong `infra/compose.local.yaml`; ảnh `tms-postgres` (T02b) nhúng cùng file nên hai nơi không lệch nhau.
- [ ] Job `containers`: `docker compose --env-file infra/.env.server.example -f infra/compose.yaml config -q` (có `ECR` và `APP_TAG` mẫu), `docker compose … config` kiểm `redis` không có `ports`, bộ nhớ Redis, `command` có `--save ""`; chạy `bash infra/tests/caddy.test.sh`.
- [ ] `spec-reviewer`, `tms-done-check`; commit `test(infra): P03-T02 kiểm thử Caddy (header, cache, SSE, nhật ký) (ADR-10, ADR-19)` rồi `chore(infra): P03-T02 compose.yaml và Caddyfile (ADR-10, ADR-20)`.

---

### Task P03-T02b: Ảnh PostgreSQL + pgBackRest, `bootstrap.sh`

**Files:**
- Create: `infra/postgres/Dockerfile`, `infra/postgres/pgbackrest.conf` (không có khoá, chỉ tham số chung), `infra/bootstrap.sh`, `infra/cloudwatch-agent.json`
- Create: `infra/tests/bootstrap.test.sh`
- Modify: `.github/workflows/pr.yml` (hadolint, build ảnh, shellcheck), `.github/dependabot.yml` (thêm `docker` cho `/infra/postgres`)

- [ ] **Step 1: Kiểm thử đỏ** (trong job `containers`):
  - `hadolint infra/postgres/Dockerfile` (ảnh ghim digest; cho phép ngoại lệ có chú thích).
  - `docker build --platform linux/arm64 -t tms-postgres:ci infra/postgres` rồi chạy `docker run --rm --platform linux/arm64 --entrypoint pgbackrest tms-postgres:ci version` và `… postgres --version | grep 18` và `… psql -c` không cần; kiểm `postgis` tồn tại (`ls /usr/share/postgresql/18/extension/postgis.control`).
  - `docker run … --entrypoint pgbackrest tms-postgres:ci --config /etc/pgbackrest/pgbackrest.conf --stanza=tms info` thất bại **vì chưa có kho**, nhưng không thất bại vì cú pháp cấu hình (grep thông báo `unable to find`/`repo`, không `invalid option`).
  - `shellcheck` mọi script; `infra/tests/bootstrap.test.sh` chạy `bootstrap.sh` với `ROOT` tạm và `PATH` chứa bản giả của `dnf`, `systemctl`, `docker`, `curl`, `aws`: cài `docker`, `amazon-cloudwatch-agent`, `amazon-ecr-credential-helper`, plugin Compose ghim phiên bản và kiểm sha256, tạo `/opt/tms`, swap 2 GB khi `TMS_ENV=staging`, bật `docker`; chạy hai lần không làm lại; dừng khi thiếu `TMS_ENV`.
- [ ] **Step 2: Mã.**
  - `Dockerfile`: `FROM postgres:18-trixie` (ghim digest; `postgis/postgis` không có bản ARM64, chủ dự án chốt 2026-12-02, Đ-33), cài `postgresql-18-postgis-3` và `pgbackrest` từ kho PGDG sẵn có trong ảnh (ghim phiên bản), sao `initdb/`, `COPY pgbackrest.conf /etc/pgbackrest/pgbackrest.conf`, `ENV PGBACKREST_STANZA=tms` (`pg1-path` nằm trong `pgbackrest.conf`); không đặt `USER` (ảnh gốc tự hạ quyền).
  - `pgbackrest.conf` (không bí mật): `repo1-type=s3`, `repo1-s3-key-type=auto` (lấy quyền từ vai trò máy qua IMDS, cần hop limit 2), `repo1-path=/pgbackrest`, `repo1-retention-full=2`, `repo1-retention-archive-type=full`, `repo1-retention-archive=2`, `compress-type=zst`, `start-fast=y`, `archive-async=y`, `spool-path`. Các biến `PGBACKREST_REPO1_S3_BUCKET`, `…_ENDPOINT=s3.ap-southeast-1.amazonaws.com`, `…_REGION` truyền từ `.env` (compose). Ghi chú Lệch #5.
  - `bootstrap.sh`: chạy bằng SSM Run Command hoặc Session Manager lần đầu, cạnh `compose.yaml` và `cloudwatch-agent.json`. Cài `docker`, `amazon-cloudwatch-agent` (chỉ số đo máy: bộ nhớ, đĩa, swap), `amazon-ecr-credential-helper`, plugin Compose (tải bản ghim từ GitHub release, kiểm sha256); `systemctl enable --now docker`; tạo `/opt/tms/{bin,web}`; swap 2 GB nếu `staging`; kéo `caddy`, `redis` và `tms-postgres` khi được cho `DB_IMAGE_TAG`; `tms-app` do lần triển khai đầu kéo (Đ-33).
- [ ] **Step 3:** `spec-reviewer`, `tms-done-check`; commit `test(infra): P03-T02 kiểm thử ảnh PostgreSQL và bootstrap (ADR-10, ADR-11)` rồi `chore(infra): P03-T02 ảnh tms-postgres, bootstrap.sh (ADR-10, ADR-11)`.

---

### Task P03-T03a: Ảnh ứng dụng, cấu hình `aws`, Dependabot

**Files:**
- Create: `backend/Dockerfile`, `backend/.dockerignore`, `backend/src/main/resources/application-aws.yaml`
- Create: `backend/src/test/java/vn/anlogistics/tms/AwsProfileConfigTest.java`
- Modify: `.github/dependabot.yml` (thêm `docker` cho `/backend` và `/infra/postgres`), `.github/workflows/pr.yml` (job `containers`: build JAR `-DskipTests`, hadolint, build ARM64, thử `curl`)

- [ ] **Step 1: Kiểm thử đỏ** `AwsProfileConfigTest` (JUnit thuần, đọc `application-aws.yaml` bằng `YamlPropertySourceLoader`, không dựng ngữ cảnh Spring):
  - `aws_profile_has_no_literal_secrets`: không khoá nào chứa `password`, `secret`, `key` có giá trị không phải `${…}`.
  - `aws_profile_uses_iam_role_for_s3`: có `tms.storage.s3.region`, `bucket-proofs`, `bucket-static` đọc từ `${S3_…}`; **không** có `endpoint`, `access-key`, `secret-key`; `path-style-access` = `false`.
  - `aws_profile_reads_db_and_redis_from_env`: `spring.datasource.url = ${DB_URL}`, `flyway.user = ${DB_OWNER_USER}`, `data.redis.url = ${REDIS_URL}`.
  - `aws_profile_trusts_caddy_headers`: `server.forward-headers-strategy = framework`.
  - `aws_profile_keeps_health_only`: `management.endpoints.web.exposure.include = health` (không bị ghi đè).
  CI: job `containers`: bước build ảnh ARM64 và `docker run --rm --platform linux/arm64 --entrypoint curl tms-app:ci --version` (chứng minh `curl` có trong `amazoncorretto:25-al2023-headless`; nếu không có thì đổi kiểm sức khoẻ sang `java` hoặc cài `curl-minimal` trong Dockerfile ở bước sau).
- [ ] **Step 2: Mã.**
  - `Dockerfile`: `FROM amazoncorretto:25-al2023-headless@sha256:…`, `WORKDIR /app`, `COPY target/tms-*.jar app.jar` (tên JAR đã kiểm trong `pom.xml`; nếu có nhiều file thì đặt `finalName`), người dùng không root (`USER 10001:10001`), `EXPOSE 8080`, `ENV SPRING_PROFILES_ACTIVE=aws`, `ENTRYPOINT ["java","-jar","/app/app.jar"]`; `JAVA_TOOL_OPTIONS` **không** đặt trong ảnh (compose đặt, tab 8). `HEALTHCHECK` để compose lo.
  - `application-aws.yaml`: mô tả ở trên (`tms.env` đã lấy từ `TMS_ENV` trong `application.yaml`). Số đo CloudWatch thêm ở T06b.
  - Dependabot: thêm khối `docker` cho `/backend` (`/infra/postgres` đã thêm ở T02b) cùng `cooldown 7`.
  - `infra/tests/app-smoke.test.sh`: ảnh `tms-app` chạy thật với ảnh `tms-postgres` và Redis, chờ `/actuator/health` UP (job `containers`).
- [ ] **Step 3:** `./mvnw verify -DskipITs` trên máy (đủ để kiểm `AwsProfileConfigTest`). Commit `test(infra): P03-T03 …` rồi `chore(infra): P03-T03 Dockerfile ARM64, profile aws, Dependabot docker (ADR-10)`.

---

### Task P03-T03b: Triển khai `staging` khi merge (`main.yml`)

**Files:**
- Create: `.github/workflows/main.yml`, `infra/bin/{deploy,render-env,smoke}.sh`, `infra/ci/{package-release,ssm-deploy}.sh`, `infra/tests/{render-env,deploy,release}.test.sh` (lệnh giả viết ngay trong test, như `bootstrap.test.sh`), `.trivyignore`
- Modify: `.github/workflows/pr.yml` (job `containers`: chạy ba test)

**Kiểm thử đỏ trước:**
- [ ] `render-env.test.sh`: shim `aws ssm get-parameters-by-path` trả JSON mẫu → `.env` ra đúng các khoá (`DB_URL` lấy từ `config/db-url`, `DB_APP_USER=tms_app`, `DB_APP_PASSWORD`, `DB_OWNER_USER=tms_owner`, `DB_OWNER_PASSWORD`, `DB_IMAGE_TAG`, `REDIS_URL=redis://:<mật khẩu>@redis:6379`, `POSTGRES_PASSWORD`, `TMS_*_PASSWORD`, `REDIS_PASSWORD`, `ECR`, `APP_TAG`, `TMS_ENV`, `TMS_DOMAIN`, `AWS_REGION`, `SPRING_PROFILES_ACTIVE=aws`, `S3_*`, `JAVA_XMX`, `PG_SHARED_BUFFERS`, `REDIS_MAXMEMORY`, `PGBACKREST_REPO1_S3_BUCKET`); quyền file `0600`; thiếu một tham số bắt buộc thì dừng mã ≠ 0 và **không** để lại `.env` dở; mật khẩu có ký tự đặc biệt (`$`, `#`, khoảng trắng, `@`) không làm vỡ `.env` (trích dẫn) và `REDIS_URL` mã hoá phần trăm cho `@`; không in giá trị bí mật ra stdout.
- [ ] `deploy.test.sh`: shim `docker`/`aws` ghi lại lệnh; kiểm thứ tự: tải gói → kiểm `sha256` → giải nén vào thư mục mới → `render-env` → `compose pull` (ECR bằng `amazon-ecr-credential-helper`, không `docker login`) → `compose up -d --remove-orphans` → chờ `app` healthy (dừng ≠ 0 và in 100 dòng log cuối của `app` nếu quá thời gian) → `stanza-create` rồi `pgbackrest check` → đổi tên nguyên tử từng thư mục `web/admin`, `web/driver` (không đổi tên `web/` vì Caddy gắn thư mục này) → `--force-recreate caddy` khi `Caddyfile` đổi (file gắn đơn lẻ giữ inode cũ) → `smoke.sh`; ghi `/opt/tms/.previous_tag` (tag trước) trước khi `up`; tham số mã commit không khớp `^[0-9a-f]{40}$` thì từ chối.
- [ ] `actionlint` cho `main.yml`.

**Mã:**
- [ ] `main.yml`: `on: push: branches: [master]`; `permissions: id-token: write, contents: read`; mọi job `if: vars.AWS_DEPLOY_ENABLED == 'true'`; `concurrency: deploy-staging` không huỷ giữa chừng. Các bước (đúng tab 8 § "Khi merge vào `master`"): `actions/setup-java` + `./mvnw -B -DskipTests package`; `aws-actions/configure-aws-credentials` (OIDC, `role-to-assume: ${{ secrets.AWS_STAGING_DEPLOY_ROLE_ARN }}`); đăng nhập ECR; `docker/setup-qemu-action`, `docker/setup-buildx-action`; build `tms-app:<github.sha>` `linux/arm64` (`load: true`); `tms-postgres:18-3.6-<băm infra/postgres>` chỉ build, quét Trivy và đẩy khi tag đó chưa có ở ECR (Lệch #14); Trivy ảnh (`HIGH,CRITICAL`, `exit-code 1`, `.trivyignore` có ngày hết hạn từng ngoại lệ); `docker push`; `pnpm install --frozen-lockfile && pnpm -r build` trong `frontend/` (`pnpm verify` đã chạy ở PR); tạo `release.tgz` + `release.sha256`; `aws s3 cp` lên `s3://<bucket-static-staging>/releases/<sha>/`; `aws ssm send-command` (`AWS-RunShellScript`, đích là id máy mang tag `env=staging`, `Name=tms-staging`) tải `deploy.sh` của bản đó rồi chạy; `infra/ci/ssm-deploy.sh` tự chờ bằng vòng lặp `get-command-invocation` (`aws ssm wait` chỉ chờ 100 giây), in kết quả, lỗi thì job lỗi; bước cuối `smoke.sh https://<miền staging>`.
- [ ] Máy `staging` đang tắt (ngoài 7:00–19:00): workflow bật máy, chờ SSM `Online`, triển khai xong thì tắt lại; vai trò triển khai `staging` thêm `ec2:StartInstances`, `ec2:StopInstances` (giới hạn máy theo tag), `ec2:DescribeInstances`, `ssm:DescribeInstanceInformation`.
- [ ] `infra/bin/smoke.sh`: `curl --fail --retry 10 --retry-delay 6 https://$HOST/actuator/health` và kiểm `"status":"UP"`; in rõ phần chưa kiểm được trước P04 (đăng nhập, màn hình điều phối, sự kiện tài xế, `sos.hotline`).
- [ ] Vai trò OIDC của `staging` đã có ở T01b (kiểm thử `OIDC_*`); ở đây chỉ dùng secret `AWS_STAGING_DEPLOY_ROLE_ARN` và biến `AWS_REGION`, `AWS_DEPLOY_ENABLED`.
- [ ] `spec-reviewer`, `tms-done-check`; commit `test(infra): P03-T03 kiểm thử render-env, deploy (ADR-10)` rồi `chore(ci): P03-T03 main.yml triển khai staging (ADR-10)`.

---

### Task P03-T04: Triển khai `production`

**Files:**
- Create: `.github/workflows/deploy-prod.yml`, `infra/bin/deploy-window.sh`, `infra/ci/verify-release.sh`, `infra/ci/promote-release.sh`, `infra/ci/pre-deploy-snapshot.sh`, `infra/tests/deploy-window.test.sh`, `infra/tests/promote.test.sh`
- Create: `docs/runbooks/deploy.md` (tag, duyệt, ngoài khung, quay lại)
- Hai PR: T04a (script và kiểm thử), T04b (workflow, runbook, tài liệu).

**Kiểm thử đỏ:** `deploy-window.test.sh` (hàm nhận giờ qua `NOW_ISO`, múi giờ `Asia/Ho_Chi_Minh`):
- [ ] 21:59 chặn; 22:00 cho; 23:30 cho; 00:00 cho; 04:59 cho; 05:00 chặn; 12:00 chặn.
- [ ] Giờ UTC tương ứng (15:00 UTC = 22:00 VN) cho; không phụ thuộc múi giờ của máy chạy (`TZ=UTC` và `TZ=America/New_York`).
- [ ] `OUT_OF_WINDOW_REASON="hotfix SEC-1"` cho dù ngoài khung và in lý do ra log kiểm toán; lý do rỗng hoặc chỉ khoảng trắng vẫn chặn.
- [ ] Tag hợp lệ `v1.2.3` qua; `v1.2`, `v1.2.3-rc1`, `1.2.3`, `v1.2.3; rm` bị từ chối (`^v[0-9]+\.[0-9]+\.[0-9]+$`).

**Mã** (`deploy-prod.yml`): `on: push: tags: ['v*.*.*']` và `workflow_dispatch` (đầu vào `tag`, `out_of_window_reason`). Hai job:
- [ ] `verify` (không môi trường, `infra/ci/verify-release.sh`): kiểm định dạng tag; môi trường `production` có người duyệt; lấy mã commit của tag; trong các lần chạy `main.yml` của commit đó trên `master` có job `deploy-staging` thành công (lần chạy bị bỏ qua không tính); job này không dùng quyền AWS. Đầu vào của người dùng truyền qua `env:`, không ghép trực tiếp vào `run:` (chống chèn lệnh). Cả workflow chỉ chạy khi `AWS_PROD_DEPLOY_ENABLED == 'true'`.
- [ ] `deploy` (`environment: production`, dừng chờ người duyệt): bước đầu `deploy-window.sh` (sau khi duyệt, vì giờ được tính lúc chạy); OIDC `AWS_PROD_DEPLOY_ROLE_ARN` (secret); kiểm ảnh `tms-app:<sha>` có ở ECR và gói `releases/<sha>/release.tgz` có ở bucket `staging` (chỉ job này có quyền AWS); `aws ec2 create-snapshot` ổ của máy `prod` gắn ngay lúc tạo (`--tag-specifications`) các tag `Snapshot=pre-deploy`, `env=prod`, `Release=<tag>` (thiếu `env` thì bước dọn bị từ chối); xoá bản `pre-deploy` cũ, giữ 14; sao `release.tgz` từ bucket `staging` sang bucket `prod` (kiểm `sha256`); SSM `deploy.sh <sha>` đích `env=prod`; `smoke.sh` qua miền `prod`; thất bại thì in hướng dẫn quay lại (`deploy.md`: chạy lại `workflow_dispatch` với tag trước; chỉ khôi phục snapshot khi migration hỏng dữ liệu, tab 8 § Quay lại bản cũ).
- [ ] `concurrency: deploy-prod`; `actionlint`.
- [ ] Commit `test(infra): P03-T04 kiểm thử khung giờ triển khai (ADR-10)` rồi `chore(ci): P03-T04 deploy-prod.yml (ADR-10)`.

---

### Task P03-T05: Sao lưu và khôi phục

**Files:**
- Create: `infra/systemd/{tms-backup-full.service,tms-backup-full.timer,tms-backup-diff.service,tms-backup-diff.timer,tms-wal-age.service,tms-wal-age.timer}`, `infra/bin/{backup.sh,wal-age.sh}`
- Create: `ops/restore-check/{restore-check.sh,README.md}`, `docs/runbooks/restore.md`
- Create: `infra/tests/{backup.test.sh,restore-check.test.sh}` (phần đo WAL nằm trong `backup.test.sh`)
- Modify: `infra/bin/deploy.sh` và `infra/ci/package-release.sh` (unit đi trong gói, `deploy.sh` cài), `infra/bootstrap.sh` (`ECR_REGISTRY`, `SKIP_CLOUDWATCH_AGENT` cho máy khôi phục thử)
- Create thêm: `ops/restore-check/compose.override.yaml`
- Hai PR: T05a (hẹn giờ sao lưu, tuổi WAL), T05b (khôi phục thử, runbook).
- ADR-26 đã viết ở T02b
- `backup.sh` chạy `pgbackrest --stanza=tms stanza-create` (chạy lại được) trước mỗi lần sao lưu: chưa có stanza thì `archive_command` lỗi và WAL dồn trên đĩa; runbook dựng lần đầu (T07) chạy một bản full ngay sau lần triển khai đầu.

**Kiểm thử đỏ:**
- [ ] `backup.test.sh`: `backup.sh full|diff` gọi `docker compose exec -T -u postgres db pgbackrest --stanza=tms --type=<loại> backup` (chạy bằng root sẽ để lại file khoá làm `archive-push` hỏng); loại khác bị từ chối; thất bại thì mã thoát ≠ 0 để `systemd` ghi lỗi.
- [ ] Kiểm tệp `timer` bằng grep: full `OnCalendar=Sun *-*-* 02:00:00 Asia/Ho_Chi_Minh`; differential `Mon..Sat *-*-* 02:00:00 Asia/Ho_Chi_Minh`; `Persistent=true`; `systemd-analyze calendar` không có trên CI nên kiểm cú pháp bằng biểu thức chính quy đã cố định trong test.
- [ ] `wal-age.test.sh`: shim `docker compose exec db psql` trả tuổi `last_archived_time`; script gọi `aws cloudwatch put-metric-data --namespace TMS/Backup --metric-name WalArchiveAgeSeconds --dimensions Env=<env>`; khi truy vấn lỗi thì vẫn đẩy giá trị `-1`? **Không**: không đẩy gì (thiếu dữ liệu làm cảnh báo `breaching`, T06a) và thoát ≠ 0.
- [ ] `restore-check.test.sh` (`--dry-run`, shim `aws`): in đúng chuỗi bước và **thời gian từng bước** theo mẫu báo cáo (dựng máy → bootstrap → kéo ảnh → `pgbackrest restore` → khởi động → kiểm truy vấn → huỷ máy); thiếu `--env` dừng; luôn huỷ máy tạm dù lỗi giữa chừng (`trap`); từ chối chạy nếu `--env` không phải `staging` hoặc `prod`; mặc định `staging` cho lần thử đầu và cảnh báo tốn tiền, cần `--yes`.
- [ ] CI: shellcheck và `bash infra/tests/*.test.sh`.

**Mã:**
- [ ] `ops/restore-check/restore-check.sh`: dùng AMI AL2023 ARM64 và vai trò `restore-check` (T01c) để chạy `run-instances` (t4g.medium, EBS 60 GB, không IP công khai cần thiết nếu có đường ra), SSM Run Command chạy `bootstrap.sh`, `pgbackrest restore` (`--delta` không cần vì ổ trống; `--type=default` tới thời điểm mới nhất), khởi động container `db`, chờ sẵn sàng, chạy truy vấn kiểm (`select count(*) from audit.audit_log`, `select max(applied_at)…` của Flyway, số bảng theo schema), in bảng thời gian và tổng thời gian so với RTO 4 giờ, rồi `terminate-instances`. Ghi kết quả vào `restore-check-<ngày>.json`.
- [ ] `docs/runbooks/restore.md`: bốn bước tab 8 § Sao lưu và khôi phục, chép đủ lệnh (`terraform apply -target` không dùng; chỉ `terraform apply` toàn bộ), cách chọn thời điểm (`--type=time --target="…"`), xử lý khi mất cả bucket backups (snapshot EBS), kiểm tra sau khôi phục, thông báo tài xế mở lại ứng dụng; mục "Khôi phục thử mỗi quý" kèm bảng ghi thời gian. Ghi rõ **không** đặt số thực đo được cho tới khi chủ dự án chạy.
- [ ] Commit `test(infra): P03-T05 kiểm thử sao lưu, tuổi WAL, khôi phục thử (ADR-11)` rồi `chore(ops): P03-T05 hẹn giờ sao lưu, restore-check, runbook (ADR-11)`.

---

### Task P03-T06a: Cảnh báo bằng Terraform

**Files:**
- Create: `infra/terraform/modules/tms-env/{alarms.tf,metric_filters.tf,alarms_use1.tf}`, `infra/terraform/modules/tms-env/tests/alarms.tftest.hcl`
- Modify: `infra/terraform/modules/tms-env/variables.tf` (`alarms_enabled`, `extra_alarms`), `infra/cloudwatch-agent.json` (đã có ở T02b; thêm chiều `InstanceId`)

Bảng cảnh báo (tab 8 § 133-149) và cách đo:

| # | Cảnh báo | Mức | Nguồn số đo | Ở P03? |
| --- | --- | --- | --- | --- |
| 1 | Health check Route 53 lỗi 2 lần liên tiếp | sev1 | `AWS/Route53` `HealthCheckStatus` (us-east-1) < 1, 2 chu kỳ | Có (`prod`) |
| 2 | 5xx > 2% trong 5 phút | sev2 | Bộ lọc log Caddy: đếm `status >= 500` và tổng; toán học số đo (tỷ lệ) | Có |
| 3 | Đĩa > 80% | sev2 | CloudWatch agent `disk_used_percent` | Có |
| 4 | Bộ nhớ > 90% trong 10 phút | sev2 | CloudWatch agent `mem_used_percent`, 10 điểm 1 phút | Có |
| 5 | WAL chưa đẩy > 30 phút | sev1 | `TMS/Backup` `WalArchiveAgeSeconds` > 1800, `treat_missing_data = breaching` | Có (`prod`) |
| 6 | Bản ghi `FAILED` quá 10 phút | sev2 | `TMS/App` `tms.events.failed` > 0 (T06b) | Có |
| 7 | Nguồn vị trí thiết bị 15 phút | sev2 | – | Không (P14) |
| 8 | `REJECTED` > 1% trong 1 giờ | sev2 | – | Không (P07) |
| 9 | Redis không kết nối được > 5 phút | sev2 | `TMS/App` `tms.redis.unavailable` = 1 trong 5 điểm 1 phút (PING, T06b; đếm lỗi cache không đủ vì không ai đọc cache thì không có lỗi) | Có |
| 10 | Dọn dữ liệu không chạy 48 giờ | sev3 | – | Không (P17) |
| 11 | Chi phí 80%/100% | sev3 | Budgets (T01c) | Đã có |

- [ ] **Step 1: Kiểm thử đỏ** `alarms.tftest.hcl`: mỗi cảnh báo ở bảng "Có" có `aws_cloudwatch_metric_alarm` với đúng ngưỡng, `evaluation_periods`, `treat_missing_data`, `alarm_actions` trỏ SNS; cảnh báo Route 53 dùng nhà cung cấp `aws.use1` và SNS ở `us-east-1`; `alarms_enabled = false` (`staging`) thì **không** có cảnh báo 1 và 5; tiền tố tên đúng mức; mọi bộ lọc số đo lấy từ đúng log group `/tms/<env>/caddy`; `extra_alarms` map rỗng thì không tạo gì thêm, có phần tử thì tạo đúng.
- [ ] **Step 2: Mã.** Bộ lọc số đo mẫu `{ $.status >= 500 }` trên log JSON của Caddy; tổng yêu cầu `{ $.status = * }`; cảnh báo 2 dùng `metric_query` (`e1 = m5xx / mTotal * 100 > 2`, chia an toàn khi tổng 0 bằng `IF(mTotal > 0, …, 0)`). Ngưỡng cảnh báo 4 theo `docs/08-ha-tang-van-hanh.md:142`. **Làm T06b trước T06a**: registry CloudWatch thêm hậu tố vào tên số đo (vd. `.value`, `.count`), tên chính xác lấy từ kiểm thử của T06b.
- [ ] **Step 3:** Commit `test(infra): P03-T06 kiểm thử cảnh báo (ADR-10, ADR-11, ADR-20)` rồi `chore(infra): P03-T06 cảnh báo CloudWatch qua SNS (ADR-10)`.

---

### Task P03-T06b: Số đo Micrometer đẩy lên CloudWatch

**Files:**
- Modify: `backend/pom.xml` (thêm `io.micrometer:micrometer-registry-cloudwatch2` và `software.amazon.awssdk:cloudwatch`; phiên bản do BOM Spring Boot và BOM `awssdk` quản lý — xác minh bằng `mvnw dependency:tree` và tra tài liệu Spring Boot 4.1 (context7) trước khi viết cấu hình, vì Boot 4 đã tách mô-đun tự cấu hình)
- Create: `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/CloudWatchMetricsConfig.java`
- Create: `backend/src/test/java/vn/anlogistics/tms/shared/infrastructure/CloudWatchMetricsConfigTest.java`
- Modify: `backend/src/main/resources/application-aws.yaml`, `application.yaml` (mặc định tắt xuất số đo ở `local` và test), `AwsProfileConfigTest`

- [ ] **Step 1: Kiểm thử đỏ** `CloudWatchMetricsConfigTest`:
  - `allowListAcceptsTmsMeters`: bộ lọc nhận `tms.events.failed`, `tms.events.exhausted`, `tms.cache.errors`.
  - `redisGaugeIsOneWhenPingFails`, `redisGaugeIsZeroWhenPingSucceeds`: số đo `tms.redis.unavailable` (PING qua `RedisConnectionFactory`, nuốt lỗi).
  - `publishedMetricNames`: đẩy qua `CloudWatchAsyncClient` giả, ghi lại tên metric thật trong `PutMetricDataRequest`; T06a dùng đúng các tên đó.
  - `allowListDeniesFrameworkMeters`: từ chối `jvm.memory.used`, `http.server.requests`, `hikaricp.connections`, `system.cpu.usage` (giữ chi phí CloudWatch thấp, tab 8 § Giám sát).
  - `onlyAppliesToCloudWatchRegistry`: bộ lọc chỉ gắn vào `CloudWatchMeterRegistry`, `SimpleMeterRegistry` vẫn thấy mọi số đo (`TmsApplicationIT` không đổi).
  - `awsProfileEnablesExportWithEnvNamespace` (trong `AwsProfileConfigTest`): `management.cloudwatch.metrics.export.enabled = true`, `namespace = TMS/App`, `step = PT1M`; còn `application.yaml` đặt `enabled = false`.
  - Tên số đo và chiều (`env` làm chiều chung) khớp với bộ lọc ở T06a.
- [ ] **Step 2: Mã.** `MeterRegistryCustomizer<CloudWatchMeterRegistry>` gắn `MeterFilter.denyUnless(id -> id.getName().startsWith("tms."))` và `commonTags("env", tmsEnv)`. Ứng dụng lấy thông tin xác thực AWS từ vai trò máy (chuỗi nhà cung cấp mặc định, qua IMDSv2, `hop limit` đã đặt ở T01b). Không ghi log thông tin xác thực. Dependabot và Trivy theo dõi hai phụ thuộc mới.
- [ ] **Step 3:** `./mvnw -B verify -DskipITs` trên máy (xanh); các IT chạy ở CI. Ghi vào PR: thư viện mới, lý do (tab 8 yêu cầu Micrometer đẩy số đo cần cảnh báo), số đo sẽ tính tiền (3 số đo × 0,30 USD/tháng) và rằng chiều `env` nhân số lượng số đo.
- [ ] **Step 4:** `spec-reviewer`, `tms-done-check`; commit `test(infra): P03-T06 kiểm thử bộ lọc số đo CloudWatch (ADR-10)` rồi `feat(shared): P03-T06 đẩy số đo tms.* lên CloudWatch (ADR-10)`.

---

### Task P03-T07: Đóng phase

**Files:**
- Create: `docs/runbooks/aws-first-apply.md`
- Modify: `docs/dinh-chinh-dac-ta.md` (mở **Đ-33**: các chỗ ở "Lệch so với đặc tả" sau khi chủ dự án duyệt; lý do, bảng chỗ sửa), `docs/08-ha-tang-van-hanh.md` (bảng ECR hai repository; log container; Caddy `/actuator/health` và `handle_path`; bước 2 bootstrap; cảnh báo theo mức; gói phát hành), `docs/11-adr.md` nếu cần, `docs/plan/P03-ha-tang-aws-cicd.md` (85% → 90%, gốc `global/`, hai repository ECR, trạng thái), `docs/plan/P04-identity-settings.md` và `P07-…` (điểm cắm của `smoke.sh`: đăng nhập kiểm thử, `sos.hotline`, sự kiện tài xế giả), `AGENTS.md` và `CLAUDE.md` (dòng "Current state": P03 đã viết xong mã, chờ `apply`; lệnh mới; Đ-01…Đ-33), `docs/plan/README.md` (trạng thái P03)

`aws-first-apply.md` là danh sách việc **của chủ dự án**, theo thứ tự, mỗi mục có lệnh chép được:
1. Tài khoản AWS đứng tên khách; bật MFA.
2. Tạo bucket state (versioning, mã hoá, chặn truy cập công khai) và đặt biến `-backend-config`.
3. `terraform apply` cho `global/`; trỏ tên miền về `name_servers`; xác nhận email SNS (hai thư: `ap-southeast-1` và `us-east-1`).
4. `terraform plan` rồi `apply` cho `envs/staging`; ghi đầu ra.
5. Đặt năm tham số `SecureString` `/tms/staging/…` bằng `aws ssm put-parameter`.
6. Vào máy bằng Session Manager, chạy `bootstrap.sh` (lệnh chép sẵn); kiểm `docker`, CloudWatch agent.
7. GitHub: secret `AWS_STAGING_DEPLOY_ROLE_ARN`; biến `AWS_REGION`, `AWS_DEPLOY_ENABLED=true`; môi trường `production` có người duyệt; ba biến cho `prod`.
8. Merge một PR nhỏ, xem `main.yml` chạy; mở `https://<miền staging>/actuator/health`.
9. Lặp cho `prod` khi sẵn sàng; chạy `ops/restore-check` ở `staging`; điền thời gian vào bảng.

- [ ] **Step 1:** Kiểm từng ô "Tiêu chí ra phase" bằng bằng chứng theo bảng "Kiểm ở đâu"; ghi ô nào chờ chủ dự án.
- [ ] **Step 2:** Viết Đ-33 và sửa tab 8, file phase, `AGENTS.md`, `CLAUDE.md`; `git grep -n "85%"` trong file phase để chắc đã sửa.
- [ ] **Step 3:** Trạng thái P03 theo Lệch #10. `spec-reviewer`, `tms-done-check`; commit `docs(infra): P03-T07 runbook dựng AWS lần đầu, Đ-33, trạng thái P03 (ADR-10)`.

---

## Tiêu chí ra phase và cách kiểm

| Tiêu chí (file phase) | Agent kiểm được | Chỉ chủ dự án |
| --- | --- | --- |
| `terraform plan` sạch; `apply` `staging` | `fmt`, `validate`, `terraform test` xanh cho `global`, `staging`, `prod` trong CI | `plan` với tài khoản thật và `apply` |
| Merge vào `master` tự triển khai `staging`, `/actuator/health` UP qua HTTPS | `actionlint`, test shell của `deploy.sh`, `render-env.sh`, `smoke.sh`; ảnh ARM64 build được, `curl` có trong ảnh | Đặt biến GitHub, `AWS_DEPLOY_ENABLED=true`, merge, mở URL |
| Đã khôi phục thử một lần trên máy tạm, ghi thời gian | `restore-check --dry-run` và `restore.md` đầy đủ | Chạy thật, ghi bảng thời gian |

## Điểm chặn còn mở (đưa vào báo cáo cho chủ dự án)

- Duyệt các dòng **Có** ở "Lệch so với đặc tả": #2 hai kho ECR, #3 log `awslogs`, #5 giữ 2 full, #6 `staging` t4g.small, #10 trạng thái P03, #12 CSP `style-src` tạm.
- Tài khoản AWS đứng tên khách, tên miền (chốt ở M1), email nhận cảnh báo, người duyệt môi trường `production`: cần cho runbook, **không** chặn việc viết mã.
- Phiên bản Terraform, nhà cung cấp, action, ảnh Docker: tra và ghim lúc viết (cần mạng).
