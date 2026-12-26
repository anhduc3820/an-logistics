# 8. Hạ tầng, triển khai & vận hành

Hạ tầng mức A gồm một máy EC2 chạy Docker Compose, ba bucket S3 và các dịch vụ quản lý sẵn của AWS cho khoá bí mật, log và cảnh báo; chi phí ước tính 60–75 USD/tháng (kế hoạch, mục 8). Toàn bộ tài nguyên AWS khai báo bằng Terraform trong thư mục `infra/`, nên dựng lại từ đầu chỉ mất một lệnh.

## Môi trường

| Môi trường | Chạy ở đâu | Dữ liệu | Thời gian chạy |
| --- | --- | --- | --- |
| `local` | Máy lập trình: `docker compose -f infra/compose.local.yaml` (PostGIS, Redis, RustFS thay S3; Đ-30), ứng dụng chạy bằng `./mvnw spring-boot:run` hoặc từ IDE, Vite dev server | Dữ liệu mẫu sinh tự động | Khi cần |
| `staging` | EC2 t4g.small, cùng cấu trúc với chính thức; tham số bộ nhớ thấp hơn, đặt qua biến (Đ-33) | Dữ liệu giả + bản sao đã ẩn danh khi cần | 7:00–19:00 ngày làm việc (EventBridge Scheduler tắt/bật) |
| `production` | EC2 t4g.medium | Dữ liệu thật | Liên tục |

Hai môi trường trên AWS dùng chung một tài khoản AWS đứng tên khách hàng, tách bằng tag `env`, bucket riêng, IAM role riêng và đường dẫn tham số riêng (`/tms/staging/…`, `/tms/prod/…`).

## Tài nguyên AWS (ap-southeast-1)

| Tài nguyên | Cấu hình |
| --- | --- |
| Mạng | VPC riêng, một subnet public; Security Group chỉ mở 80 và 443. Không mở cổng 22: vào máy bằng SSM Session Manager |
| EC2 | Amazon Linux 2023 ARM64, IMDSv2 bắt buộc, EBS gp3 60 GB mã hoá, Elastic IP. IAM role chỉ được: đọc tham số `/tms/prod/*`, đọc/ghi đúng 3 bucket, đẩy log và số đo CloudWatch, kéo ảnh từ ECR |
| S3 `…-proofs` | Riêng tư, bật versioning, mã hoá SSE-S3, chặn truy cập công khai. Vòng đời: sang Standard-IA sau 90 ngày, xoá phiên bản cũ sau 30 ngày. CORS cho `PUT`, `GET` từ tên miền hệ thống (Đ-33). Tiền tố `exports/` chứa file xuất: xoá sau 7 ngày, phiên bản cũ sau 1 ngày (Đ-35). Profile `aws` luôn lưu tệp ở đây (`tms.storage.mode: s3`); `prod` với chế độ khác, hoặc thiếu tên bucket, thì ứng dụng không khởi động |
| S3 `…-static` | File bản đồ PMTiles, font, kiểu bản đồ. Chỉ tiền tố `basemap/` đọc công khai; CORS cho tên miền hệ thống. Gói phát hành nằm ở `releases/`, riêng tư, máy chủ chỉ đọc (Đ-33) |
| S3 `…-backups` | Kho pgBackRest, versioning, mã hoá; người dùng IAM thường không có quyền xoá (chính sách bucket `Deny`), phiên bản cũ giữ 30 ngày (Đ-33) |
| ECR | Hai repository: `tms-app` (tag là mã commit, giữ 20 ảnh gần nhất) và `tms-postgres` (PostGIS + pgBackRest, tag `18-3.6-<mã băm infra/postgres>`, giữ 10 ảnh); tag không ghi đè, dùng chung cho hai môi trường (Đ-33) |
| SSM Parameter Store | Mật khẩu cơ sở dữ liệu, mật khẩu Redis (`/tms/{env}/redis/password`, Đ-22), khoá VAPID, khoá APNs `.p8` cùng Key ID, Team ID, bundle id (`/tms/{env}/push/apns-*`, bật bằng `config/apns-enabled`, P23, Đ-55), khoá API bản đồ và thiết bị; loại SecureString, mức Standard (miễn phí) |
| Route 53 | Hosted zone cho tên miền, bản ghi A tới Elastic IP, health check `https://…/actuator/health` mỗi 30 giây |
| Amazon SES (ADR-28, Đ-47) | Gửi email cho khách hàng hợp đồng: identity theo tên miền của môi trường, DKIM (3 CNAME), MAIL FROM `mail.<tên miền>` có SPF, DMARC `p=none`; máy chỉ được `ses:SendEmail` từ địa chỉ của tên miền đó. Chủ dự án xin rời sandbox SES (Terraform không làm được) |
| CloudWatch | Log group 30 ngày, mỗi dịch vụ một nhóm `/tms/{env}/app`, `caddy`, `db`, `redis` (Đ-33), số đo từ CloudWatch agent và ứng dụng, cảnh báo gửi qua SNS tới email |
| AWS Budgets | Cảnh báo 80% và 100% mức ước tính hằng tháng: một ngân sách cả tài khoản (mặc định 75 USD, tính trước credit), Budgets gửi email trực tiếp (Đ-33) |
| Data Lifecycle Manager | Snapshot EBS hằng ngày 01:00 giờ Việt Nam, giữ 14 bản |

