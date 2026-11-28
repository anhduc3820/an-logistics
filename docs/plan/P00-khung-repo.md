# P00 · Khung repo, build, CI kiểm tra PR

> Đợt 0 (tuần 4) · Chức năng: – · Cần xong trước: – · Nhánh gợi ý: `chore/P00-*`

## Mục tiêu

Có repo đúng cấu trúc tab 9, build máy chủ bằng Maven và hai ứng dụng giao diện bằng pnpm chạy xanh trên máy và trên GitHub Actions, trước khi có dòng nghiệp vụ nào. Sau phase này, mọi phase sau chỉ thêm mã vào khung đã có.

## Đọc trước (bắt buộc)

- `docs/09-quy-chuan-phat-trien.md` § Cấu trúc repo, § Quy ước máy chủ, § Quy ước giao diện, § Git và pull request, § Chiến lược kiểm thử (cột Công cụ)
- `docs/adr/ADR-19-maven-va-giao-dien-tinh.md` (Maven một module, SPA tĩnh, không Gradle, không SSR)
- `docs/adr/ADR-02-java-25-spring-boot-4.md`
- `docs/00-tong-quan.md` § Công nghệ đã chọn (phiên bản)
- `docs/bao-cao-cong-nghe.md` § 2.1–2.6 (thư viện từng tầng), § 7 (những gì không dùng)
- `docs/08-ha-tang-van-hanh.md` § Môi trường (dòng `local`), § Quy trình CI/CD (phần "Khi mở pull request")
- `CLAUDE.md` § Planned commands

## Ngoài phạm vi

Không viết phân hệ, migration nghiệp vụ, hay Terraform (P01, P03).

## Task

### P00-T01 · Khung máy chủ Maven

- Tạo `backend/` bằng Spring Initializr: Maven, Java 25, Spring Boot 4.1.x, group `vn.anlogistics`, artifact `tms`, package gốc `vn.anlogistics.tms`, `./mvnw` (wrapper commit vào repo).
- Phụ thuộc theo báo cáo công nghệ § 2.1, § 2.2, § 2.5: web, validation, data-jpa, jdbc, flyway (+ postgresql), security, session-jdbc, actuator, cache, data-redis (Lettuce), Spring Modulith (core, jdbc events, test), springdoc, Testcontainers (postgresql; Redis và RustFS chạy bằng `GenericContainer`, Đ-30), ArchUnit, jqwik, REST Assured, JSpecify. Các thư viện ngoài BOM (jCasbin, ShedLock, Bucket4j, Resilience4j, Apache POI, libphonenumber, Hibernate Spatial, thư viện UUIDv7 nếu cần) **ghim phiên bản cụ thể trong `pom.xml`**; tra phiên bản ổn định mới nhất bằng context7 hoặc Maven Central, không đoán.
- Plugin: Surefire (unit), Failsafe (`*IT`), `spotless-maven-plugin` với palantir-java-format (`spotless:check` gắn vào `verify`), JaCoCo với luật độ phủ dòng ≥ 90% chỉ cho package `**/domain/**` (luật không được làm hỏng build khi chưa có lớp domain nào).
- Profile `local`, `test`. Không dùng Lombok.
- Kiểm thử: `TmsApplicationIT` nạp context trên PostGIS `postgis/postgis:18-3.6` và Redis qua Testcontainers (`ddl-auto=validate`).
- Xong khi: `cd backend && ./mvnw verify` xanh.

### P00-T02 · Môi trường cục bộ

