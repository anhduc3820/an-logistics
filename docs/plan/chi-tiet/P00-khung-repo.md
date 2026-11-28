# P00 · Khung repo – plan chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Có `backend/` (Maven, Java 25, Spring Boot 4.1), `infra/compose.local.yaml`, `frontend/` (pnpm workspace), CI cho pull request và README, tất cả xanh trước khi có dòng nghiệp vụ nào.

**Architecture:** Một module Maven kế thừa `spring-boot-starter-parent`, chỉ có lớp khởi động và một cấu hình bảo mật tạm ở package gốc (chưa có phân hệ nào). Frontend là pnpm workspace gồm hai SPA Vite (admin, driver) và ba package nguồn TypeScript dùng chung. CI chạy song song backend, frontend, bảo mật.

**Tech Stack:** Java 25 (Corretto 25.0.5), Spring Boot 4.1.3, Spring Modulith 2.1.3, Maven 3.9.16, Testcontainers 2 (theo BOM Boot), PostGIS 18-3.6, Redis 8.12.0, RustFS 1.0.7; Node ≥ 22.22, pnpm 12.23.0, React 19.3, Vite 8.4, antd 6.7, TypeScript 5.9.3, ESLint 10.16, Vitest 5.1.

## Global Constraints

- Maven một module, `./mvnw` commit vào repo; **không Gradle, không Lombok, không Next.js/SSR** (ADR-19).
- Java 25, Spring Boot 4.1.x, Spring Modulith 2.1.x (tab 00 dòng 62–63). Không dùng tính năng preview (ADR-02).
- Package gốc `vn.anlogistics.tms`; group `vn.anlogistics`, artifact `tms`.
- Mọi phiên bản ngoài BOM ghim cụ thể trong `pom.xml` / `package.json` (không `^`, không `~`, không `latest`).
- Kiểm thử tích hợp tên `*IT`, chạy bằng Failsafe; kiểm thử đơn vị `*Test`, chạy bằng Surefire.
- JaCoCo ≥ 90% dòng chỉ cho `**/domain/**`; không có lớp domain thì không làm hỏng build.
- Testcontainers dùng `postgis/postgis:18-3.6`, `ddl-auto=validate`.
- TypeScript `strict: true`; ESLint cấm `any` (`@typescript-eslint/no-explicit-any`) và `dangerouslySetInnerHTML` (`@eslint-react/dom-no-dangerously-set-innerhtml`, Đ-30).
- Chữ hiển thị nằm trong `vi.ts`, không viết cứng trong JSX.
- Nhánh chính là **`master`** (chủ dự án chốt 2026-11-28); ảnh Redis là **`redis:8`** (ghim `8.12.0`); giả lập S3 cục bộ là **RustFS** thay MinIO (chủ dự án chốt 2026-11-28). Ba điểm này ghi ở Đ-30 (task T04).
- Không log số điện thoại, toạ độ, mật khẩu, token. Không commit `.env`.

---

## Căn cứ

| Nội dung dùng trong phase | Nguồn |
| --- | --- |
| Cấu trúc repo (`backend/` Maven, `frontend/` pnpm, `infra/`, `ops/`, `api/openapi.yaml`) | `docs/09-quy-chuan-phat-trien.md:7-24` |
| Quy ước Java: record, JSpecify `@NullMarked`, package-private, `Clock`, không Lombok, Spotless palantir | `docs/09-quy-chuan-phat-trien.md:26-37` |
| Quy ước TS: strict, cấm `any`, cấm `dangerouslySetInnerHTML`, `vi.ts`, ESLint + Prettier + lefthook | `docs/09-quy-chuan-phat-trien.md:39-47` |
| Git: nhánh ngắn, Conventional Commits có mã, PR < 400 dòng, mẫu PR | `docs/09-quy-chuan-phat-trien.md:49-54` |
| Công cụ kiểm thử từng tầng (JUnit 5, jqwik, Testcontainers PostGIS/Redis, ArchUnit, REST Assured, Vitest, Testing Library) | `docs/09-quy-chuan-phat-trien.md:58-71` |
| Maven một module, Surefire/Failsafe, Spotless, JaCoCo `**/domain/**` ≥ 90%, SPA tĩnh | `docs/adr/ADR-19-maven-va-giao-dien-tinh.md:18-36` |
| Java 25 Corretto, Spring Boot 4.1, Modulith 2.1, virtual threads | `docs/adr/ADR-02-java-25-spring-boot-4.md:16-20` |
| Phiên bản: Java 25 LTS, Boot 4.1.x + Modulith 2.1.x, React 19, Vite 8, antd 6; Redis "ghim ở Đợt 0" | `docs/00-tong-quan.md:62-69` |
| Thư viện máy chủ (springdoc, jCasbin, ShedLock, Bucket4j PostgreSQL, Resilience4j, POI, libphonenumber, uuid-creator, Hibernate Spatial, AWS SDK v2) | `docs/bao-cao-cong-nghe.md:43-71` |
| `OpenApiExportIT` sinh `openapi.yaml`, không dùng plugin Maven của springdoc (làm ở P01-T03) | `docs/bao-cao-cong-nghe.md:60` |
| Giao diện: SPA tĩnh, antd 6 cho admin, không antd cho driver | `docs/bao-cao-cong-nghe.md:88-90`, `:115` |
| Công cụ kiểm thử và bảo mật (gitleaks, Semgrep, Trivy, Dependabot, oasdiff) | `docs/bao-cao-cong-nghe.md:121-131` |
| Redis: `maxmemory 128mb`, `allkeys-lru`, `save ""`, `appendonly no`, `requirepass` | `docs/bao-cao-cong-nghe.md:137-139`, `:183-186`; `docs/08-ha-tang-van-hanh.md:54-60` |
| Không dùng: Lombok, MapStruct, Caffeine… | `docs/bao-cao-cong-nghe.md:439-450` |
| Môi trường `local`: compose PostGIS, Redis, S3 giả lập; `./mvnw spring-boot:run`; Vite dev | `docs/08-ha-tang-van-hanh.md:9` |
| Ba bucket: `…-proofs`, `…-static`, `…-backups` | `docs/adr/ADR-10-mot-ec2-docker-compose-terraform.md:22`; `docs/08-ha-tang-van-hanh.md:21-23` |
| CI khi mở PR: bước 1 backend, 2 frontend, 3 hợp đồng API, 4 bảo mật | `docs/08-ha-tang-van-hanh.md:87-93` |
| Vai trò DB `tms_owner` (Flyway), `tms_app` (ứng dụng), `tms_readonly` | `docs/03-co-so-du-lieu.md:376-384` |
| Bảng `spring_session*`, `event_publication`, `flyway_schema_history` nằm ở schema `shared` (tạo ở P01) | `docs/03-co-so-du-lieu.md:329` |
| S3 trong kiểm thử: "LocalStack hoặc MinIO" | `docs/06-tich-hop-ben-ngoai.md:81` |
| Nhánh chính, ảnh redis/valkey là điểm chờ quyết | `docs/plan/README.md:111-112`; `docs/11-adr.md:61`; `docs/adr/ADR-20-redis-cache-va-kenh-tin.md:57` |

Phiên bản đã tra trên Maven Central / npm / Docker Hub ngày 2026-11-28 (lý do chọn ghi trong PR từng task):

