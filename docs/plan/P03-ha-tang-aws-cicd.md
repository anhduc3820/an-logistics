# P03 · Hạ tầng AWS, triển khai, sao lưu, giám sát

> Đợt 0 · Mốc M2 (cuối tuần 4) · Chức năng: – · Cần xong trước: P00 (chạy song song với P01, P02) · Nhánh gợi ý: `chore/P03-*`

## Mục tiêu

Có `staging` chạy đúng cấu trúc mức A để mỗi đợt demo được, có đường triển khai `production` có duyệt tay, có sao lưu đạt RPO 15 phút / RTO 4 giờ và cảnh báo cơ bản.

**Ràng buộc với agent:** agent viết Terraform, Compose, workflow và script; agent chỉ chạy `terraform fmt`, `validate`, `plan`. Mọi `terraform apply`, tạo tài nguyên tốn tiền, đặt khoá bí mật vào SSM, hay cấu hình tài khoản AWS/GitHub là **chủ dự án làm** (hoặc agent làm sau khi được đồng ý rõ ràng từng lần).

## Đọc trước (bắt buộc)

- `docs/08-ha-tang-van-hanh.md` toàn bộ
- `docs/adr/ADR-10-mot-ec2-docker-compose-terraform.md`, `ADR-11-sao-luu-pgbackrest.md`, `ADR-20-redis-cache-va-kenh-tin.md`
- `docs/01-kien-truc.md` § Ngân sách bộ nhớ trên máy chủ mức A
- `docs/07-bao-mat.md` § Bảo mật ứng dụng (header, khoá bí mật trong SSM, Trivy, gitleaks)
- `docs/06-tich-hop-ben-ngoai.md` § Nền bản đồ (bucket `…-static`, CORS)

## Task

### P03-T01 · Terraform mức A

- `infra/terraform/`: module dùng chung cho `staging` và `production` (tag `env`, đường dẫn tham số `/tms/{env}/…`). Tài nguyên đúng bảng § Tài nguyên AWS: VPC + subnet public, Security Group chỉ 80/443 (không 22, vào bằng SSM Session Manager), EC2 Amazon Linux 2023 ARM64 (t4g.small staging, t4g.medium production), IMDSv2, EBS gp3 60 GB mã hoá, Elastic IP, IAM role tối thiểu, 3 bucket S3 với chính sách và vòng đời như bảng, ECR `tms-app` giữ 20 ảnh và `tms-postgres` (Đ-33), Route 53 + health check, CloudWatch log group 30 ngày, SNS email, AWS Budgets 80%/100%, Data Lifecycle Manager 01:00 giữ 14 bản, EventBridge Scheduler tắt/bật `staging` 7:00–19:00 ngày làm việc.
- Tài nguyên dùng chung (hosted zone, ECR, OIDC, ngân sách) ở gốc `infra/terraform/global/`.
- State Terraform trên S3 + khoá (ghi rõ trong README infra).
- Xong khi: `terraform validate` và `terraform plan` sạch cho cả hai môi trường.

### P03-T02 · Compose máy chủ, Caddy, ảnh PostgreSQL

- `infra/compose.yaml` theo tab 8 § Các container (Caddy, app, db, redis; Redis `--save "" --appendonly no`, có mật khẩu, không mở cổng).
- `infra/Caddyfile`: các `handle` như tab 8 (SSE `flush_interval -1`, `/p/*`, `/driver/*`, `/`), header bảo mật ở tab 7 kèm `Content-Security-Policy` chặt (nguồn của hệ thống và bucket bản đồ), `Cache-Control: no-cache` cho `index.html` và `sw.js`, cache 1 năm cho file có mã băm.
- `infra/postgres/Dockerfile`: ảnh `postgres:18` chính thức + PostGIS 3.6, pgBackRest (Đ-33); tham số `shared_buffers=1GB`, `work_mem=16MB`, `max_connections=50`, `archive_timeout=900`.
- `infra/bootstrap.sh`: cài Docker, CloudWatch agent, kéo sẵn ảnh không đổi theo bản (Đ-33).

### P03-T03 · Triển khai `staging` khi merge

