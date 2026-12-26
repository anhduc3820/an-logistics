# 02. Trạng thái môi trường

Ngày 2026-12-26, Windows 11, Docker Engine trong WSL, nhánh `master` `fc9bcf8`. Không ghi mật khẩu hay khoá trong báo cáo.

| Thành phần | Phiên bản | Kiểm tra | Kết quả |
|---|---|---|---|
| JDK | Corretto 25.0.5 (`JAVA_HOME`; `java` trên PATH là 17) | `java -version` | OK |
| Node / pnpm | 22.22.3 / 12.23.0 | `node -v`, `pnpm -v` | OK |
| PostgreSQL + PostGIS | PostgreSQL 18.6 (Debian 18.6-1.pgdg13+2) on x86_64-pc-linux-gnu, compiled by gcc (Debian 14.2.0-19) 14.2.0, 64-bit 3.6.4  | `docker ps`: healthy; Flyway chạy xong | OK |
| Redis | 8.12.1 | container chạy, backend readiness UP | OK |
| RustFS | 1.0.7 | `s3-init` tạo 3 bucket; cổng 9000 | OK |
| Backend | Spring Boot, profile `local` | `/actuator/health` = UP; khởi động 9,6 s; không có dòng ERROR | OK |
| Admin Web | Vite dev, cổng 5173 | HTTP 200 | OK |
| Driver PWA | Vite dev, cổng 5174 | HTTP 200 | OK |

## Dữ liệu và cách cô lập

- Database `tms` đã có dữ liệu demo cùng dữ liệu của các lần thử trước (92 đơn, 64 chuyến lúc bắt đầu). **Không chạy seed lại, không ghi vào database này.**
- Đợt kiểm thử dùng bản sao `tms_qa` (`CREATE DATABASE tms_qa TEMPLATE tms`). Backend ở cổng 8080 trỏ vào bản sao.
- Biến môi trường thêm cho đợt này (không sửa tệp nào): `DB_URL=…/tms_qa`, `TMS_ENV=qa`, `TMS_TRACKING_PROVIDER=simulated`, `TMS_MAIL_SENDER=memory`, `TMS_GEOCODING_PROVIDER=fake`, `TMS_SECURITY_LOGIN_RATE_LIMIT=1000`.
- RustFS và Redis dùng chung; khoá Redis tách theo `tms:qa:`.

## Giới hạn môi trường

| Việc | Hệ quả |
|---|---|
| Không có khoá VAPID | Web Push không gửi thật được: BLOCKED |
| Không có API Vietmap, nhà cung cấp GSHT, SES | Chỉ kiểm qua bản giả lập |
| Không có PMTiles | Bản đồ nền trống (đúng như README) |
| Không có thiết bị Android/iOS | Cài đặt PWA, camera thật, chạy nền: BLOCKED |
| Máy không có staging | Không kiểm TLS, Caddy, header bảo mật của bản triển khai |

## Ghi nhận khi khởi động

- Log Maven có cảnh báo HTTP 401 khi lấy metadata từ kho `maven.pkg.github.com/flyway` và `red-gate…/MavenFeed`; không chặn build.
- Lệnh `java` mặc định là JDK 17; `mvnw` dùng `JAVA_HOME` nên không ảnh hưởng.
