# ADR-19: Build máy chủ bằng Maven; giao diện là React build tĩnh

- **Ngày:** 2026-11-26
- **Trạng thái:** Đã chốt
- **Thay thế:** "Gradle (Kotlin DSL)" ở tab 9 bản gốc (cấu trúc repo, lệnh, AGENTS.md) và bước `./gradlew build` ở tab 8 bản gốc
- **Liên quan:** ADR-01 (giữ Spring Modulith), ADR-02, ADR-05, ADR-10 · Đ-21, Đ-25 (`/p/*`) · tab 8, tab 9

## Bối cảnh

Tab 9 chọn Gradle (Kotlin DSL) để build máy chủ. Chủ dự án muốn dùng Spring Boot thuần, không dùng Gradle. Spring Boot vẫn cần một công cụ build; Maven là mặc định của Spring Initializr và của tài liệu Spring.

Về giao diện, chủ dự án muốn React build thành file tĩnh. Đặc tả đã đi theo hướng này (Vite build, Caddy phục vụ file từ `/opt/tms/web`), nhưng chưa ghi rõ là không dùng render phía máy chủ. Cũng chưa ghi rõ ai phục vụ file tĩnh.

Ràng buộc: một người phát triển và vận hành; build trong CI phải chạy đủ kiểm thử đơn vị, kiểm thử tích hợp có PostGIS thật, Modulith verify, định dạng mã, độ phủ `domain/`, sinh `openapi.yaml`.

## Quyết định

**Máy chủ dùng Maven:**
- Có Maven Wrapper (`./mvnw`), kế thừa `spring-boot-starter-parent`, chỉ **một module Maven**. Ranh giới phân hệ vẫn do Spring Modulith kiểm.
- Surefire chạy kiểm thử đơn vị; Failsafe chạy kiểm thử tích hợp (`*IT`).
- `spotless-maven-plugin` định dạng mã bằng palantir-java-format; `jacoco-maven-plugin` đặt ngưỡng ≥ 90% dòng cho `**/domain/**`.
- `openapi.yaml` được sinh bởi kiểm thử tích hợp `OpenApiExportIT`.
- Phiên bản thư viện ghim trong `pom.xml`.
- **Giữ Spring Modulith.** Spring Modulith là thư viện, không liên quan tới Gradle.

**Giao diện là SPA React build tĩnh:**
- Vite build ra `dist/`, không render phía máy chủ.
- Caddy phục vụ `/` (web điều phối) và `/driver/` (PWA), đồng thời chuyển `/api/*` và `/p/*` (Đ-25) sang ứng dụng Java. Không nhúng giao diện vào JAR của Spring Boot.

| Việc | Lệnh mới |
|---|---|
| Build và kiểm thử máy chủ | `cd backend && ./mvnw verify` |
| Chạy cục bộ | `docker compose -f infra/compose.local.yaml up -d && cd backend && ./mvnw spring-boot:run` |
| Định dạng mã | `./mvnw spotless:apply` |
| Kiểm tra trước khi xong | `cd backend && ./mvnw verify && cd ../frontend && pnpm -r lint typecheck test` |
| Build giao diện | `cd frontend && pnpm -r build` |

> Sửa lệnh (Đ-30): `pnpm -r lint typecheck test` chỉ chạy `lint` và coi phần còn lại là đối số. Lệnh kiểm giao diện là `cd frontend && pnpm verify`, chạy lần lượt `pnpm -r lint`, `typecheck`, `test`, `build`.

## Phương án đã xem xét

- **Gradle (Kotlin DSL), như đặc tả cũ:** build nhanh hơn nhờ cache tăng dần. Nhưng script build là mã, khó đọc với người mới, và chủ dự án không muốn dùng.
- **Maven nhiều module (mỗi phân hệ một module):** ranh giới cứng hơn. Nhưng trùng việc với Modulith, `pom.xml` phức tạp, đổi phụ thuộc giữa phân hệ phải sửa nhiều file.
- **Nhúng giao diện vào JAR** (`src/main/resources/static`): một file triển khai duy nhất. Nhưng sửa giao diện phải build lại và khởi động lại ứng dụng Java, build Maven phải gọi Node, và khó chuyển giao diện lên S3 + CloudFront sau này.
- **Next.js hoặc render phía máy chủ:** cần Node chạy trên máy chủ, thêm một tiến trình phải vận hành. Ứng dụng nội bộ không cần SEO nên không có lợi ích.

## Hệ quả

- Sửa tab 9 (cấu trúc repo `backend/` → "Maven, `pom.xml`"; lệnh; AGENTS.md), tab 8 (bước CI) và CLAUDE.md. Danh sách sửa ở Đ-21.
- CI dùng `actions/setup-java` với cache Maven. Build lần đầu chậm hơn Gradle một chút; ở quy mô một module, mức chênh không đáng kể.
- Dependabot cấu hình hệ sinh thái `maven` thay cho `gradle`.

## Xem lại khi

- Tách một phân hệ thành dịch vụ riêng: tạo module Maven riêng cho phân hệ đó.
- Cần chuyển giao diện lên S3 + CloudFront (mức C): Caddy chỉ còn chuyển `/api/*`, `/p/*`.

## Lịch sử

- 2026-11-26: tạo theo yêu cầu của chủ dự án (không dùng Gradle; React build tĩnh), trạng thái Đã chốt (Đ-21).
- 2026-11-26: Caddy chuyển thêm `/p/*` vào ứng dụng (Đ-25).
- 2026-11-28: lệnh kiểm giao diện đổi thành `pnpm verify` vì `pnpm -r lint typecheck test` chỉ chạy `lint` (Đ-30). Quyết định không đổi.