| Thư viện | Ghim | Lý do |
| --- | --- | --- |
| `spring-boot-starter-parent` | 4.1.3 | Bản vá mới nhất dòng 4.1 (ADR-02). 4.2.0 ra 2026-11-19 nhưng chưa có bản vá; ADR-02 "Xem lại khi 4.2 có bản vá đầu tiên" |
| `spring-modulith-bom` | 2.1.3 | Dòng 2.1 đi cùng Boot 4.1 (tab 00) |
| `springdoc-openapi-starter-webmvc-api` | 3.1.1 | Dòng 3.1 build trên Boot 4.1.0; 3.2 nhắm Boot 4.2 |
| `jspecify` | 1.0.1 | Bản ổn định mới nhất |
| `archunit-junit5` | 1.5.1 | Không có trong BOM Boot |
| `jqwik` | 1.10.2 | Không có trong BOM Boot |
| `jcasbin` | 1.99.0 | Bản ổn định cuối (1.100.0 mới có snapshot); dùng ở P02 |
| `jdbc-adapter` (casbin) | 2.13.0 | Dùng ở P02 |
| `shedlock-spring`, `shedlock-provider-jdbc-template` | 7.12.0 | Dùng ở P01 |
| `bucket4j_jdk17-postgresql` | 8.23.0 | Module PostgreSQL (Đ-13); bản `bucket4j-postgresql` cũ dừng ở 8.10.1 |
| `resilience4j-spring-boot4` | 2.4.0 | Bản cho Boot 4 |
| `poi-ooxml` | 6.0.0 | Dùng ở P08 |
| `libphonenumber` | 9.0.44 | Dùng ở P04 |
| `uuid-creator` | 6.1.1 | `IdGenerator` UUIDv7, dùng ở P01 |
| `software.amazon.awssdk:bom` | 2.59.11 | S3 presigner, dùng ở P05 |
| `spotless-maven-plugin` / palantir-java-format | 3.12.0 / 2.103.0 | |
| `jacoco-maven-plugin` | 0.8.16 | Hỗ trợ class file Java 25 |
| Maven (wrapper) | 3.9.16 | Bản 3.9 mới nhất; Maven 4 vẫn là RC |
| Hibernate Spatial, Testcontainers, REST Assured, PostgreSQL JDBC, Flyway | theo BOM Boot 4.1.3 | Có trong BOM nên không ghim riêng |
| `pnpm` | 12.23.0 | Bản mới nhất, trường `packageManager` |
| `react`, `react-dom` | 19.3.1 | |
| `vite` / `@vitejs/plugin-react` | 8.3.8 / 6.3.0 | Lùi từ 8.4.0 (Lệch 7) |
| `antd` | 6.7.1 | Lùi từ 6.7.2 (Lệch 7) |
| `typescript` | 5.9.3 | `typescript-eslint` 8.74 chỉ nhận `<6.1`, `openapi-typescript` 7.13 chỉ nhận `^5` |
| `eslint` / `@eslint/js` | 10.15.0 / 10.0.1 | Lùi từ 10.16.0 (Lệch 7). ESLint 9 bị npm đánh dấu hết hỗ trợ (phát hiện khi `pnpm i`, Lệch 6) |
| `typescript-eslint` | 8.73.0 | Lùi từ 8.74.0 (Lệch 7) |
| `@eslint-react/eslint-plugin` / `eslint-plugin-react-hooks` | 5.30.5 / 7.1.1 | Thay `eslint-plugin-react` (chưa nhận ESLint 10). Lùi về 5.30.5 cho đủ 7 ngày (Lệch 7) |
| `prettier` | 3.10.1 | |
| `vitest` / `jsdom` | 5.1.1 / 31.0.1 | Lùi từ 5.1.2 (Lệch 7) |
| `@testing-library/react` / `dom` / `jest-dom` | 16.3.3 / 10.4.2 / 8.0.0 | |
| `lefthook` | 2.2.1 | 2.2.2 không có provenance (bị `trustPolicy` chặn), 2.2.3+ chưa đủ 7 ngày (Lệch 7) |
| `globals` / `@types/react` / `@types/react-dom` / `@types/node` | 17.14.0 / 19.3.0 / 19.3.0 / 22.20.5 | `@types/node` theo Node 22; hai bản `@types` lùi cho đủ 7 ngày (Lệch 7) |
| Ảnh `postgis/postgis` | 18-3.6 | Đúng tab 9 |
| Ảnh `redis` | 8.12.0 | Chủ dự án chọn `redis:8`; ghim bản mới nhất |
| Ảnh `rustfs/rustfs` | 1.0.7 | Thay MinIO (xem Lệch) |

## Lệch so với đặc tả