## Các container trên máy chủ

```yaml
# /opt/tms/compose.yaml (rút gọn)
services:
  caddy:
    image: caddy:2
    ports: ["80:80", "443:443"]
    volumes: [./Caddyfile:/etc/caddy/Caddyfile, ./web:/srv, caddy_data:/data]
  app:
    image: ${ECR}/tms-app:${APP_TAG}
    env_file: .env                       # sinh từ SSM khi triển khai, không commit (gồm DB_URL, REDIS_URL)
    environment:
      JAVA_TOOL_OPTIONS: "-Xmx768m -XX:+UseCompactObjectHeaders -XX:+ExitOnOutOfMemoryError"
    depends_on: [db, redis]
    healthcheck: {test: ["CMD", "curl", "-fs", "localhost:8080/actuator/health"], interval: 15s}
  db:
    image: ${ECR}/tms-postgres:${DB_IMAGE_TAG}   # PostGIS 3.6 + pgBackRest trên ảnh postgres:18; tag 18-3.6-<mã băm> (Đ-33)
    volumes: [pgdata:/var/lib/postgresql]   # ảnh PostgreSQL 18 giữ dữ liệu ở /var/lib/postgresql/18 (Đ-33)
    command: >
      postgres -c shared_buffers=1GB -c work_mem=16MB -c max_connections=50
               -c archive_mode=on -c archive_timeout=900
               -c archive_command='pgbackrest --stanza=tms archive-push %p'
  redis:                                 # chỉ làm cache và kênh tin (ADR-20); ảnh redis:8, ghim bản cụ thể (Đ-30)
    image: redis:8
    command: >
      redis-server --requirepass ${REDIS_PASSWORD}
                   --maxmemory 128mb --maxmemory-policy allkeys-lru
                   --save "" --appendonly no
    # không mở cổng ra ngoài; chỉ app gọi qua mạng nội bộ Docker
volumes: {pgdata: {}, caddy_data: {}}
```

