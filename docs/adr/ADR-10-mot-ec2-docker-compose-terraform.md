# ADR-10: Một máy EC2 t4g.medium chạy Docker Compose (mức A), hạ tầng khai báo bằng Terraform

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27). ADR-19 và ADR-20 (2026-11-26) bổ sung thành phần chạy trên máy này
- **Thay thế:** –
- **Liên quan:** ADR-02, ADR-03, ADR-11, ADR-19 (Caddy phục vụ SPA), ADR-20 (container Redis) · Đ-22 · tab 1, tab 8

## Bối cảnh

- Quy mô: 20–30 xe, ≤ 60 tài xế, ≤ 15 người dùng web, ≤ 300 chuyến/ngày.
- Ngân sách vận hành thấp; một người vận hành; khách hàng sở hữu tài khoản AWS.
- Mục tiêu: RPO 15 phút, RTO 4 giờ (ADR-11), khả dụng trong khung 5:00–22:00.
- Phải có đường lên cao hơn (RDS, nhiều máy chủ) mà không sửa mã.

## Quyết định

- **Mức A:** một EC2 **t4g.medium** (ARM64, 4 GB RAM), Amazon Linux 2023, vùng `ap-southeast-1`, chạy **Docker Compose** với các container:
  - `caddy`: HTTPS, phục vụ hai SPA tĩnh, chuyển `/api/*` và `/p/*` vào ứng dụng (ADR-19);
  - `app`: ứng dụng Spring Boot;
  - `db`: PostgreSQL + PostGIS + pgBackRest;
  - `redis`: cache và kênh tin, không lưu xuống đĩa (ADR-20).
- Ba bucket S3: `…-proofs`, `…-static`, `…-backups`. Khoá bí mật trong SSM Parameter Store. Log và cảnh báo qua CloudWatch.
- Không mở cổng 22: vào máy bằng SSM Session Manager. Security Group chỉ mở 80 và 443.
- **Terraform** trong `infra/` khai báo toàn bộ tài nguyên AWS; `infra/bootstrap.sh` cấu hình máy.
- **Staging:** EC2 t4g.small cùng cấu trúc, chỉ chạy 7:00–19:00 ngày làm việc.
- Ngân sách bộ nhớ trên mức A ở tab 1 (còn khoảng 0,65 GB dự phòng sau khi thêm Redis).
- Ứng dụng không trạng thái trong tiến trình (tab 1, nguyên tắc 6), để lên mức B, C chỉ cần đổi cấu hình.

## Phương án đã xem xét

- **ECS Fargate:** không phải quản máy. Nhưng chi phí cao hơn; vẫn cần RDS; nhiều khái niệm phải vận hành.
- **Kubernetes (EKS):** chuẩn công nghiệp. Nhưng riêng phí điều khiển đã vượt ngân sách; quá phức tạp cho một người.
- **RDS ngay từ đầu:** sao lưu và vá tự động. Nhưng chi phí tăng đáng kể so với tổng ngân sách; chưa cần ở quy mô này.

## Hệ quả

- Chi phí ước tính 60–75 USD/tháng (kế hoạch, mục 8).
- Một máy là một điểm hỏng: chấp nhận vì có RTO 4 giờ và quy trình dựng lại bằng Terraform + pgBackRest (ADR-11). Phải khôi phục thử mỗi quý.
- Triển khai có gián đoạn 20–40 giây khi khởi động lại; ứng dụng tài xế vẫn lưu thao tác trong hàng chờ.
- **Lộ trình:**
  - mức B: PostgreSQL lên RDS, đổi `DB_URL`;
  - mức C: RDS Multi-AZ, 2 máy chủ ứng dụng sau ALB, Redis sang ElastiCache, đổi `REDIS_URL`.

## Xem lại khi

- Sau 6–12 tháng, hoặc khi bàn giao vận hành cho bên khác: lên mức B.
- Bộ nhớ thường xuyên trên 85% hoặc cơ sở dữ liệu vượt 20 GB: lên mức B.
- Cần dự phòng cao hoặc mở cho khách bên ngoài: lên mức C.
- Bắt buộc đặt dữ liệu tại Việt Nam: đổi nhà cung cấp hạ tầng (phần mềm giữ nguyên nhờ Docker và PostgreSQL chuẩn).

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: Caddy phục vụ SPA tĩnh và `/p/*` (ADR-19, Đ-25); thêm container Redis và sửa ngân sách bộ nhớ (ADR-20, Đ-22).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