1. **Nhánh chính `master`, không phải `main`.** Tab 9 dòng 51, tab 8 dòng 85 và 95, báo cáo công nghệ dòng 149 ghi `main`. Chủ dự án chốt giữ `master` (2026-11-28). T04 sửa các dòng đó, thêm **Đ-30**.
2. **Ảnh Redis.** ADR-20 dòng 57 và tab 8 dòng 54 để mở `redis`/`valkey`. Chủ dự án chốt `redis:8` (2026-11-28). T04 sửa chú thích tab 8 dòng 54, thêm dòng Lịch sử vào ADR-20, bỏ dòng ADR-20 khỏi "Việc còn mở" ở `docs/11-adr.md:61`, ghi vào Đ-30. Không cần ADR mới vì ADR-20 đã để quyết định này cho Đợt 0.
3. **MinIO không còn ảnh Docker.** Docker Hub API trả 404 cho `minio/minio` và `minio/mc` (kiểm 2026-11-28). Chủ dự án chọn **RustFS** (`rustfs/rustfs`, Apache-2.0, API S3) cho `compose.local` và Testcontainers. T02 sửa tab 8 dòng 9, tab 9 dòng 64, tab 6 dòng 81, báo cáo công nghệ dòng 123, `CLAUDE.md` dòng 40 và các plan P01/P05/P06/P11 nhắc MinIO; ghi vào Đ-30. Đây là công cụ phát triển, không phải hạ tầng chạy thật, nên không cần ADR mới.
4. **Plan P00-T02 ghi bucket `proofs/static/exports`**, nhưng tài liệu chỉ có ba bucket `…-proofs`, `…-static`, `…-backups` (ADR-10 dòng 22). Tài liệu đúng: `compose.local` tạo `tms-local-proofs` và `tms-local-static`; không tạo `backups` (pgBackRest chỉ chạy trên AWS). Tài liệu chưa nói file xuất (tab 6 dòng 75) nằm ở bucket nào: để câu hỏi này cho P08 (ghi vào "Điểm chặn" của P08). T02 sửa dòng 36 của `docs/plan/P00-khung-repo.md`.
5. **Tên biến môi trường S3 cục bộ** chưa có trong tài liệu: dùng `S3_ENDPOINT`, `S3_REGION`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET_PROOFS`, `S3_BUCKET_STATIC`, theo kiểu `DB_URL`, `REDIS_URL` ở tab 8 dòng 42. P05 (`FileStorage`) đọc các biến này.
6. **Phát hiện khi làm T03 (chủ dự án chốt 2026-11-28, ghi Đ-30):**
   - `pnpm -r lint typecheck test build` chỉ chạy `lint`. Thay bằng script `pnpm verify` ở `frontend/package.json`. Các bước bên dưới còn ghi lệnh cũ: hiểu là `pnpm verify`.
   - ESLint 9 hết hỗ trợ: dùng ESLint 10 + `@eslint-react`, luật `@eslint-react/dom-no-dangerously-set-innerhtml` thay `react/no-danger`. Cấu hình thật ở `frontend/eslint.config.js`.
   - pnpm 12 chặn script cài đặt: `allowBuilds: { lefthook: false }` trong `pnpm-workspace.yaml` (hook do script `prepare` cài).
   - `.gitignore` gốc làm ngay ở T01 (thay cho `backend/.gitignore`), có thêm `.gitattributes` ép LF vì Spotless báo lỗi xuống dòng CRLF trên Windows.
7. **Phát hiện ở lần CI đầu tiên (2026-11-29, run 46167919235, sửa trên nhánh `fix/P00-ci-first-run`):**
   - `TmsApplicationIT`: request bị chặn được Spring Security lưu vào phiên, Spring Session JDBC ghi vào `spring_session` (chưa có tới P01) nên trả 500. `BootstrapSecurityConfig` đặt `STATELESS` và tắt request cache.
   - REST Assured 7.0.0 tách bộ đọc JSON path: thêm `io.rest-assured:json-path-gpath`.
   - Semgrep (`p/typescript`) chặn cấu hình thiếu chống tấn công chuỗi cung ứng. Đã thêm `cooldown: 7 ngày` cho Dependabot, và `minimumReleaseAge: 10080`, `blockExoticSubdeps`, `trustPolicy: no-downgrade` cho pnpm. Vì vậy các bản phát hành chưa đủ 7 ngày phải lùi về bản cũ hơn (xem bảng phiên bản). `undici-types@6.21.0` được loại trừ khỏi `trustPolicy`, vì `@types/node` 22.x bắt buộc dùng bản này.
   - Dependabot bỏ qua bản major của `@types/node`, vì phải khớp Node 22. PR #7 (`@types/node` 26) nên đóng.

## Cách chia nhánh

Năm task là năm nhánh nối tiếp, mỗi nhánh tách từ nhánh trước để PR sau có đủ mã của PR trước (T02 cần `application-local.yaml` của T01; T04 cần cả backend và frontend). Khi một PR được merge vào `master`, PR kế tiếp được rebase lên `master`.

| Task | Nhánh | Tách từ |
| --- | --- | --- |
| P00-T01 | `chore/P00-backend-maven` | `master` |
| P00-T02 | `chore/P00-compose-local` | `chore/P00-backend-maven` |
| P00-T03 | `chore/P00-frontend-workspace` | `chore/P00-compose-local` |
| P00-T04 | `chore/P00-ci-pr` | `chore/P00-frontend-workspace` |
| P00-T05 | `chore/P00-readme` | `chore/P00-ci-pr` |

Trước mỗi commit: `spec-reviewer` trên diff của nhánh, rồi skill `tms-done-check`. Hỏi chủ dự án trước khi push hoặc mở PR.

**Điều kiện máy:** Corretto 25 và pnpm đã cài (scoop, npm). Docker Desktop **chủ dự án tự cài**; khi chưa có Docker, `TmsApplicationIT` và T02 không chạy được trên máy, chỉ chạy được trên CI.

---

### Task P00-T01: Khung máy chủ Maven

**Files:**
- Create: `backend/pom.xml`
- Create: `backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/maven-wrapper.properties` (sinh bằng `mvn wrapper:wrapper`)
- Create: `backend/src/main/java/vn/anlogistics/tms/TmsApplication.java`
- Create: `backend/src/main/java/vn/anlogistics/tms/BootstrapSecurityConfig.java`
- Create: `backend/src/main/java/vn/anlogistics/tms/package-info.java`
- Create: `backend/src/main/resources/application.yaml`
- Create: `backend/src/main/resources/application-local.yaml`
- Create: `backend/src/main/resources/db/migration/.gitkeep`
- Create: `backend/src/test/resources/application-test.yaml`
- Test: `backend/src/test/java/vn/anlogistics/tms/TestcontainersConfiguration.java`
- Test: `backend/src/test/java/vn/anlogistics/tms/TmsApplicationIT.java`
- Modify: `docs/plan/README.md` (P00 → `ĐANG LÀM (P00-T01)`)

**Interfaces:**
- Produces: profile `local` và `test`; `TestcontainersConfiguration` (PostGIS + Redis, `@ServiceConnection`) để P01 dựng `IntegrationTestBase`; `BootstrapSecurityConfig` chỉ mở `/actuator/health`, P04 thay bằng cấu hình thật.

- [ ] **Step 1: Sinh Maven Wrapper**

```powershell
New-Item -ItemType Directory -Force backend
cd backend; mvn -N wrapper:wrapper "-Dmaven=3.9.16"
```
Expected: có `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` với `distributionUrl=…/apache-maven-3.9.16-bin.zip`.

- [ ] **Step 2: Viết `backend/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.3</version>
    <relativePath/>
  </parent>
  <groupId>vn.anlogistics</groupId>
  <artifactId>tms</artifactId>
  <version>0.0.1-SNAPSHOT</version>
  <name>tms</name>
  <description>Hệ thống Quản lý &amp; Điều phối Vận tải – An Logistics Vina</description>

  <properties>
    <java.version>25</java.version>
    <!-- BOM ngoài Spring Boot -->
    <spring-modulith.version>2.1.3</spring-modulith.version>
    <awssdk.version>2.59.11</awssdk.version>
    <!-- Thư viện ngoài BOM: ghim cụ thể (ADR-19). Phase nào dùng thì thêm dependency, không ghi version -->
    <springdoc.version>3.1.1</springdoc.version>
    <jspecify.version>1.0.1</jspecify.version>
    <archunit.version>1.5.1</archunit.version>
    <jqwik.version>1.10.2</jqwik.version>
    <jcasbin.version>1.99.0</jcasbin.version>
    <jcasbin-jdbc-adapter.version>2.13.0</jcasbin-jdbc-adapter.version>
    <shedlock.version>7.12.0</shedlock.version>
    <bucket4j.version>8.23.0</bucket4j.version>
    <resilience4j.version>2.4.0</resilience4j.version>
    <poi.version>6.0.0</poi.version>
    <libphonenumber.version>9.0.44</libphonenumber.version>
    <uuid-creator.version>6.1.1</uuid-creator.version>
    <!-- Plugin -->
    <spotless.version>3.12.0</spotless.version>
    <palantir-java-format.version>2.103.0</palantir-java-format.version>
    <jacoco.version>0.8.16</jacoco.version>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>org.springframework.modulith</groupId>
        <artifactId>spring-modulith-bom</artifactId>
        <version>${spring-modulith.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
      <dependency>
        <groupId>software.amazon.awssdk</groupId>
        <artifactId>bom</artifactId>
        <version>${awssdk.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
      <dependency><groupId>org.casbin</groupId><artifactId>jcasbin</artifactId><version>${jcasbin.version}</version></dependency>
      <dependency><groupId>org.casbin</groupId><artifactId>jdbc-adapter</artifactId><version>${jcasbin-jdbc-adapter.version}</version></dependency>
      <dependency><groupId>net.javacrumbs.shedlock</groupId><artifactId>shedlock-spring</artifactId><version>${shedlock.version}</version></dependency>
      <dependency><groupId>net.javacrumbs.shedlock</groupId><artifactId>shedlock-provider-jdbc-template</artifactId><version>${shedlock.version}</version></dependency>
      <dependency><groupId>com.bucket4j</groupId><artifactId>bucket4j_jdk17-postgresql</artifactId><version>${bucket4j.version}</version></dependency>
      <dependency><groupId>io.github.resilience4j</groupId><artifactId>resilience4j-spring-boot4</artifactId><version>${resilience4j.version}</version></dependency>
      <dependency><groupId>org.apache.poi</groupId><artifactId>poi-ooxml</artifactId><version>${poi.version}</version></dependency>
      <dependency><groupId>com.googlecode.libphonenumber</groupId><artifactId>libphonenumber</artifactId><version>${libphonenumber.version}</version></dependency>
      <dependency><groupId>com.github.f4b6a3</groupId><artifactId>uuid-creator</artifactId><version>${uuid-creator.version}</version></dependency>
    </dependencies>
  </dependencyManagement>

  <dependencies>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-jdbc</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-flyway</artifactId></dependency>
    <dependency><groupId>org.flywaydb</groupId><artifactId>flyway-database-postgresql</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-security</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-session-jdbc</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-actuator</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-cache</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-redis</artifactId></dependency>
    <dependency><groupId>org.springframework.modulith</groupId><artifactId>spring-modulith-starter-core</artifactId></dependency>
    <dependency><groupId>org.springframework.modulith</groupId><artifactId>spring-modulith-starter-jdbc</artifactId></dependency>
    <dependency><groupId>org.springdoc</groupId><artifactId>springdoc-openapi-starter-webmvc-api</artifactId><version>${springdoc.version}</version></dependency>
    <dependency><groupId>org.jspecify</groupId><artifactId>jspecify</artifactId><version>${jspecify.version}</version></dependency>
    <dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>runtime</scope></dependency>

    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc-test</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa-test</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-security-test</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-testcontainers</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.springframework.modulith</groupId><artifactId>spring-modulith-starter-test</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-junit-jupiter</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-postgresql</artifactId><scope>test</scope></dependency>
    <dependency><groupId>io.rest-assured</groupId><artifactId>rest-assured</artifactId><scope>test</scope></dependency>
    <dependency><groupId>com.tngtech.archunit</groupId><artifactId>archunit-junit5</artifactId><version>${archunit.version}</version><scope>test</scope></dependency>
    <dependency><groupId>net.jqwik</groupId><artifactId>jqwik</artifactId><version>${jqwik.version}</version><scope>test</scope></dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-failsafe-plugin</artifactId>
        <executions>
          <execution>
            <goals><goal>integration-test</goal><goal>verify</goal></goals>
          </execution>
        </executions>
      </plugin>
      <plugin>
        <groupId>com.diffplug.spotless</groupId>
        <artifactId>spotless-maven-plugin</artifactId>
        <version>${spotless.version}</version>
        <configuration>
          <java>
            <palantirJavaFormat><version>${palantir-java-format.version}</version></palantirJavaFormat>
            <removeUnusedImports/>
            <importOrder/>
          </java>
        </configuration>
        <executions>
          <execution>
            <phase>verify</phase>
            <goals><goal>check</goal></goals>
          </execution>
        </executions>
      </plugin>
      <plugin>
        <groupId>org.jacoco</groupId>
        <artifactId>jacoco-maven-plugin</artifactId>
        <version>${jacoco.version}</version>
        <executions>
          <execution>
            <id>prepare-agent</id>
            <goals><goal>prepare-agent</goal></goals>
          </execution>
          <execution>
            <id>report</id>
            <phase>verify</phase>
            <goals><goal>report</goal></goals>
          </execution>
          <execution>
            <id>check-domain-coverage</id>
            <phase>verify</phase>
            <goals><goal>check</goal></goals>
            <configuration>
              <rules>
                <!-- ≥ 90% dòng cho mọi package domain (tab 9, ADR-19). Chưa có package domain thì luật không áp vào đâu -->
                <rule>
                  <element>PACKAGE</element>
                  <includes><include>vn.anlogistics.tms.*.domain*</include></includes>
                  <limits>
                    <limit><counter>LINE</counter><value>COVEREDRATIO</value><minimum>0.90</minimum></limit>
                  </limits>
                </rule>
              </rules>
            </configuration>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</project>
```

Kiểm tra nhanh xem Boot BOM đã quản lý `jspecify` chưa: `./mvnw help:effective-pom -q "-Doutput=target/effective-pom.xml"` rồi tìm `jspecify`. Nếu đã có thì bỏ `<version>` ở dependency và bỏ property `jspecify.version`.

- [ ] **Step 3: Viết kiểm thử tích hợp (đỏ)**

`backend/src/test/java/vn/anlogistics/tms/TestcontainersConfiguration.java`:

```java
package vn.anlogistics.tms;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** PostGIS và Redis thật cho kiểm thử tích hợp (tab 9 § Chiến lược kiểm thử). */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    static final DockerImageName POSTGIS =
            DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres");
    static final DockerImageName REDIS = DockerImageName.parse("redis:8.12.0");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(POSTGIS);
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
        return new GenericContainer<>(REDIS).withExposedPorts(6379);
    }
}
```

`backend/src/test/java/vn/anlogistics/tms/TmsApplicationIT.java`:

```java
package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class TmsApplicationIT {

    @LocalServerPort
    int port;

    @Test
    void contextLoadsOnPostgisAndRedis_healthIsUp() {
        given().port(port)
                .when()
                .get("/actuator/health")
                .then()
                .statusCode(200)
                .body("status", equalTo("UP"));
    }

    @Test
    void otherPathsAreNotOpenBeforeIdentityExists() {
        given().port(port).when().get("/api/v1/anything").then().statusCode(403);
    }
}
```

`backend/src/test/resources/application-test.yaml`:

```yaml
spring:
  jpa:
    hibernate:
      ddl-auto: validate