```
# Caddyfile (rút gọn)
tms.example.vn {
  encode zstd gzip
  header {
    Strict-Transport-Security "max-age=31536000; includeSubDomains"
    X-Content-Type-Options nosniff
    Referrer-Policy strict-origin-when-cross-origin
    Permissions-Policy "camera=(self), geolocation=(self)"
  }
  request_header -Forwarded                    # ứng dụng tin header chuyển tiếp: bỏ header client gửi (Đ-33)
  request_header -X-Forwarded-Prefix           # tương tự -X-Forwarded-Port, -X-Forwarded-Ssl
  handle /api/*      { reverse_proxy app:8080 { flush_interval -1 } }   # -1 để SSE không bị đệm
  handle /p/*        { reverse_proxy app:8080 }                           # đường dẫn ảnh trong bảng kê (Đ-25)
  handle /t/*        { reverse_proxy app:8080 }                           # trang theo dõi đơn (Đ-47, đã thêm ở P22; không ghi mã vào log)
  handle /actuator/health { rewrite * /actuator/health?; reverse_proxy app:8080 }  # health check Route 53, bỏ query (Đ-33)
  handle /actuator/*      { respond 404 }
  redir /driver /driver/ 308
  handle_path /driver/* { root * /srv/driver; try_files {path} /index.html; file_server }   # bỏ tiền tố (Đ-33)
  handle             { root * /srv/admin;  try_files {path} /index.html; file_server }
}
```

Tên miền thật chốt ở M1. Web điều phối và ứng dụng tài xế là SPA React build thành file tĩnh (Vite, không render phía máy chủ, Đ-21), được chép vào `/opt/tms/web` mỗi lần triển khai; file `index.html` và `sw.js` đặt `Cache-Control: no-cache`, các file có mã băm trong tên đặt cache 1 năm.

**Thời hạn và số kết nối (ENG-602, `application.yaml`):** một dịch vụ chậm không được giữ hết kết nối cơ sở dữ liệu. Hết hạn khi đang xử lý lô sự kiện tài xế là lỗi tạm thời: ứng dụng nhận `503` và gửi lại sau (Đ-61).

| Tài nguyên | Giới hạn |
| --- | --- |
| Mở kết nối tới S3 | 2 giây |
| Hỏi thông tin tệp, xoá, đọc và ghi ảnh bằng chứng (tối đa 2 MB) | 10 giây cho cả lời gọi, gồm thử lại |
| Đọc và ghi tệp xuất, giấy tờ | 60 giây cho cả lời gọi, gồm thử lại |
| Số lần gọi S3 | 2 |
| Bể kết nối PostgreSQL của ứng dụng | 20 trên 50 (`max_connections`); chờ kết nối tối đa 5 giây |
| Web điều phối chờ máy chủ trả lời (`lib/timeLimit.ts`, Đ-76) | Đọc 30 giây; ghi và tải PDF 75 giây, phải dài hơn hạn của kho tệp ở trên; tải ảnh 120 giây |

## Quy trình CI/CD

GitHub Actions, xác thực với AWS bằng OIDC (không lưu khoá AWS trong GitHub). Nhánh `master` (Đ-30) luôn triển khai được; mọi thay đổi đi qua pull request.

**Khi mở pull request** (chạy song song, tất cả phải xanh mới được merge):

1. Backend: `actions/setup-java` (Corretto 25, cache Maven), `./mvnw -B verify` — biên dịch, kiểm thử đơn vị (Surefire), kiểm thử tích hợp với PostGIS và Redis thật (Testcontainers, Failsafe), kiểm tra ranh giới phân hệ (Modulith) và quy tắc ArchUnit, `spotless:check`, độ phủ kiểm thử của `domain/` (JaCoCo), sinh `openapi.yaml` (Đ-21).
2. Frontend: `pnpm verify` trong `frontend/` (lần lượt `pnpm -r lint`, `typecheck`, `test`, `build` cho mọi package; Đ-30).
3. Hợp đồng API: so `openapi.yaml` vừa sinh với bản trong repo (`git diff --exit-code`); có thay đổi phá vỡ trong `v1` (dò bằng `oasdiff`) thì lỗi.
4. Bảo mật: gitleaks, Semgrep, Trivy quét phụ thuộc.
5. Kiểm thử giao diện Playwright cho các luồng chính (tab 9), chạy trên môi trường Compose dựng trong CI.

**Khi merge vào `master`:**

