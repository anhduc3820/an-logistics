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
cd backend; ./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
# kiểm: http://localhost:8080/actuator/health trả {"status":"UP"}

# 4. Giao diện (cửa sổ khác)
cd frontend; pnpm i
pnpm dev:admin    # web điều phối
pnpm dev:driver   # ứng dụng tài xế, đường dẫn /driver/
```

Trên Linux/macOS: `set -a; . infra/.env; set +a` thay cho dòng `Get-Content` ở bước 3.

> Bước 2 và 3 chưa được chạy thử trên máy phát triển (máy chưa có Docker lúc dựng khung, 2026-11-28). Gặp lỗi thì sửa file và cập nhật lại mục này.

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