```

- [ ] **Step 4: Chạy thấy đỏ**

Run: `cd backend; ./mvnw -B verify`
Expected: FAIL biên dịch (`TmsApplication` chưa có) hoặc, khi máy chưa có Docker, lỗi `Could not find a valid Docker environment`. Ghi lại lỗi nào.

- [ ] **Step 5: Viết mã tối thiểu**

`backend/src/main/java/vn/anlogistics/tms/package-info.java`:

```java
@NullMarked
package vn.anlogistics.tms;

import org.jspecify.annotations.NullMarked;
```

`backend/src/main/java/vn/anlogistics/tms/TmsApplication.java`:

```java
package vn.anlogistics.tms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(TmsApplication.class, args);
    }
}
```

`backend/src/main/java/vn/anlogistics/tms/BootstrapSecurityConfig.java`:

```java
package vn.anlogistics.tms;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Cấu hình tạm của P00: chỉ mở {@code /actuator/health}, chặn mọi đường dẫn khác.
 * P04 (identity) thay bằng đăng nhập phiên cookie và Casbin (ADR-07, ADR-18).
 */
@Configuration(proxyBeanMethods = false)
class BootstrapSecurityConfig {

    @Bean
    SecurityFilterChain bootstrapFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.requestMatchers("/actuator/health", "/actuator/health/**")
                        .permitAll()
                        .anyRequest()
                        .denyAll())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable());
        return http.build();
    }
}
```

`backend/src/main/resources/application.yaml`:

```yaml
spring:
  application:
    name: tms
  threads:
    virtual:
      enabled: true          # ADR-02
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate     # schema chỉ do Flyway tạo
  flyway:
    locations: classpath:db/migration
  session:
    jdbc:
      cleanup-cron: "-"      # bảng shared.spring_session* tạo ở P01; bật lại khi có bảng
  modulith:
    events:
      jdbc:
        schema-initialization:
          enabled: false     # bảng shared.event_publication tạo bằng Flyway ở P01
management:
  endpoints:
    web:
      exposure:
        include: health
  endpoint:
    health:
      show-details: never
```

`backend/src/main/resources/application-local.yaml`:

```yaml
# Chạy cục bộ với infra/compose.local.yaml. Giá trị lấy từ biến môi trường (xem infra/.env.example)
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_APP_USER:tms_app}
    password: ${DB_APP_PASSWORD}
  flyway:
    user: ${DB_OWNER_USER:tms_owner}      # Flyway chạy bằng tms_owner (tab 3 § Quyền cơ sở dữ liệu)
    password: ${DB_OWNER_PASSWORD}
  data:
    redis:
      url: ${REDIS_URL}
```

(T02 thêm khối S3 vào file này.)

`backend/src/main/resources/db/migration/.gitkeep`: file rỗng.

- [ ] **Step 6: Định dạng và chạy xanh**

Run: `cd backend; ./mvnw -B spotless:apply; ./mvnw -B verify`
Expected (máy có Docker): `Tests run: 2, Failures: 0` ở Failsafe, `BUILD SUCCESS`; JaCoCo `check` không báo lỗi. Máy chưa có Docker: chạy `./mvnw -B verify -DskipITs` để kiểm biên dịch, Spotless, JaCoCo; `TmsApplicationIT` kiểm trên CI ở T04.

- [ ] **Step 7: Kiểm JaCoCo không làm hỏng build khi chưa có domain**

Run: `./mvnw -B verify -DskipITs` và tìm dòng `jacoco:…:check`.
Expected: `All coverage checks have been met.` hoặc `Skipping JaCoCo execution due to missing execution data file.`; `BUILD SUCCESS`.

- [ ] **Step 8: `.gitignore` tạm cho backend**

`backend/.gitignore`:
```
target/
*.iml
.idea/
```

- [ ] **Step 9: spec-reviewer, tms-done-check, commit**

```powershell
git switch -c chore/P00-backend-maven
git add backend docs/plan/README.md
git commit -m "chore(build): P00-T01 khung máy chủ Maven, Java 25, Spring Boot 4.1.3"
```

---

### Task P00-T02: Môi trường cục bộ

**Files:**
- Create: `infra/compose.local.yaml`
- Create: `infra/local/db-init/01-roles.sh`
- Create: `infra/.env.example`
- Modify: `backend/src/main/resources/application-local.yaml` (thêm biến S3)
- Modify (Đ-30, phần RustFS): `docs/08-ha-tang-van-hanh.md:9`, `docs/09-quy-chuan-phat-trien.md:64`, `docs/06-tich-hop-ben-ngoai.md:81`, `docs/bao-cao-cong-nghe.md:123`, `CLAUDE.md:40`, `docs/plan/P00-khung-repo.md:36-38`, `docs/plan/P01-nen-tang-shared-audit.md:34`, `docs/plan/P05-danh-muc-doi-xe.md:51`, `docs/plan/P06-frontend-nen-web-quan-tri.md:58`, `docs/plan/P11-moc-gio-bang-chung.md:32`, `docs/plan/P08-don-hang.md` (điểm chặn: bucket file xuất)
- Create: `docs/dinh-chinh-dac-ta.md` mục **Đ-30** (phần RustFS; T04 bổ sung phần nhánh và Redis)

**Interfaces:**
- Consumes: `application-local.yaml` của T01 (biến `DB_URL`, `DB_APP_USER`, `DB_APP_PASSWORD`, `DB_OWNER_USER`, `DB_OWNER_PASSWORD`, `REDIS_URL`).
- Produces: biến `S3_ENDPOINT`, `S3_REGION`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET_PROOFS`, `S3_BUCKET_STATIC`; bucket `tms-local-proofs`, `tms-local-static`; DB `tms` thuộc `tms_owner`, có vai trò `tms_app`, `tms_readonly`.

Task này là cấu hình, không có kiểm thử đơn vị. "Kiểm thử" là lệnh khói ở Step 5.

- [ ] **Step 1: `infra/.env.example`**

```dotenv
# Chép thành infra/.env rồi đổi mật khẩu. Không commit infra/.env.
POSTGRES_PASSWORD=change-me-superuser
TMS_OWNER_PASSWORD=change-me-owner
TMS_APP_PASSWORD=change-me-app
TMS_READONLY_PASSWORD=change-me-readonly
REDIS_PASSWORD=change-me-redis
S3_ACCESS_KEY=tmslocal
S3_SECRET_KEY=change-me-s3-secret

# Biến cho ứng dụng (./mvnw spring-boot:run -Dspring-boot.run.profiles=local)
DB_URL=jdbc:postgresql://localhost:5432/tms
DB_APP_USER=tms_app
DB_APP_PASSWORD=change-me-app
DB_OWNER_USER=tms_owner
DB_OWNER_PASSWORD=change-me-owner
REDIS_URL=redis://:change-me-redis@localhost:6379
S3_ENDPOINT=http://localhost:9000
S3_REGION=ap-southeast-1
S3_BUCKET_PROOFS=tms-local-proofs
S3_BUCKET_STATIC=tms-local-static
```