1. `./mvnw -B -DskipTests package` tạo JAR, rồi build ảnh Docker ARM64 (`docker buildx`, base `amazoncorretto:25-al2023-headless`) chép JAR vào ảnh, gắn tag là mã commit, Trivy quét ảnh, đẩy lên ECR. Build hai ứng dụng giao diện thành gói file tĩnh.
2. Đóng gói phát hành (file tĩnh, `compose.yaml`, `Caddyfile`, script) lên `s3://<bucket static>/releases/<mã commit>/`, rồi triển khai `staging` qua SSM Run Command: `deploy.sh` tải gói, sinh `.env` từ SSM, `docker compose pull && docker compose up -d`, kiểm đường sao lưu, đổi file tĩnh. Flyway chạy khi ứng dụng khởi động. Máy `staging` đang tắt thì workflow bật rồi tắt lại (Đ-33).
3. Kiểm tra nhanh sau triển khai: `/actuator/health`, đăng nhập bằng tài khoản kiểm thử, mở màn hình điều phối, gửi một sự kiện tài xế giả, tải một ảnh thử lên S3 bằng địa chỉ ký sẵn, xuất và tải một file Excel không có đơn nào; cảnh báo nếu tham số `sos.hotline` còn trống (Đ-19). Trước P04 chỉ kiểm `/actuator/health` (Đ-33).

**Triển khai chính thức:**

1. Gắn tag phiên bản `vX.Y.Z` trên commit đã chạy ổn trên `staging`.
2. Workflow `deploy-prod` dừng chờ duyệt tay (GitHub Environments) và chỉ chạy trong khung bảo trì 03:00–06:00 (sau ca đêm kết thúc 02:00, trước ca ngày 08:00; Đ-56). Ngoại lệ: bản vá lỗi nghiêm trọng, chạy tay kèm lý do. Cách làm ở `docs/runbooks/deploy.md` (Đ-33).
3. Chụp snapshot EBS trước khi triển khai, rồi triển khai như `staging` với đúng tag ảnh đã kiểm thử (không build lại).
4. Gián đoạn khi khởi động lại khoảng 20–40 giây; ứng dụng tài xế vẫn lưu thao tác trong hàng chờ nên không mất dữ liệu.

**Vỏ ứng dụng tài xế cho kho ứng dụng (P23, ADR-27):** workflow `android-release` (tag `driver-android-vX.Y.Z`) build `.aab` đã ký bằng Bubblewrap; chưa nạp bí mật thì thoát với thông báo, không đỏ. Bí mật GitHub: `ANDROID_KEYSTORE_B64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_PASSWORD`; biến kho `ANDROID_KEY_ALIAS`, `ANDROID_PACKAGE`, `ANDROID_RELEASE_DOMAIN`. Caddy phục vụ `/.well-known/assetlinks.json` từ `TMS_ANDROID_PACKAGE` và `TMS_ANDROID_SHA256` (SSM `config/android-package`, `config/android-sha256`; chưa đặt thì 404). Job iOS (macOS, TestFlight, tag `driver-ios-vX.Y.Z`) chưa có; runner macOS tính phí theo phút nên ghi vào kế hoạch chi phí trước khi bật. Cách phát hành: `docs/runbooks/phat-hanh-app-tai-xe.md`.

**Quay lại bản cũ:** triển khai lại tag ảnh trước đó. Vì migration luôn theo kiểu hai bước (tab 3), bản cũ chạy được trên cơ sở dữ liệu mới; chỉ khôi phục snapshot khi migration làm hỏng dữ liệu.

## Sao lưu và khôi phục

Mục tiêu: mất tối đa 15 phút dữ liệu (RPO) và chạy lại trong 4 giờ (RTO).

