# TMS – An Logistics Vina

Hệ thống Quản lý & Điều phối Vận tải cho đội xe tải của An Logistics Vina (hiện 7 xe, thiết kế dư tới 20–30 xe). Gồm máy chủ Java (modular monolith), web điều phối và ứng dụng tài xế (PWA, chạy được khi mất mạng).

| Thành phần | Công nghệ | Địa chỉ khi chạy trên máy |
| --- | --- | --- |
| Backend (`backend/`) | Java 25, Spring Boot 4.1, Spring Modulith | `http://localhost:8080` |
| Web điều phối (`frontend/apps/admin`) | React 19, Vite 8, Ant Design 6 | `http://localhost:5173/` |
| App tài xế (`frontend/apps/driver`) | React 19, PWA | `http://localhost:5174/driver/` |
| Dữ liệu | PostgreSQL 18 + PostGIS, Redis, RustFS (thay S3) | cổng 5432, 6379, 9000 |

## Cấu trúc thư mục

| Đường dẫn | Nội dung |
| --- | --- |
| `backend/` | Một module Maven, 14 phân hệ dưới `vn.anlogistics.tms` |
| `frontend/` | pnpm workspace: `apps/`, `packages/` (`api-client`, `domain`, `ui`), `e2e/` (Playwright) |
| `api/openapi.yaml` | Hợp đồng API, sinh từ backend |
| `infra/` | Compose cục bộ và máy chủ, Terraform, CI ([`infra/README.md`](infra/README.md)) |
| `ops/` | Dữ liệu demo (`seed/`), đo hiệu năng, kiểm khôi phục |
| `scripts/` | Bật và tắt backend, frontend |
| `mobile/android/` | Vỏ TWA của app tài xế ([hướng dẫn](mobile/android/README.md), ADR-27); vỏ iOS chưa làm |
| `docs/` | Đặc tả, kế hoạch, ADR, hướng dẫn, runbook |

## Cần cài

| Công cụ | Phiên bản | Ghi chú |
| --- | --- | --- |
| Amazon Corretto (JDK) | 25 | Đặt `JAVA_HOME` trỏ vào đây |
| Docker | Docker Desktop, hoặc Docker Engine + Compose | Trên Windows dùng được Docker Engine trong WSL |
| Node.js | ≥ 22.22.2 | |
| pnpm | 12.23.0 | `npm i -g pnpm@12.23.0` |

Không cần cài Maven: dùng `backend/mvnw`.

## Chạy trên máy

Các lệnh chạy ở thư mục gốc của repo.

### 1. Chuẩn bị (một lần)

Windows:

```powershell
Copy-Item infra/.env.example infra/.env
```

Linux:

```bash
cp infra/.env.example infra/.env
```

Đổi các mật khẩu `change-me-*` trong `infra/.env`. Giữ các cặp giống nhau: `TMS_APP_PASSWORD` = `DB_APP_PASSWORD`, `TMS_OWNER_PASSWORD` = `DB_OWNER_PASSWORD`, và mật khẩu trong `REDIS_URL` = `REDIS_PASSWORD`.

Cài thư viện giao diện:

```powershell
pnpm --dir frontend install
```

### 2. Bật hạ tầng (PostGIS, Redis, S3)

Windows với Docker trong WSL (tự tạo bucket và giữ WSL chạy):

```powershell
.\infra\local\up.ps1
```

Linux hoặc Docker Desktop:

```bash
docker compose -f infra/compose.local.yaml --env-file infra/.env up -d
```

### 3. Bật backend và frontend

| Việc | Windows (PowerShell) | Linux |
| --- | --- | --- |
| Bật backend | `.\scripts\start-be.ps1` | `bash scripts/start-be.sh` |
| Tắt backend | `.\scripts\stop-be.ps1` | `bash scripts/stop-be.sh` |
| Bật web điều phối và app tài xế | `.\scripts\start-fe.ps1` | `bash scripts/start-fe.sh` |
| Tắt frontend | `.\scripts\stop-fe.ps1` | `bash scripts/stop-fe.sh` |

Script chạy ở nền, ghi log và PID vào `scripts/logs/`, và chỉ tắt tiến trình do chính nó bật. Kiểm backend: `http://localhost:8080/actuator/health` trả `UP`. Bản `.sh` chưa được chạy thử trên máy Linux thật.

### 4. Nạp dữ liệu demo (một lần)

Chạy sau khi backend đã lên lần đầu (bảng được tạo lúc đó).

Windows:

```powershell
.\infra\local\seed.ps1
```

Linux:

```bash
set -a; . infra/.env; set +a
docker compose -f infra/compose.local.yaml --env-file infra/.env cp ops/seed/. db:/tmp/seed
docker compose -f infra/compose.local.yaml --env-file infra/.env exec -T -e TMS_ENV=local -e PGHOST=127.0.0.1 -e PGDATABASE=tms -e PGUSER=tms_app -e PGPASSWORD="$DB_APP_PASSWORD" db bash /tmp/seed/run.sh
```

Quyền của tài khoản demo có hiệu lực sau tối đa 60 giây.