- [ ] **Step 2: `infra/local/db-init/01-roles.sh`**

```sh
#!/bin/sh
# Tạo ba vai trò theo tab 3 § Quyền cơ sở dữ liệu. Chỉ chạy lần đầu khi volume còn trống.
# Quyền trên từng schema/bảng do migration của P01 cấp (GRANT + ALTER DEFAULT PRIVILEGES).
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v owner_pw="$TMS_OWNER_PASSWORD" -v app_pw="$TMS_APP_PASSWORD" -v ro_pw="$TMS_READONLY_PASSWORD" <<'SQL'
CREATE ROLE tms_owner LOGIN PASSWORD :'owner_pw';
CREATE ROLE tms_app LOGIN PASSWORD :'app_pw';
CREATE ROLE tms_readonly LOGIN PASSWORD :'ro_pw';
CREATE DATABASE tms OWNER tms_owner;
REVOKE ALL ON DATABASE tms FROM PUBLIC;
GRANT CONNECT ON DATABASE tms TO tms_app, tms_readonly;
SQL
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname tms <<'SQL'
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
SQL
```

Ghi chú: extension tạo bằng siêu người dùng vì `tms_owner` không có quyền tạo `postgis`; P01 vẫn viết `CREATE EXTENSION IF NOT EXISTS` trong migration để môi trường AWS giống hệt.

- [ ] **Step 3: `infra/compose.local.yaml`**

```yaml
# Môi trường local (tab 8 § Môi trường). Chạy: docker compose -f infra/compose.local.yaml --env-file infra/.env up -d
name: tms-local
services:
  db:
    image: postgis/postgis:18-3.6
    environment:
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?đặt trong infra/.env}
      TMS_OWNER_PASSWORD: ${TMS_OWNER_PASSWORD:?}
      TMS_APP_PASSWORD: ${TMS_APP_PASSWORD:?}
      TMS_READONLY_PASSWORD: ${TMS_READONLY_PASSWORD:?}
    ports: ["127.0.0.1:5432:5432"]
    volumes:
      - pgdata:/var/lib/postgresql
      - ./local/db-init:/docker-entrypoint-initdb.d:ro
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U postgres -d tms"]
      interval: 5s
      retries: 20

  redis:   # chỉ cache và kênh tin (ADR-20), cấu hình như tab 8
    image: redis:8.12.0
    command: >
      redis-server --requirepass ${REDIS_PASSWORD:?}
                   --maxmemory 128mb --maxmemory-policy allkeys-lru
                   --save "" --appendonly no
    ports: ["127.0.0.1:6379:6379"]

  s3:      # RustFS giả lập S3 (Đ-30)
    image: rustfs/rustfs:1.0.7
    environment:
      RUSTFS_ACCESS_KEY: ${S3_ACCESS_KEY:?}
      RUSTFS_SECRET_KEY: ${S3_SECRET_KEY:?}
      RUSTFS_CONSOLE_ENABLE: "true"
    command: ["/data"]
    ports: ["127.0.0.1:9000:9000", "127.0.0.1:9001:9001"]
    volumes: [s3data:/data]

  s3-init: # tạo sẵn bucket rồi thoát
    image: amazon/aws-cli:<ghim ở Step 4>
    depends_on: [s3]
    environment:
      AWS_ACCESS_KEY_ID: ${S3_ACCESS_KEY}
      AWS_SECRET_ACCESS_KEY: ${S3_SECRET_KEY}
      AWS_DEFAULT_REGION: ap-southeast-1
    entrypoint: ["/bin/sh", "-c"]
    command:
      - |
        for i in $$(seq 1 30); do aws --endpoint-url http://s3:9000 s3 ls >/dev/null 2>&1 && break; sleep 1; done
        for b in tms-local-proofs tms-local-static; do
          aws --endpoint-url http://s3:9000 s3 mb "s3://$$b" 2>/dev/null || true
        done
        aws --endpoint-url http://s3:9000 s3 ls

volumes: {pgdata: {}, s3data: {}}
```

Đường mount `pgdata:/var/lib/postgresql` (không phải `/var/lib/postgresql/data`) là thay đổi của ảnh PostgreSQL 18; kiểm lại ở README của ảnh khi chạy Step 5, nếu ảnh báo lỗi thì đổi theo hướng dẫn trong log.

- [ ] **Step 4: Ghim ảnh `amazon/aws-cli` và kiểm lệnh khởi động RustFS**

Tra tag mới nhất của `amazon/aws-cli` trên Docker Hub, thay `<ghim ở Step 4>` bằng tag cụ thể (dạng `2.x.y`). Đọc README của `rustfs/rustfs` 1.0.7 để kiểm tên biến `RUSTFS_ACCESS_KEY`, `RUSTFS_SECRET_KEY`, `RUSTFS_CONSOLE_ENABLE` và đối số `/data`; sửa nếu khác.

- [ ] **Step 5: Thêm S3 vào `application-local.yaml`**

Thêm cuối file:

```yaml
# S3 giả lập bằng RustFS; P05 (FileStorage) đọc các khoá này
tms:
  storage:
    s3:
      endpoint: ${S3_ENDPOINT}
      region: ${S3_REGION}
      access-key: ${S3_ACCESS_KEY}
      secret-key: ${S3_SECRET_KEY}
      path-style-access: true
      bucket-proofs: ${S3_BUCKET_PROOFS}
      bucket-static: ${S3_BUCKET_STATIC}
```

- [ ] **Step 6: Chạy khói (cần Docker)**

```powershell
Copy-Item infra/.env.example infra/.env
docker compose -f infra/compose.local.yaml --env-file infra/.env up -d
docker compose -f infra/compose.local.yaml logs s3-init
```
Expected: log `s3-init` liệt kê `tms-local-proofs`, `tms-local-static`.

```powershell
Get-Content infra/.env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k,$v = $_ -split '=',2; Set-Item "env:$k" $v }
cd backend; ./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```
Trong cửa sổ khác: `Invoke-RestMethod http://localhost:8080/actuator/health`
Expected: `status : UP`. Kiểm thêm bằng log khởi động: Hikari kết nối bằng `tms_app`, Flyway bằng `tms_owner` ("No migrations found" là đúng ở P00).

- [ ] **Step 7: Sửa tài liệu cho RustFS và bucket (Đ-30)**

- `docs/08-ha-tang-van-hanh.md:9`: `(PostGIS, Redis, MinIO thay S3)` → `(PostGIS, Redis, RustFS thay S3; Đ-30)`.
- `docs/09-quy-chuan-phat-trien.md:64`: `Redis, MinIO` → `Redis, RustFS (Đ-30)`.
- `docs/06-tich-hop-ben-ngoai.md:81`: `LocalStack hoặc MinIO trong Testcontainers cho S3` → `RustFS trong Testcontainers cho S3 (Đ-30)`.
- `docs/bao-cao-cong-nghe.md:123`: `MinIO hoặc LocalStack` → `RustFS (Đ-30)`.
- `CLAUDE.md:40`: `PostGIS, Redis, MinIO` → `PostGIS, Redis, RustFS`.
- Plan: `P00-khung-repo.md:36` (RustFS, bucket `tms-local-proofs`, `tms-local-static`), `:38` (endpoint RustFS); `P01…:34`, `P05…:51`, `P06…:58`, `P11…:32`: MinIO → RustFS. `P08-don-hang.md` mục Điểm chặn: thêm "File xuất (tab 6 dòng 75) lưu ở bucket nào: tài liệu chỉ có `…-proofs`, `…-static`, `…-backups`".
- `docs/dinh-chinh-dac-ta.md`: thêm dòng Đ-30 vào bảng tổng (dòng 41) và mục `## Đ-30. Nhánh chính, ảnh Redis, giả lập S3 cục bộ (2026-11-28)` cuối file, phần "Giả lập S3": lý do (Docker Hub 404 cho `minio/minio`, `minio/mc` ngày 2026-11-28), chốt RustFS `rustfs/rustfs` cho compose và Testcontainers, bucket cục bộ, bảng chỗ đã sửa.