| Lớp | Cách làm | Giữ |
| --- | --- | --- |
| Nhật ký giao dịch (WAL) | pgBackRest đẩy lên S3 mỗi khi đầy một file hoặc tối đa 15 phút (`archive_timeout=900`) | Theo 2 bản full gần nhất: khôi phục theo thời điểm 7–14 ngày (ADR-26) |
| Bản đầy đủ / chênh lệch | Full chủ nhật 03:30, differential các ngày khác 03:30 (Đ-33, Đ-56) (hẹn giờ systemd, chạy bù khi máy vừa bật; Đ-33) | 2 bản full gần nhất |
| Snapshot ổ đĩa | Data Lifecycle Manager 01:00 hằng ngày; thêm một bản trước mỗi lần triển khai chính thức, do `deploy-prod` tạo và tự dọn (Đ-33) | 14 bản mỗi loại |
| Ảnh trên S3 | Versioning của bucket | Phiên bản cũ 30 ngày |
| Hạ tầng | Terraform trong repo; cấu hình máy bằng script `infra/bootstrap.sh` | Theo Git |

Redis không cần sao lưu: nó không lưu xuống đĩa và chỉ giữ cache, mất đi thì ứng dụng tự đọc lại từ PostgreSQL (ADR-20).

Quy trình dựng lại khi máy chủ hỏng (ghi chi tiết trong `docs/runbooks/restore.md`):

1. `terraform apply` tạo EC2 mới cùng Elastic IP (khoảng 10 phút).
2. `bootstrap.sh` cài Docker, Compose, CloudWatch agent, cho Docker lấy ảnh ECR bằng vai trò máy và kéo sẵn `caddy`, `redis` và `tms-postgres` (khi được cho biết tag); ảnh `tms-app` do lần triển khai đầu kéo (khoảng 10 phút, Đ-33).
3. `pgbackrest restore` từ S3 tới thời điểm mới nhất (dưới 30 phút với dữ liệu năm đầu).
4. Chạy ứng dụng, kiểm tra nhanh, báo điều phối. Tài xế mở lại ứng dụng để gửi các thao tác còn trong hàng chờ.

Khôi phục thử trên một máy tạm trước khi vận hành chính thức và mỗi quý một lần; ghi thời gian thực tế vào báo cáo vận hành.

## Giám sát và cảnh báo

Ứng dụng ghi log JSON (kèm `requestId`, `userId`, không chứa dữ liệu cá nhân) ra stdout; log driver `awslogs` của Docker (chế độ `non-blocking`) đẩy lên CloudWatch Logs, CloudWatch agent chỉ gửi số đo máy (Đ-33). Số đo nghiệp vụ qua Micrometer, chỉ đẩy vài chỉ số cần cảnh báo để giữ chi phí CloudWatch thấp: máy chủ AWS đẩy riêng số đo `tms.*` mỗi phút vào namespace `TMS/App`, chiều `env` (Đ-33).

| Cảnh báo | Ngưỡng | Mức |
| --- | --- | --- |
| Health check Route 53 lỗi | 2 lần liên tiếp (1 phút) | Nghiêm trọng |
| Tỷ lệ lỗi 5xx | > 2% trong 5 phút | Cao |
| Đĩa | > 80% | Cao |
| Bộ nhớ | > 90% trong 10 phút | Cao |
| Đẩy WAL lỗi hoặc chưa đẩy | > 30 phút không có bản mới | Nghiêm trọng |
| Sao lưu full hoặc differential thất bại | Một lần chạy lỗi hoặc quá giờ (Đ-33) | Cao |
| Sự kiện nghiệp vụ xử lý lỗi | Có bản ghi `FAILED` quá 10 phút | Cao |
| Nguồn vị trí thiết bị | Không có dữ liệu mới 15 phút trong giờ chạy | Cao |
| Đồng bộ từ tài xế | Tỷ lệ sự kiện `REJECTED` > 1% trong 1 giờ (đếm bằng Micrometer, vì `REJECTED` không lưu trong DB, Đ-02) | Cao |
| Redis | Không kết nối được > 5 phút (Đ-22) | Cao |
| Việc dọn dữ liệu quá hạn | Không chạy thành công trong 48 giờ (số đo `tms.cleanup.runs`; chỉ `prod`, vì `staging` tắt ban đêm) | Thường |
| Dữ liệu lệch giữa các phân hệ | Một kiểm tra 04:30 tìm thấy bản ghi lệch (số đo `tms.consistency.violations`, mỗi `check` một cảnh báo; mã bản ghi ở log ứng dụng, dòng `Consistency check`). Khởi động lại ứng dụng thì số đo mất tới lần kiểm sau | Cao |
| Kiểm tra nhất quán | Không chạy trọn vẹn trong 48 giờ (số đo `tms.consistency.runs`; chỉ `prod`) | Thường |
| Chi phí AWS | 80% và 100% mức ước tính | Thường |