| Vai trò | Số điện thoại | Đăng nhập ở |
| --- | --- | --- |
| Quản trị | `+84900000001` | Web điều phối |
| Điều phối | `+84900000002` | Web điều phối |
| Kế toán | `+84900000003` | Web điều phối |
| Giám đốc | `+84900000004` | Web điều phối |
| Tài xế | `+84900000005` | App tài xế |

Mật khẩu demo ghi ở đầu [`ops/seed/run.sh`](ops/seed/run.sh). Chỉ dùng cho `local` và `staging`.

### Tắt hạ tầng

Dữ liệu vẫn giữ trong volume. Windows với WSL: `.\infra\local\stop.ps1`. Nơi khác: `docker compose -f infra/compose.local.yaml --env-file infra/.env stop`.

## Lưu ý khi chạy trên máy

- **Múi giờ (Windows):** JVM đặt `Asia/Saigon`, PostgreSQL trong ảnh không nhận tên này. Script và cấu hình IDE đã thêm `-Duser.timezone=UTC`; tự chạy `mvnw` thì thêm `"-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC"`.
- **Cookie:** cổng 5173 và 5174 cùng là `localhost` nên đăng nhập tài xế sẽ thay phiên quản trị. Muốn mở cả hai thì dùng cửa sổ ẩn danh.
- **Bản đồ:** chưa đặt `VITE_PMTILES_URL` thì nền bản đồ trống, điểm và xe vẫn hiện.
- **Offline:** service worker của app tài xế chỉ có ở bản build (`pnpm --dir frontend/apps/driver build`, rồi `exec vite preview`), không có ở máy chủ dev.

## Chạy bằng IntelliJ IDEA (Ultimate)

Cấu hình Run dùng chung nằm trong `.run/`. Cần `infra/.env`, `pnpm install` trong `frontend/`, Docker Engine trong WSL (phần hạ tầng gọi `infra/local/`) và dự án Maven `backend/pom.xml` đã được IDE nạp.

| Cấu hình | Việc làm |
| --- | --- |
| Chạy toàn bộ (local) | Backend, web điều phối, app tài xế |
| Backend (local) | Bật hạ tầng rồi chạy profile `local`; debug được |
| Web điều phối, App tài xế | Máy chủ Vite |
| Hạ tầng: bật / dừng | PostGIS, Redis, RustFS |
| Nạp dữ liệu demo | `ops/seed` |
| Kiểm tra BE (bỏ IT), Kiểm tra FE | `./mvnw verify -DskipITs`, `pnpm verify` |

## Kiểm thử

| Phần | Lệnh | Gồm |
| --- | --- | --- |
| Backend | `cd backend && ./mvnw verify` | Đơn vị, tích hợp `*IT` trên PostGIS và Redis thật (Testcontainers, cần Docker), Spotless, JaCoCo `domain/` ≥ 90% |
| Backend, không Docker | `cd backend && ./mvnw verify -DskipITs` | Như trên, bỏ `*IT` |
| Định dạng Java | `cd backend && ./mvnw spotless:apply` | palantir-java-format |
| Frontend | `cd frontend && pnpm verify` | lint, typecheck, test, build |
| Đầu cuối | [`frontend/e2e/README.md`](frontend/e2e/README.md) | Playwright trên stack đang chạy, database vừa nạp dữ liệu |

CI của pull request (`.github/workflows/pr.yml`) chạy đủ, gồm `*IT` và Playwright. Lefthook chạy ESLint và Prettier trên file giao diện đã stage trước mỗi commit.

## Quy trình

- Nhánh chính là `master`. Mỗi việc một nhánh ngắn (`feat/DSP-02-assign-checks`) và một pull request; CI phải xanh mới merge.
- Commit theo Conventional Commits, có mã chức năng hoặc BR: `feat(dispatch): DSP-02 chặn gán xe quá tải (BR-07)`.
- Đổi API thì commit kèm `api/openapi.yaml`; đổi hành vi thì cập nhật tab đặc tả trong cùng PR.

## Tài liệu

| Cần gì | Xem |
| --- | --- |
| Đặc tả (nguồn đúng khi viết mã) | [`docs/`](docs/00-tong-quan.md), đính chính ở [`docs/dinh-chinh-dac-ta.md`](docs/dinh-chinh-dac-ta.md) |
| Quyết định kỹ thuật | [`docs/adr/`](docs/adr/README.md) |
| Danh sách việc và thứ tự làm (ENG-xxx) | [`docs/improvement-plan/`](docs/improvement-plan/00-overview.md), dựa trên [`docs/project-audit/`](docs/project-audit/00-executive-summary.md) |
| Quy trình làm một việc, từ kế hoạch tới nghiệm thu | [`docs/engineering/`](docs/engineering/README.md) |
| Hướng dẫn cho người dùng | [`docs/huong-dan/`](docs/huong-dan/README.md) |
| Vận hành máy chủ | [`docs/runbooks/`](docs/runbooks/deploy.md) |
| Quy tắc cho người và AI agent | [`AGENTS.md`](AGENTS.md), [`CLAUDE.md`](CLAUDE.md) |