- [ ] **Step 8: `.gitignore` ở gốc cho `.env`**

Tạo `.gitignore` ở gốc repo (T04 bổ sung đủ):
```
.env
infra/.env
```

- [ ] **Step 9: spec-reviewer, tms-done-check, commit**

```powershell
git switch -c chore/P00-compose-local
git add infra backend/src/main/resources/application-local.yaml .gitignore docs CLAUDE.md
git commit -m "chore(infra): P00-T02 compose cục bộ PostGIS, Redis, RustFS và vai trò DB (Đ-30)"
```

---

### Task P00-T03: Khung giao diện pnpm

**Files:**
- Create: `frontend/package.json`, `frontend/pnpm-workspace.yaml`, `frontend/tsconfig.base.json`, `frontend/eslint.config.js`, `frontend/.prettierrc.json`, `frontend/.prettierignore`
- Create: `frontend/apps/admin/{package.json,tsconfig.json,vite.config.ts,index.html}`, `frontend/apps/admin/src/{main.tsx,App.tsx,vi.ts,test-setup.ts}`
- Test: `frontend/apps/admin/src/App.test.tsx`
- Create: `frontend/apps/driver/{package.json,tsconfig.json,vite.config.ts,index.html}`, `frontend/apps/driver/src/{main.tsx,App.tsx,vi.ts,test-setup.ts}`
- Test: `frontend/apps/driver/src/App.test.tsx`
- Create: `frontend/packages/{api-client,ui,domain}/{package.json,tsconfig.json,src/index.ts}`
- Create: `lefthook.yml` (gốc repo)

**Interfaces:**
- Produces: tên package `@tms/admin`, `@tms/driver`, `@tms/api-client`, `@tms/ui`, `@tms/domain`; mỗi package có script `lint`, `typecheck`, `test` (app có thêm `dev`, `build`, `preview`). P06 điền `api-client` và `gen:api`.

- [ ] **Step 1: Kiểm cú pháp `pnpm -r lint typecheck test build`** (kết quả: chỉ chạy `lint`; chốt `pnpm verify`, Đ-30)

Lệnh ở tab 8 và `CLAUDE.md` gọi nhiều script trong một lệnh `pnpm -r`. Tạo workspace thử trong scratchpad với hai script in ra tên, chạy `pnpm -r a b` và xem pnpm 12 chạy cả hai script hay coi `b` là đối số của `a`. Nếu pnpm không hỗ trợ, dùng `pnpm -r --workspace-concurrency=1 run "/^(lint|typecheck|test|build)$/"`… — **dừng và hỏi chủ dự án** trước khi đổi lệnh trong tài liệu.

- [ ] **Step 2: File gốc của workspace**

`frontend/pnpm-workspace.yaml`:
```yaml
packages:
  - apps/*
  - packages/*
```
(Nếu pnpm 12 yêu cầu khai báo gói được chạy script cài đặt, thêm `lefthook` vào mục tương ứng theo thông báo của `pnpm i`.)

`frontend/package.json` (bản viết khi lập plan; bản thật ở `frontend/package.json` có thêm script `verify`, `prepare` và dùng ESLint 10 + `@eslint-react`, Đ-30):
```json
{
  "name": "tms-frontend",
  "private": true,
  "type": "module",
  "packageManager": "pnpm@12.23.0",
  "engines": { "node": ">=22.22.2" },
  "scripts": {
    "dev:admin": "pnpm --filter @tms/admin dev",
    "dev:driver": "pnpm --filter @tms/driver dev",
    "gen:api": "node -e \"console.log('gen:api chưa bật: sinh packages/api-client từ api/openapi.yaml ở P06-T01')\"",
    "format": "prettier --write .",
    "format:check": "prettier --check ."
  },
  "devDependencies": {
    "@eslint/js": "9.39.5",
    "@testing-library/dom": "10.4.2",
    "@testing-library/jest-dom": "8.0.0",
    "@testing-library/react": "16.3.3",
    "@types/node": "22.20.7",
    "@types/react": "19.3.3",
    "@types/react-dom": "19.3.0",
    "@vitejs/plugin-react": "6.3.0",
    "eslint": "9.39.5",
    "eslint-plugin-react": "7.37.5",
    "eslint-plugin-react-hooks": "7.1.1",
    "globals": "17.14.0",
    "jsdom": "31.0.1",
    "lefthook": "2.2.4",
    "prettier": "3.10.1",
    "typescript": "5.9.3",
    "typescript-eslint": "8.74.0",
    "vite": "8.4.0",
    "vitest": "5.1.2"
  }
}
```

`frontend/tsconfig.base.json`:
```json
{
  "compilerOptions": {
    "target": "ES2023",
    "lib": ["ES2023", "DOM", "DOM.Iterable"],
    "module": "ESNext",
    "moduleResolution": "bundler",
    "jsx": "react-jsx",
    "strict": true,
    "noUncheckedIndexedAccess": true,
    "noImplicitOverride": true,
    "exactOptionalPropertyTypes": true,
    "verbatimModuleSyntax": true,
    "isolatedModules": true,
    "skipLibCheck": true,
    "noEmit": true,
    "types": []
  }
}
```

`frontend/eslint.config.js` (đã đổi khi làm sang ESLint 10 + `@eslint-react`, Đ-30):
```js
import eslintReact from '@eslint-react/eslint-plugin';
import js from '@eslint/js';
import { defineConfig } from 'eslint/config';
import reactHooks from 'eslint-plugin-react-hooks';
import globals from 'globals';
import tseslint from 'typescript-eslint';

export default defineConfig(
  { ignores: ['**/dist/**', '**/node_modules/**', '**/coverage/**'] },
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      js.configs.recommended,
      tseslint.configs.strictTypeChecked,
      eslintReact.configs['recommended-type-checked'],
      reactHooks.configs.flat.recommended,
    ],
    languageOptions: {
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
      globals: { ...globals.browser },
    },
    rules: {
      '@typescript-eslint/no-explicit-any': 'error', // tab 9: cấm any
      '@eslint-react/dom-no-dangerously-set-innerhtml': 'error', // tab 9: cấm dangerouslySetInnerHTML
    },
  },
  {
    files: ['**/*.js'],
    extends: [js.configs.recommended],
    languageOptions: { globals: { ...globals.node } },
  },
);
```

`frontend/.prettierrc.json`:
```json
{ "singleQuote": true, "trailingComma": "all", "printWidth": 100 }
```

`frontend/.prettierignore`:
```
node_modules/
dist/
coverage/
pnpm-lock.yaml
```
Không tạo `frontend/.gitignore`: `.gitignore` gốc (T01) đã chặn `node_modules/`, `dist/`, `coverage/`; `pnpm-lock.yaml` phải commit.

- [ ] **Step 3: Kiểm thử đỏ cho hai app**

`frontend/apps/admin/src/App.test.tsx`:
```tsx
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { App } from './App';
import { vi as text } from './vi';

describe('App (admin)', () => {
  it('hiện tiêu đề tiếng Việt lấy từ vi.ts', () => {
    render(<App />);
    expect(screen.getByRole('heading', { name: text.title })).toBeInTheDocument();
  });
});
```

`frontend/apps/driver/src/App.test.tsx`:
```tsx
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { App } from './App';
import { vi as text } from './vi';

describe('App (driver)', () => {
  it('hiện tiêu đề tiếng Việt lấy từ vi.ts', () => {
    render(<App />);
    expect(screen.getByRole('heading', { name: text.title })).toBeInTheDocument();
  });
});
```

`frontend/apps/admin/src/test-setup.ts` và `frontend/apps/driver/src/test-setup.ts`:
```ts
import '@testing-library/jest-dom/vitest';
```

`frontend/apps/admin/package.json`:
```json
{
  "name": "@tms/admin",
  "private": true,
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "preview": "vite preview",
    "lint": "eslint .",
    "typecheck": "tsc -p tsconfig.json",
    "test": "vitest run"
  },
  "dependencies": {
    "@tms/api-client": "workspace:*",
    "@tms/domain": "workspace:*",
    "@tms/ui": "workspace:*",
    "antd": "6.7.2",
    "react": "19.3.1",
    "react-dom": "19.3.1"
  }
}
```

`frontend/apps/driver/package.json`: như admin nhưng `"name": "@tms/driver"` và **không có** `antd` (báo cáo công nghệ dòng 115).

`frontend/apps/admin/tsconfig.json` (driver giống hệt):
```json
{
  "extends": "../../tsconfig.base.json",
  "compilerOptions": { "types": ["vite/client", "vitest/globals"] },
  "include": ["src", "vite.config.ts"]
}
```