Cảnh báo gửi email qua SNS tới người vận hành (cảnh báo health check qua một kênh SNS riêng ở `us-east-1`, nơi duy nhất có số đo của Route 53). `staging` tắt ban đêm nên không có cảnh báo health check, đẩy WAL, việc dọn dữ liệu và việc kiểm tra nhất quán không chạy (Đ-33); việc 04:30 cũng không chạy ở đó nếu không mở máy qua giờ này. Thời gian phản hồi theo mức độ lỗi trong cam kết bảo hành (kế hoạch, mục 13.1). Health indicator của Redis không làm `/actuator/health` chuyển sang DOWN, vì ứng dụng vẫn chạy đúng khi mất Redis.

## Báo cáo vận hành hằng tháng

Script `ops/monthly-report` chạy ngày 1 hằng tháng, gom số liệu tự động thành bản nháp để người vận hành bổ sung nhận xét và gửi khách trong 5 ngày làm việc đầu tháng (kế hoạch, mục 8.4).

| Phần | Nguồn số liệu |
| --- | --- |
| Chi phí AWS theo dịch vụ, so với ước tính và tháng trước | Cost Explorer API |
| Khả dụng ngoài khung bảo trì 03:00–06:00, sự cố | Route 53 health check, sổ sự cố |
| Sao lưu, lần khôi phục thử gần nhất | `pgbackrest info`, sổ vận hành |
| Dung lượng cơ sở dữ liệu, ảnh, ổ đĩa, dự báo | `pg_database_size`, S3 Storage Lens cơ bản, CloudWatch |
| Bản vá đã cài, cảnh báo bảo mật | Dependabot, lịch sử triển khai |
| Số chuyến, tài xế hoạt động, tỷ lệ đồng bộ, nhập bù, độ đầy đủ vị trí | Truy vấn schema `reporting` |

## Nâng cấp từ mức A lên mức B

1. Tạo RDS PostgreSQL 18 Single-AZ (db.t4g.small hoặc medium tuỳ dung lượng), bật PostGIS.
2. Chạy thử: khôi phục bản sao lưu mới nhất vào RDS bằng `pg_dump`/`pg_restore`, trỏ `staging` vào, chạy toàn bộ kiểm thử.
3. Ngày chuyển (ngoài giờ vận hành): dừng ứng dụng, `pg_dump` lần cuối, `pg_restore` vào RDS, đổi `DB_URL` trong SSM, khởi động lại. Dự kiến dưới 1 giờ với dữ liệu năm đầu.
4. Gỡ container `db` và pgBackRest khỏi máy chủ; sao lưu chuyển sang cơ chế tự động của RDS (point-in-time restore).

Không dòng mã ứng dụng nào thay đổi, vì ứng dụng chỉ biết `DB_URL`. Lên mức C thì thêm máy chủ ứng dụng sau ALB, RDS Multi-AZ và chuyển Redis sang Amazon ElastiCache (engine Valkey hoặc Redis OSS) bằng cách đổi `REDIS_URL`; cache, tin SSE và watcher Casbin đã đi qua Redis từ mức A nên không phải sửa mã (Đ-22).
