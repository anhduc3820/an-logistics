# TMS – An Logistics Vina

Hệ thống Quản lý & Điều phối Vận tải cho đội 20–30 xe tải. Mã nguồn gồm máy chủ Java (modular monolith), web điều phối và ứng dụng tài xế (PWA).

- Đặc tả (nguồn đúng khi viết mã): [`docs/`](docs/00-tong-quan.md), đính chính ở [`docs/dinh-chinh-dac-ta.md`](docs/dinh-chinh-dac-ta.md), quyết định kỹ thuật ở [`docs/adr/`](docs/adr/README.md).
- Kế hoạch 18 phase: [`docs/plan/`](docs/plan/README.md).
- Quy tắc ngắn cho người và AI agent: [`AGENTS.md`](AGENTS.md).
- Vỏ native của ứng dụng tài xế (sau phát hành, ADR-27): [`mobile/android/`](mobile/android/README.md) (TWA), `mobile/ios/` (Capacitor, chưa làm).

## Cần cài

| Công cụ | Phiên bản |
| --- | --- |
| Amazon Corretto (JDK) | 25 |
| Docker Desktop, hoặc Docker Engine + Compose | bản mới |
| Node.js | ≥ 22.22.2 |
| pnpm | 12.23.0 (`npm i -g pnpm@12.23.0`) |

Không cần cài Maven: dùng `backend/mvnw` (Maven 3.9.16).

## Chạy trên máy

```powershell
# 1. Biến môi trường cục bộ: chép rồi đổi mật khẩu
Copy-Item infra/.env.example infra/.env

# 2. PostGIS, Redis, RustFS (thay S3) và bucket tms-local-proofs, tms-local-static
docker compose -f infra/compose.local.yaml --env-file infra/.env up -d

# 3. Máy chủ: nạp biến từ infra/.env vào shell rồi chạy profile local
Get-Content infra/.env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k, $v = $_ -split '=', 2; Set-Item "env:$k" $v }
cd backend; ./mvnw spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC"
# -Duser.timezone=UTC: Windows đặt múi giờ JVM là Asia/Saigon, PostgreSQL trong ảnh không nhận tên này
# kiểm: http://localhost:8080/actuator/health trả {"status":"UP"}

# 4. Giao diện (cửa sổ khác)
cd frontend; pnpm i
pnpm dev:admin    # web điều phối
pnpm dev:driver   # ứng dụng tài xế, đường dẫn /driver/
```

Máy chủ Vite chuyển `/api` (web điều phối thêm `/p/`, `/t/`) sang `http://localhost:8080`, nên cần chạy bước 3 trước.

Trên Linux/macOS: `set -a; . infra/.env; set +a` thay cho dòng `Get-Content` ở bước 3.

> Đã chạy thử ngày 2026-12-16 trên Windows với Docker Engine trong WSL (`wsl -- docker compose …`). Lỗi còn lại khi chạy local xem `docs/kiem-thu/`.

## Bật và tắt backend, frontend bằng script

Cần trước: `infra/.env`, hạ tầng (PostGIS, Redis, S3) đang chạy, JDK 25 ở `JAVA_HOME`, `pnpm i` trong `frontend/`. Script chạy ở nền; log và PID nằm trong `scripts/logs/`.

| Việc | Windows (PowerShell) | Linux |
| --- | --- | --- |
| Bật backend (cổng 8080) | `.\scripts\start-be.ps1` | `bash scripts/start-be.sh` |
| Tắt backend | `.\scripts\stop-be.ps1` | `bash scripts/stop-be.sh` |
| Bật web điều phối (5173) và app tài xế (5174) | `.\scripts\start-fe.ps1` | `bash scripts/start-fe.sh` |
| Tắt frontend | `.\scripts\stop-fe.ps1` | `bash scripts/stop-fe.sh` |

Script chỉ tắt tiến trình do chính nó bật.

## Chạy bằng IntelliJ IDEA (Ultimate)

Cấu hình Run dùng chung nằm trong `.run/`, mở thư mục gốc của repo là thấy. Cần trước: `infra/.env`, `pnpm i` trong `frontend/`, Docker Engine trong WSL (các script ở `infra/local/` gọi `wsl -- docker compose`), và dự án Maven `backend/pom.xml` đã được IDE nạp.

| Cấu hình | Việc làm |
| --- | --- |
| Chạy toàn bộ (local) | Backend, web điều phối (cổng 5173), app tài xế (cổng 5174, `/driver/`) |
| Backend (local) | Bật hạ tầng trước, rồi chạy profile `local` với biến đọc từ `infra/.env`; debug được |
| Web điều phối, App tài xế | Máy chủ Vite |
| Hạ tầng: bật / dừng | PostGIS, Redis, RustFS; dừng thì dữ liệu vẫn giữ |
| Nạp dữ liệu demo | `ops/seed`; chạy sau khi backend đã lên lần đầu, quyền có hiệu lực sau tối đa 60 giây |
| Kiểm tra BE (bỏ IT), Kiểm tra FE | `./mvnw verify -DskipITs`, `pnpm verify` |

Trên máy, cổng 5173 và 5174 dùng chung cookie (cùng `localhost`): đăng nhập tài xế sẽ thay phiên quản trị trong cùng trình duyệt. Muốn mở cả hai thì dùng thêm cửa sổ ẩn danh hoặc một trình duyệt khác.

## Kiểm thử

| Phần | Lệnh | Gồm |
| --- | --- | --- |
| Máy chủ | `cd backend && ./mvnw verify` | Kiểm thử đơn vị (Surefire), kiểm thử tích hợp `*IT` trên PostGIS và Redis thật qua Testcontainers (Failsafe, **cần Docker**), Spotless, JaCoCo `domain/` ≥ 90% |
| Định dạng Java | `cd backend && ./mvnw spotless:apply` | palantir-java-format |
| Giao diện | `cd frontend && pnpm verify` | Lần lượt `pnpm -r lint`, `typecheck`, `test`, `build`; mỗi app ra `dist/` tĩnh |

Chưa có Docker thì `./mvnw verify -DskipITs` bỏ riêng kiểm thử tích hợp (`*IT`, cần Docker) và chạy phần còn lại; CI vẫn chạy đủ.

Trước mỗi commit, lefthook chạy ESLint và Prettier trên file giao diện đã stage (hook được cài khi `pnpm i` trong `frontend/`).

## Quy trình

- Nhánh chính là `master`. Mỗi task một nhánh ngắn (`feat/DSP-02-assign-checks`, `chore/P01-outbox`) và một pull request; CI ở `.github/workflows/pr.yml` phải xanh.
- Commit theo Conventional Commits có mã chức năng hoặc BR: `feat(dispatch): DSP-02 chặn gán xe quá tải (BR-07)`.