`frontend/apps/admin/vite.config.ts`:
```ts
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  base: '/',
  plugins: [react()],
  test: { environment: 'jsdom', setupFiles: ['./src/test-setup.ts'] },
});
```

`frontend/apps/driver/vite.config.ts`: như trên với `base: '/driver/'` (tab 9, báo cáo công nghệ dòng 89).

- [ ] **Step 4: Chạy thấy đỏ**

Run: `cd frontend; pnpm i; pnpm --filter @tms/admin test`
Expected: FAIL `Failed to resolve import "./App"`.

- [ ] **Step 5: Mã tối thiểu**

`frontend/apps/admin/src/vi.ts`:
```ts
export const vi = {
  title: 'Điều phối vận tải',
} as const;
```

`frontend/apps/admin/src/App.tsx`:
```tsx
import { ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import { vi as text } from './vi';

export function App() {
  return (
    <ConfigProvider locale={viVN}>
      <h1>{text.title}</h1>
    </ConfigProvider>
  );
}
```

`frontend/apps/admin/src/main.tsx` (driver giống hệt):
```tsx
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';

const root = document.getElementById('root');
if (root === null) throw new Error('#root not found');
createRoot(root).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
```

`frontend/apps/admin/index.html` (driver đổi `<title>`):
```html
<!doctype html>
<html lang="vi">
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>TMS – Điều phối</title>
  </head>
  <body>
    <div id="root"></div>
    <script type="module" src="/src/main.tsx"></script>
  </body>
</html>
```

`frontend/apps/driver/src/vi.ts`:
```ts
export const vi = {
  title: 'Ứng dụng tài xế',
} as const;
```

`frontend/apps/driver/src/App.tsx`:
```tsx
import { vi as text } from './vi';

export function App() {
  return <h1>{text.title}</h1>;
}
```

Ba package nguồn. `frontend/packages/domain/package.json` (`api-client`, `ui` đổi tên):
```json
{
  "name": "@tms/domain",
  "private": true,
  "type": "module",
  "exports": { ".": "./src/index.ts" },
  "scripts": {
    "lint": "eslint .",
    "typecheck": "tsc -p tsconfig.json",
    "test": "vitest run --passWithNoTests"
  }
}
```

`frontend/packages/domain/tsconfig.json` (ba package giống hệt):
```json
{ "extends": "../../tsconfig.base.json", "include": ["src"] }
```

`frontend/packages/domain/src/index.ts`:
```ts
// Mã trạng thái, nhãn hiển thị, định dạng số/ngày theo kiểu Việt Nam (tab 9). Điền từ P06.
export {};
```
`frontend/packages/ui/src/index.ts`:
```ts
// Theme và thành phần dùng chung, nhãn tiếng Việt (tab 9). Điền từ P06.
export {};
```
`frontend/packages/api-client/src/index.ts`:
```ts
// Client sinh từ api/openapi.yaml bằng openapi-typescript + openapi-fetch (tab 9). Điền ở P06-T01.
export {};
```

- [ ] **Step 6: Chạy xanh toàn workspace**

Run: `cd frontend; pnpm i; pnpm exec prettier --write .; pnpm verify` (hoặc lệnh đã chốt ở Step 1)
Expected: mọi package xanh; có `apps/admin/dist/index.html` và `apps/driver/dist/index.html`; trong `apps/driver/dist/index.html` đường dẫn script bắt đầu bằng `/driver/`.

- [ ] **Step 7: Kiểm luật ESLint thật sự chặn**

Tạm thêm vào `apps/admin/src/App.tsx` dòng `const x: any = 1;` và `<div dangerouslySetInnerHTML={{ __html: '' }} />`, chạy `pnpm --filter @tms/admin lint`.
Expected: lỗi `@typescript-eslint/no-explicit-any` và `@eslint-react/dom-no-dangerously-set-innerhtml`. Bỏ hai dòng thử.

- [ ] **Step 8: lefthook**

`lefthook.yml` ở gốc repo:
```yaml
pre-commit:
  parallel: true
  commands:
    frontend-eslint:
      root: "frontend/"
      glob: "*.{ts,tsx,js}"
      run: pnpm exec eslint {staged_files}
    frontend-prettier:
      root: "frontend/"
      glob: "*.{ts,tsx,js,json,css,md,yaml,html}"
      run: pnpm exec prettier --check {staged_files}
```
Thêm script `"prepare": "lefthook install"` vào `frontend/package.json`. Chạy `pnpm i` lại, kiểm `.git/hooks/pre-commit` đã có.

- [ ] **Step 9: spec-reviewer, tms-done-check, commit**

```powershell
git switch -c chore/P00-frontend-workspace
git add frontend lefthook.yml
git commit -m "chore(frontend): P00-T03 pnpm workspace admin, driver và ba package dùng chung"
```

---

### Task P00-T04: CI cho pull request và quy trình repo

**Files:**
- Create: `.github/workflows/pr.yml`
- Create: `.github/dependabot.yml`
- Create: `.github/pull_request_template.md`
- Modify: `.gitignore` (gốc, đủ Java, Node, `.env`, `dist/`)
- Modify (Đ-30, phần nhánh và Redis): `docs/09-quy-chuan-phat-trien.md:51`, `docs/08-ha-tang-van-hanh.md:54,85,95`, `docs/bao-cao-cong-nghe.md:149,480`, `docs/adr/ADR-20-redis-cache-va-kenh-tin.md` (dòng Lịch sử), `docs/11-adr.md:61`, `docs/dinh-chinh-dac-ta.md` (Đ-30), `docs/plan/README.md:111-112`, `docs/plan/P03-ha-tang-aws-cicd.md:63`

**Interfaces:**
- Consumes: `./mvnw -B verify` (T01), `pnpm verify` (T03).
- Produces: ba job `backend`, `frontend`, `security`; chỗ để job `api-contract` bật ở P01-T03.

- [ ] **Step 1: Tra phiên bản action và ghim theo mã commit**

Với mỗi action dưới đây, tra bản phát hành mới nhất trên GitHub (`https://api.github.com/repos/<owner>/<repo>/releases/latest`, rồi `…/git/ref/tags/<tag>` lấy SHA) và ghim dạng `owner/repo@<sha> # vX.Y.Z`: `actions/checkout`, `actions/setup-java`, `actions/setup-node`, `pnpm/action-setup`, `gitleaks/gitleaks-action`, `aquasecurity/trivy-action`. Ghim SHA vì tag của action bên thứ ba có thể bị đổi (đã xảy ra với `trivy-action` năm 2026). Semgrep chạy bằng ảnh `semgrep/semgrep` ghim tag cụ thể.

- [ ] **Step 2: `.github/workflows/pr.yml`**

```yaml
name: pr
on:
  pull_request:
    branches: [master]
permissions:
  contents: read
concurrency:
  group: pr-${{ github.event.pull_request.number }}
  cancel-in-progress: true

jobs:
  backend:            # tab 8 § CI/CD bước 1
    runs-on: ubuntu-latest
    defaults: { run: { working-directory: backend } }
    steps:
      - uses: actions/checkout@<sha> # vX
      - uses: actions/setup-java@<sha> # vX
        with: { distribution: corretto, java-version: '25', cache: maven }
      - run: ./mvnw -B verify

  frontend:           # tab 8 § CI/CD bước 2
    runs-on: ubuntu-latest
    defaults: { run: { working-directory: frontend } }
    steps:
      - uses: actions/checkout@<sha> # vX
      - uses: pnpm/action-setup@<sha> # vX
        with: { package_json_file: frontend/package.json }
      - uses: actions/setup-node@<sha> # vX
        with: { node-version: '22', cache: pnpm, cache-dependency-path: frontend/pnpm-lock.yaml }
      - run: pnpm install --frozen-lockfile
      - run: pnpm verify

  # api-contract:     # tab 8 § CI/CD bước 3 — bật ở P01-T03 khi có OpenApiExportIT
  #   needs: backend
  #   git diff --exit-code api/openapi.yaml; oasdiff breaking so với master

  security:           # tab 8 § CI/CD bước 4
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@<sha> # vX
        with: { fetch-depth: 0 }
      - uses: gitleaks/gitleaks-action@<sha> # vX
        env: { GITHUB_TOKEN: '${{ secrets.GITHUB_TOKEN }}' }
      - name: Semgrep (Java, TypeScript, OWASP)
        run: >
          docker run --rm -v "$PWD:/src" -w /src semgrep/semgrep:<tag>
          semgrep scan --error --metrics=off
          --config p/java --config p/typescript --config p/owasp-top-ten
      - uses: aquasecurity/trivy-action@<sha> # vX
        with:
          scan-type: fs
          scan-ref: .
          severity: HIGH,CRITICAL
          exit-code: '1'
          ignore-unfixed: true
```