- `backend/Dockerfile` ARM64, base `amazoncorretto:25-al2023-headless`, `JAVA_TOOL_OPTIONS` như tab 8.
- `.github/dependabot.yml`: thêm hệ `docker` cho `/backend` và `/infra/postgres` (P00 mới có `docker-compose` cho `/infra` vì chưa có Dockerfile).
- `.github/workflows/main.yml`: OIDC tới AWS (không lưu khoá); `./mvnw -B -DskipTests package`; `docker buildx` ARM64, tag = mã commit; Trivy quét ảnh; đẩy ECR; build hai SPA; SSM Run Command chép file tĩnh, sinh `.env` từ SSM, `docker compose pull && up -d`.
- Kiểm tra nhanh sau triển khai: `/actuator/health`, đăng nhập tài khoản kiểm thử (bật sau P04), cảnh báo nếu `sos.hotline` trống.

### P03-T04 · Triển khai `production`

- `.github/workflows/deploy-prod.yml`: chạy theo tag `vX.Y.Z`, GitHub Environment có duyệt tay, chỉ trong khung 22:00–05:00 (có cờ vượt cho bản vá nghiêm trọng), chụp snapshot EBS trước, triển khai đúng tag ảnh đã chạy ở `staging` (không build lại).

### P03-T05 · Sao lưu và khôi phục

- Cấu hình pgBackRest: WAL lên S3, full chủ nhật 02:00, differential các ngày khác, giữ 2 bản full và WAL của chúng, khôi phục theo thời điểm 7–14 ngày (ADR-26).
- `docs/runbooks/restore.md` theo 4 bước ở tab 8 § Sao lưu và khôi phục; `ops/restore-check` dựng máy tạm, khôi phục, đo thời gian.

### P03-T06 · Giám sát và cảnh báo

- Log JSON ra stdout (đã có từ P01-T03) → log driver `awslogs`, CloudWatch agent chỉ gửi số đo máy (Đ-33); Micrometer chỉ đẩy các số đo cần cảnh báo ở tab 8 § Giám sát và cảnh báo; cảnh báo qua SNS.
- Số đo: sự kiện outbox `FAILED` sau 10 lần (P01-T05), việc dọn dữ liệu không chạy (P17), bộ nhớ > 90% trong 10 phút (tab 8).

## Tiêu chí ra phase

- [ ] `terraform plan` sạch; chủ dự án đã `apply` `staging`.
- [ ] Merge vào nhánh chính tự triển khai `staging`, `/actuator/health` `UP` qua HTTPS.
- [ ] Đã khôi phục thử một lần trên máy tạm, ghi thời gian.

## Trạng thái (2026-12-02)

Mã của T01…T07 đã viết, CI của PR kiểm được phần không cần AWS; các PR #25…#43 đã merge vào `master`. Ba ô trên còn trống vì là việc của chủ dự án, theo `docs/runbooks/aws-first-apply.md`.

## Điểm chặn / câu hỏi

- ~~Trivy chặn ảnh `tms-postgres`~~: đã chốt chỉ chặn lỗ hổng đã có bản vá cho riêng ảnh này (tab 7, Đ-33).
- ~~Bản sao lưu full hoặc differential thất bại chưa có cảnh báo~~: đã thêm theo đề xuất của phiên điều phối, chủ dự án chưa xác nhận và đổi được (Đ-33).
- ~~`/actuator/health` công khai, chưa giới hạn tần suất~~: tạm chấp nhận rủi ro, kết quả đệm 10 giây, theo đề xuất của phiên điều phối, chủ dự án chưa xác nhận và đổi được (Đ-33).
- Cần chủ dự án: tài khoản AWS đứng tên khách, tên miền (chốt ở M1), GitHub OIDC role, địa chỉ email nhận cảnh báo.
- ~~Ảnh `redis` hay `valkey`~~: đã chốt `redis:8` (Đ-30); `compose.yaml` trên EC2 ghim cùng bản với `compose.local.yaml`.

## Việc còn mở

- Bản ghi trong `shared.event_publication` mà lớp sự kiện đã bị đổi tên hoặc xoá có thể làm nghẽn việc phát lại (phiên điều phối nêu, chưa kiểm chứng). Chưa sửa; đổi tên hay xoá một sự kiện thì phải xử lý các bản ghi còn tồn trước.
- Cảnh báo sao lưu chỉ báo lần chạy lỗi; hẹn giờ không chạy lần nào (máy tắt, timer bị tắt) thì không có thư.