- `infra/compose.local.yaml`: PostGIS 18-3.6, Redis (không lưu xuống đĩa, `maxmemory 128mb`, `allkeys-lru`, theo tab 8), RustFS thay S3 (Đ-30) kèm tạo sẵn bucket `tms-local-proofs`, `tms-local-static` (tài liệu chỉ có ba bucket `…-proofs`, `…-static`, `…-backups`; `backups` chỉ dùng trên AWS).
- Script khởi tạo DB tạo ba vai trò `tms_owner`, `tms_app`, `tms_readonly` (tab 3 § Quyền cơ sở dữ liệu); Flyway chạy bằng `tms_owner`, ứng dụng chạy bằng `tms_app`. Mật khẩu cục bộ lấy từ biến môi trường, có file `.env.example`, không commit `.env`.
- `application-local.yaml` đọc `DB_URL`, `REDIS_URL`, cấu hình S3 endpoint RustFS.
- Xong khi: `docker compose -f infra/compose.local.yaml up -d && cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local` khởi động được, `/actuator/health` trả `UP`.

### P00-T03 · Khung giao diện pnpm

- `frontend/` là pnpm workspace: `apps/admin` (base `/`), `apps/driver` (base `/driver/`), `packages/api-client`, `packages/ui`, `packages/domain`.
- React 19, Vite 8, antd 6 (admin), TypeScript `strict: true`. ESLint cấm `any` (`@typescript-eslint/no-explicit-any`) và `dangerouslySetInnerHTML` (`@eslint-react/dom-no-dangerously-set-innerhtml`, vì `eslint-plugin-react` chưa chạy với ESLint 10; Đ-30); Prettier; Vitest + Testing Library; lefthook chạy lint/format trước commit.
- Script ở gốc `frontend/package.json`: `dev:admin`, `dev:driver`, `gen:api` (tạm in thông báo cho tới P06-T01), và `verify` (lần lượt `pnpm -r lint`, `typecheck`, `test`, `build`; Đ-30: `pnpm -r lint typecheck test build` chỉ chạy `lint`).
- Xong khi: `cd frontend && pnpm i && pnpm verify` xanh, mỗi app ra `dist/` tĩnh.

### P00-T04 · CI cho pull request và quy trình repo

- `.github/workflows/pr.yml` theo tab 8 § Quy trình CI/CD, bước 1, 2, 4: Corretto 25 + cache Maven, `./mvnw -B verify`; `pnpm verify`; gitleaks, Semgrep (Java, TypeScript, OWASP), Trivy quét phụ thuộc (High trở lên là lỗi). Bước 3 (so `openapi.yaml`, oasdiff) để chỗ sẵn, bật ở P01-T03.
- `.github/dependabot.yml` cho Maven, npm, Docker.
- `.github/pull_request_template.md` có: mã chức năng/BR, ảnh chụp nếu đổi giao diện, migration có/không, tab tài liệu đã cập nhật, kết quả `spec-reviewer`.
- `.gitignore` cho Java, Node, `.env`, `dist/`.
- Xong khi: một PR thử chạy xanh mọi bước.

### P00-T05 · README chạy trong 10 phút

- `README.md` ở gốc: yêu cầu cài đặt (Corretto 25, Docker, Node + pnpm), các lệnh ở `CLAUDE.md`, cách chạy kiểm thử. Ngắn, trỏ sang `docs/`.
- Cập nhật `CLAUDE.md` § Planned commands thành lệnh đã kiểm (bỏ chữ "not yet verified" cho lệnh đã chạy được).

## Tiêu chí ra phase

- [ ] `./mvnw verify` và `pnpm verify` xanh trên máy và CI.
- [ ] Phiên bản mọi thư viện ngoài BOM được ghim trong `pom.xml` / `package.json`, ghi lý do chọn trong PR.
- [ ] Không có Gradle, Lombok, Next.js.

## Điểm chặn / câu hỏi

- ~~Nhánh chính `master` hay `main`~~: chủ dự án chốt giữ `master` (2026-11-28, Đ-30).
- ~~Ảnh `redis:8` hay `valkey`~~: chủ dự án chốt `redis:8` (2026-11-28, Đ-30).
- ~~MinIO~~: hết ảnh Docker, chủ dự án chốt RustFS (2026-11-28, Đ-30).