Lệnh frontend dùng đúng lệnh đã chốt ở P00-T03 Step 1.

- [ ] **Step 3: `.github/dependabot.yml`**

```yaml
version: 2
updates:
  - package-ecosystem: maven
    directory: /backend
    schedule: { interval: weekly }
    open-pull-requests-limit: 5
  - package-ecosystem: npm
    directory: /frontend
    schedule: { interval: weekly }
    open-pull-requests-limit: 5
  - package-ecosystem: docker-compose
    directory: /infra
    schedule: { interval: weekly }
  - package-ecosystem: github-actions
    directory: /
    schedule: { interval: weekly }
```
(Docker: ảnh nằm trong `compose.local.yaml`, nên dùng hệ `docker-compose`; kiểm lại tên hệ trong tài liệu Dependabot khi làm. `Dockerfile` của ứng dụng có ở P03 thì thêm `docker`.)

- [ ] **Step 4: `.github/pull_request_template.md`**

```markdown
## Mã

Chức năng / task: <!-- vd. P05-T03, MDM-02 -->
BR: <!-- vd. BR-07, BR-08; không có thì ghi "–" -->

## Thay đổi

-

## Căn cứ

<!-- docs/<file>.md:<dòng> cho bảng, endpoint, sự kiện, quyền, BR được dùng -->

## Kiểm tra

- [ ] Migration: có / không
- [ ] `api/openapi.yaml` đã sinh lại và commit (nếu đổi API)
- [ ] Tab tài liệu đã cập nhật: <!-- tab nào, Đ-xx/ADR nào -->
- [ ] Ảnh chụp màn hình (nếu đổi giao diện)
- [ ] Thư viện mới và lý do chọn (nếu có)
- [ ] Kết quả `spec-reviewer`: <!-- không có vi phạm / đã sửa những gì -->
- [ ] `./mvnw verify` và `pnpm verify` xanh
```

- [ ] **Step 5: `.gitignore` gốc**

```
# Java
backend/target/
*.class
*.log
# Node
node_modules/
dist/
coverage/
# IDE, hệ điều hành
.idea/
*.iml
.vscode/
.DS_Store
Thumbs.db
# Bí mật
.env
.env.*
!.env.example
```
Bỏ `backend/.gitignore` (đã gộp).

- [ ] **Step 6: Sửa tài liệu cho nhánh `master` và `redis:8` (Đ-30)**

- `docs/09-quy-chuan-phat-trien.md:51`: `nhánh ngắn từ \`main\`` → `nhánh ngắn từ \`master\` (Đ-30)`.
- `docs/08-ha-tang-van-hanh.md:54`: chú thích → `# chỉ làm cache và kênh tin (ADR-20); ảnh redis:8 (Đ-30)`; dòng 85 và 95: `main` → `master`.
- `docs/bao-cao-cong-nghe.md:149`: `Merge vào \`main\`` → `Merge vào \`master\``; dòng 480: ghi "đã chọn `redis:8` (Đ-30)".
- `docs/adr/ADR-20-redis-cache-va-kenh-tin.md` mục Lịch sử: thêm `- 2026-11-28: chủ dự án chọn ảnh \`redis:8\` (ghim \`8.12.0\`) cho compose và Testcontainers (Đ-30).`
- `docs/11-adr.md:61`: bỏ dòng ADR-20 khỏi "Việc còn mở".
- `docs/plan/README.md:111-112` và `docs/plan/P03-ha-tang-aws-cicd.md:63`: ghi đã chốt.
- `docs/dinh-chinh-dac-ta.md` Đ-30: thêm phần "Nhánh chính" và "Ảnh Redis", cập nhật cột "Tab bị ảnh hưởng" ở bảng tổng.

- [ ] **Step 7: Kiểm cú pháp workflow trên máy**

Run: `pnpm dlx @action-validator/cli@<ghim> .github/workflows/pr.yml` (tra bản trên npm trước) hoặc, nếu không có công cụ, đọc lại YAML bằng `node -e` parse.
Expected: không lỗi cú pháp. Xanh thật sự chỉ biết khi PR thử chạy trên GitHub (sau khi chủ dự án cho push).

- [ ] **Step 8: spec-reviewer, tms-done-check, commit**

```powershell
git switch -c chore/P00-ci-pr
git add .github .gitignore docs
git rm backend/.gitignore
git commit -m "ci: P00-T04 kiểm tra pull request, Dependabot, mẫu PR; chốt nhánh master và redis:8 (Đ-30)"
```

---

### Task P00-T05: README chạy trong 10 phút

**Files:**
- Create: `README.md`
- Modify: `CLAUDE.md` § Planned commands (bỏ "not yet verified" cho lệnh đã chạy được), § Current state (đã có mã khung)
- Modify: `AGENTS.md` (nếu lệnh khác với lệnh đã kiểm)
- Modify: `docs/plan/README.md` (P00 → `XONG (yyyy-mm-dd)`)

- [ ] **Step 1: Viết `README.md`**

```markdown
# TMS – An Logistics Vina

Hệ thống Quản lý & Điều phối Vận tải. Đặc tả ở [`docs/`](docs/00-tong-quan.md), kế hoạch ở [`docs/plan/`](docs/plan/README.md), quy tắc cho agent ở [`AGENTS.md`](AGENTS.md).

## Cần cài

| Công cụ | Phiên bản |
| --- | --- |
| Amazon Corretto | 25 |
| Docker Desktop (hoặc Docker Engine + Compose) | bản mới |
| Node.js | ≥ 22.22 |
| pnpm | 12.23.0 (`npm i -g pnpm@12.23.0`) |

Maven không cần cài: dùng `backend/mvnw`.

## Chạy trên máy

1. `Copy-Item infra/.env.example infra/.env` rồi đổi mật khẩu.
2. `docker compose -f infra/compose.local.yaml --env-file infra/.env up -d`
3. Nạp biến từ `infra/.env` vào shell, rồi `cd backend; ./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"`; kiểm `http://localhost:8080/actuator/health`.
4. `cd frontend; pnpm i; pnpm dev:admin` (web điều phối) hoặc `pnpm dev:driver` (ứng dụng tài xế).

## Kiểm thử

- Máy chủ: `cd backend; ./mvnw verify` (kiểm thử đơn vị, kiểm thử tích hợp trên PostGIS và Redis thật qua Testcontainers, Spotless, JaCoCo). Cần Docker.
- Định dạng Java: `./mvnw spotless:apply`.
- Giao diện: `cd frontend; pnpm verify`.
```
(Lệnh ở bước 3 và mục Kiểm thử chép đúng lệnh đã chạy được ở T01–T03.)

- [ ] **Step 2: Cập nhật `CLAUDE.md`**

Đổi tiêu đề `## Planned commands (… not yet verified)` thành `## Commands` và chỉ giữ chữ "chưa kiểm" cạnh lệnh chưa chạy thật (`pnpm gen:api` vẫn là thông báo tạm). Sửa § Current state: repo đã có khung `backend/`, `frontend/`, `infra/compose.local.yaml`, CI.

- [ ] **Step 3: Kiểm tiêu chí ra phase (verification-before-completion)**

```powershell
cd backend; ./mvnw -B verify
cd ../frontend; pnpm verify
git grep -n -i -E "gradle|lombok|next\b|\"next\"" -- backend frontend
```
Expected: hai lệnh đầu `BUILD SUCCESS` / không lỗi; lệnh ba không có kết quả trong mã (chỉ được có trong `docs/`). CI trên PR thử xanh mọi job.

- [ ] **Step 4: Đặt P00 `XONG` trong `docs/plan/README.md`**, ghi điểm chặn còn mở (bucket file xuất → P08).

- [ ] **Step 5: spec-reviewer, tms-done-check, commit**

```powershell
git switch -c chore/P00-readme
git add README.md CLAUDE.md AGENTS.md docs/plan/README.md
git commit -m "docs: P00-T05 README chạy trong 10 phút, lệnh đã kiểm trong CLAUDE.md"
```

## Tiêu chí ra phase (từ file phase)

- [ ] `./mvnw verify` và `pnpm verify` xanh trên máy và CI.
- [ ] Phiên bản mọi thư viện ngoài BOM ghim trong `pom.xml` / `package.json`, lý do chọn ghi trong PR (bảng phiên bản ở mục Căn cứ).
- [ ] Không có Gradle, Lombok, Next.js.
