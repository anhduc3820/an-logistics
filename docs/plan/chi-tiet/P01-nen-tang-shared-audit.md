# P01 · Nền tảng `shared`, ranh giới phân hệ, outbox, cache, nhật ký thao tác – plan chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dựng mọi cơ chế dùng chung cho 14 phân hệ và bật kiểm tra kiến trúc tự động trước khi có dòng nghiệp vụ đầu tiên. Gồm ranh giới Modulith + ArchUnit, migration nền và quyền DB, lỗi RFC 9457, ID và mã hiển thị, chống gửi trùng, outbox, cache Redis, ShedLock, nhật ký thao tác BR-30.

**Architecture:** 14 package gốc `vn.anlogistics.tms.<module>`; mỗi package có `package-info.java` với `@ApplicationModule(allowedDependencies=…)` khớp tab 1. `shared` là phân hệ đóng, công bố `shared` (gốc) và named interface `events`. Hạ tầng dùng chung (bộ lọc, advice, cấu hình) nằm trong `shared.web`, `shared.infrastructure` và không công bố cho phân hệ khác. Kiểm thử tích hợp dùng chung `IntegrationTestBase`: PostGIS, Redis và RustFS chạy một lần cho mọi lớp IT; Flyway chạy bằng `tms_owner`, ứng dụng chạy bằng `tms_app`.

**Tech Stack:** Spring Boot 4.1.3, Spring Modulith 2.1.3 (core, jdbc, test), ArchUnit 1.5.1, Flyway (BOM Boot), Testcontainers 2 (BOM Boot), uuid-creator 6.1.1, ShedLock 7.12.0, Spring Data Redis (Lettuce), springdoc 3.1.1, REST Assured 7.0.0. Tất cả đã ghim trong `backend/pom.xml` ở P00.

## Global Constraints

- 14 phân hệ, tên package gốc: `shared`, `settings`, `identity`, `audit`, `notification`, `masterdata`, `fleet`, `order`, `dispatch`, `execution`, `tracking`, `documents`, `settlement`, `reporting` (ADR-01). Schema trùng tên, riêng `order` dùng schema `ordering`.
- Chiều gọi trực tiếp chỉ theo cột "Được gọi trực tiếp" ở tab 1; nghe sự kiện không tạo phụ thuộc vì sự kiện nằm ở `shared.events.<phân hệ phát>` (ADR-24).
- `domain/` không import Spring; `@Transactional` chỉ ở `..application..`; không Lombok; không `@PreAuthorize`/`@Secured`; không gọi `Instant.now()` và các hàm `now()` khác ngoài cấu hình `Clock`.
- Bảng: snake_case số nhiều; khoá chính `uuid` sinh UUIDv7; `timestamptz`; liệt kê `text` + `CHECK`; bảng nghiệp vụ sửa được có `<cột chung>` (tab 3 dòng 49–53).
- Migration `V{yyyyMMddHHmm}__{schema}_{mô_tả}.sql`; dữ liệu khởi tạo `R__`; không sửa migration đã commit.
- Lỗi: Problem Details RFC 9457 `{type,title,status,detail,code,errors[],requestId}`; lỗi 500 chỉ trả `requestId`.
- Không log số điện thoại (che `+84****5678`), toạ độ, mật khẩu, cookie, URL ký sẵn.
- Redis chỉ làm cache và kênh tin; mất Redis thì đọc thẳng PostgreSQL; health của Redis không làm `/actuator/health` DOWN.
- Kiểm thử tích hợp chạy trên CI (máy phát triển chưa có Docker, chủ dự án cho bỏ qua). Trên máy chỉ chạy `./mvnw verify -DskipITs`, phần còn lại do CI của PR kiểm.

---

## Căn cứ

| Nội dung | Nguồn |
| --- | --- |
| Nguyên tắc kiến trúc (một JAR, không chia bảng, outbox, không trạng thái trong tiến trình) | `docs/01-kien-truc.md:35-44` |
| 14 phân hệ và bảng "Được gọi trực tiếp" | `docs/01-kien-truc.md:46-67` |
| Cấu trúc trong phân hệ, `shared.events.<m>`, ArchUnit quyền phát | `docs/01-kien-truc.md:69-87`; `docs/adr/ADR-24-hop-dong-su-kien-trong-shared.md:18-27,40` |
| Việc nền: ShedLock, `Actor.system()`, phát lại sự kiện mỗi 1 phút | `docs/01-kien-truc.md:89-103` |
| Modulith verify trong build; ArchUnit bổ sung | `docs/adr/ADR-01-modular-monolith-spring-modulith.md:15-26` |
| PostgreSQL 18 + PostGIS 3.6, schema theo phân hệ, `tms_app` không có quyền DDL | `docs/adr/ADR-03-postgresql-postgis-schema-theo-phan-he.md:15-28` |
| Outbox Modulith trong `shared.event_publication`, listener idempotent, phát lại 1 phút, xoá sau 30 ngày | `docs/adr/ADR-04-outbox-su-kien-trong-postgresql.md:14-25` |
| UUIDv7, mã hiển thị `DH-yyMM-nnnnn`, `CX-yyMM-nnnnn`, đếm lại theo tháng | `docs/adr/ADR-14-khoa-chinh-uuidv7.md:15-22`; `docs/03-co-so-du-lieu.md:11-12` |
| Quy ước bảng, cột chung | `docs/03-co-so-du-lieu.md:5-20,46-54` |
| DDL `audit.audit_log` và trigger chặn sửa/xoá | `docs/03-co-so-du-lieu.md:308-327` |
| Bảng thư viện nằm ở schema `shared` (`event_publication`, `shedlock`, `spring_session*`, `flyway_schema_history`) | `docs/03-co-so-du-lieu.md:329` |
| Thời hạn lưu `event_publication`, bảng kỹ thuật | `docs/03-co-so-du-lieu.md:359-361` |
| Quyền DB `tms_owner`, `tms_app`, `tms_readonly` | `docs/03-co-so-du-lieu.md:376-386`; `docs/dinh-chinh-dac-ta.md:394-406` (Đ-09) |
| Migration Flyway, `R__` "chỉ thêm khi chưa có" | `docs/03-co-so-du-lieu.md:388-397` |
| DDL `shared.companies`, `shared.branches` | `docs/dinh-chinh-dac-ta.md:511-522` (Đ-13); thêm cột `transport_license_no`, `address_text`, `phone`: `docs/dinh-chinh-dac-ta.md:880` (Đ-18) |
| DDL `shared.idempotency_keys` (khác `request_hash` → 409 `DUPLICATE`) | `docs/dinh-chinh-dac-ta.md:154-163` (Đ-05) |
| DDL `shared.code_counters` | `docs/dinh-chinh-dac-ta.md:269-277` (Đ-05, Đ-27) |
| Vòng phụ thuộc do nghe sự kiện → `shared.events` | `docs/dinh-chinh-dac-ta.md:1172-1191` (Đ-28) |
| Quy ước API, `Idempotency-Key`, `X-Request-Id`, OpenAPI export | `docs/04-api-su-kien.md:5-19` |
| Mã lỗi | `docs/04-api-su-kien.md:21-33`; ví dụ `type`: `docs/04-api-su-kien.md:37-48` |
| Cách phát và nhận sự kiện, idempotent, tối đa 10 lần | `docs/04-api-su-kien.md:150-163` |
| Bảo mật ứng dụng (FAIL_ON_UNKNOWN_PROPERTIES, lỗi 500, Actuator, log) | `docs/07-bao-mat.md:103-114` |
| Log JSON có `requestId`, `userId`; cảnh báo `FAILED` > 10 phút; Redis health | `docs/08-ha-tang-van-hanh.md:135,144,147,151` |
| Redis: khoá cache, `transactionAware`, `CacheErrorHandler`, số đo `tms.cache.errors` | `docs/bao-cao-cong-nghe.md:153-188`; `docs/adr/ADR-20-redis-cache-va-kenh-tin.md` |
| Cơ chế dùng chung (AuditRecord đồng bộ cùng giao dịch, IdGenerator, CodeGenerator, Clock) | `docs/bao-cao-cong-nghe.md:403-416` |
| Công cụ kiểm thử tầng Kiến trúc, Phân hệ và sự kiện | `docs/09-quy-chuan-phat-trien.md:62-66` |
| BR-30 | `docs/02-nghiep-vu.md:172` |

## Lệch so với đặc tả

1. **Idempotency-Key cùng khoá, khác thân yêu cầu.** Plan P01-T04 ghi trả 422; Đ-05 (`docs/dinh-chinh-dac-ta.md:163`) ghi 409 `DUPLICATE`. Làm theo tài liệu (409 `DUPLICATE`) và sửa câu trong `docs/plan/P01-nen-tang-shared-audit.md` ở PR của T04.
2. **Thứ tự T05 và T06.** Việc phát lại sự kiện (T05) là việc nền cần ShedLock, mà ShedLock thuộc T06. Làm T06 trước T05. Nội dung hai task không đổi.
3. **Thiếu `Idempotency-Key` ở POST tạo mới.** Tài liệu chỉ nói POST tạo mới "nhận" header, không nói thiếu header thì làm gì. **Chủ dự án chốt (2026-11-29):** header không bắt buộc; thiếu thì xử lý như bình thường. Ghi vào tab 4 dòng 13 và mục Đ-31 trong PR của T04.
4. **`title` trong Problem Details.** Tab 4 có một ví dụ tiêu đề tiếng Việt nhưng không có danh mục tiêu đề cho từng mã. Tab 4 dòng 14 nói giao diện hiển thị tiếng Việt theo `code`. Vì vậy `title` dùng cụm chuẩn của mã HTTP (vd. `Unprocessable Content`), không tự đặt câu tiếng Việt. `type` theo mẫu ở ví dụ: `https://tms.anlogistics.vn/errors/<code viết thường, gạch ngang>`.
5. **Tên số đo sự kiện lỗi.** Tab 8 yêu cầu cảnh báo "có bản ghi `FAILED` quá 10 phút" nhưng không đặt tên số đo. Dùng gauge `tms.events.failed` (số bản ghi `FAILED` cũ hơn 10 phút) và counter `tms.events.exhausted` (bản ghi đã hết 10 lần phát lại), cùng kiểu đặt tên `tms.cache.errors`.
6. **Extension `postgis`.** `tms_owner` không phải siêu người dùng nên không tạo được `postgis`, vì postgis không phải extension "trusted". Migration viết `create extension if not exists`: lệnh này thành công khi extension đã có sẵn. Cục bộ thì script `infra/local/db-init` tạo trước; kiểm thử thì ảnh `postgis/postgis` đã có sẵn postgis trong DB mặc định. Trên AWS, P03 tạo extension bằng siêu người dùng lúc dựng máy. `pg_trgm` là extension "trusted" nên `tms_owner` tự tạo được.
7. **Bảng `shared.processed_events` cho listener idempotent** (T05) chưa có trong tài liệu. Đề xuất một bảng chung `(listener, event_id)` để mọi listener kiểm trùng theo `eventId`. **Chủ dự án chốt (2026-11-29):** thêm bảng chung. Trong PR của T05: ghi DDL vào mục Đ-31, thêm tên bảng vào tab 3 (dòng 337 và bảng thời hạn lưu: dọn sau 30 ngày như `event_publication`).
8. **P01-T08 (thử Web Push, ADR-16):** **chủ dự án chốt (2026-11-29)** dời sang trước P09 (nơi dùng Web Push). Sửa `docs/plan/P01-nen-tang-shared-audit.md` (bỏ T08) và `docs/plan/P09-chuyen-tai-xe-thong-bao.md` (thêm bước thử) trong PR của T01.

## Cách chia nhánh và kiểm

| Task | Nhánh | Kiểm trên máy | Kiểm trên CI |
| --- | --- | --- | --- |
| T01 | `chore/P01-module-boundaries` | `ModularityTests`, `ArchitectureRulesTest` (không cần Docker) | toàn bộ |
| T02 | `chore/P01-base-migrations` | biên dịch, Spotless | `MigrationIT` (gồm cả kiểm quyền DB của `tms_app`, `tms_readonly`) |
| T03 | `chore/P01-shared-core` | unit test của `PhoneMasker`, `ProblemDetailsFactory` | `ErrorHandlingIT`, `RequestIdIT`, `OpenApiExportIT` |
| T04 | `chore/P01-codes-idempotency` | unit test | `CodeGeneratorIT`, `IdempotencyIT` |
| T06 | `chore/P01-cache-scheduling` | unit test của khoá cache | `CacheFallbackIT`, `ShedLockIT` |
| T05 | `chore/P01-event-outbox` | unit test | `EventOutboxIT` |
| T07 | `feat/PLT-04-audit-log` | unit test | `AuditLogIT` (BR-30) |

Mỗi nhánh tách từ `master` sau khi PR trước đã merge; nếu PR trước chưa merge thì tách từ nhánh trước (nối tiếp như P00). Trước mỗi commit: `spec-reviewer`, `tms-done-check`. Hỏi chủ dự án trước khi push và mở PR. Mỗi PR dưới ~400 dòng, không tính `api/openapi.yaml`.

---

### Task P01-T01: 14 phân hệ và kiểm tra kiến trúc

**Files:**
- Create: `backend/src/main/java/vn/anlogistics/tms/<module>/package-info.java` cho 14 phân hệ
- Create: `backend/src/main/java/vn/anlogistics/tms/shared/events/package-info.java` (`@NamedInterface("events")`)
- Create: `backend/src/main/java/vn/anlogistics/tms/shared/events/<module>/package-info.java` cho 8 phân hệ có phát sự kiện ở tab 4: `order`, `dispatch`, `execution`, `tracking`, `fleet`, `documents`, `settlement`, `identity`; `notification`, `audit`, `masterdata`, `settings`, `reporting` không phát sự kiện giữa phân hệ ở giai đoạn 1 nên chưa tạo
- Test: `backend/src/test/java/vn/anlogistics/tms/ModularityTests.java`
- Test: `backend/src/test/java/vn/anlogistics/tms/ArchitectureRulesTest.java`
- Test fixture: `backend/src/test/java/vn/anlogistics/tms/archfixture/…` (chỉ trong lúc chứng minh luật bắt lỗi, xoá trước commit)
- Modify: `docs/plan/README.md` (P01 → `ĐANG LÀM (P01-T01)`)

**Interfaces:**
- Produces: tên phân hệ để mọi phase sau dùng trong `allowedDependencies`; named interface `shared :: events`; hai bộ kiểm thử chạy trong `./mvnw verify` (Surefire, không cần Docker).

Bảng `allowedDependencies` (chép từ `docs/01-kien-truc.md:50-65`; mọi phân hệ được gọi `settings`; `shared :: events` cho phân hệ phát hoặc nghe sự kiện):

| Phân hệ | `allowedDependencies` |
| --- | --- |
| `shared` | `{}` |
| `settings` | `shared` |
| `identity` | `shared`, `shared :: events`, `settings` |
| `audit` | `shared`, `settings` |
| `notification` | `shared`, `shared :: events`, `identity`, `settings` |
| `masterdata` | `shared`, `settings` |
| `fleet` | `shared`, `shared :: events`, `masterdata`, `settings`, `identity` |
| `order` | `shared`, `shared :: events`, `masterdata`, `settings` |
| `dispatch` | `shared`, `shared :: events`, `order`, `fleet`, `masterdata`, `settings` |
| `execution` | `shared`, `shared :: events`, `dispatch`, `settings` |
| `tracking` | `shared`, `shared :: events`, `fleet`, `settings` |
| `documents` | `shared`, `shared :: events`, `order`, `settings` |
| `settlement` | `shared`, `shared :: events`, `masterdata`, `settings` |
| `reporting` | `shared`, `shared :: events`, `settings` |

- [ ] **Step 1: Kiểm thử đỏ**

`ModularityTests.java`:
```java
package vn.anlogistics.tms;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

    static final ApplicationModules MODULES = ApplicationModules.of(TmsApplication.class);

    @Test
    void moduleBoundariesFollowTab1DependencyTable() {
        MODULES.verify();
    }

    @Test
    void hasFourteenModules() {
        org.assertj.core.api.Assertions.assertThat(MODULES.stream().map(m -> m.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "shared", "settings", "identity", "audit", "notification", "masterdata", "fleet",
                        "order", "dispatch", "execution", "tracking", "documents", "settlement", "reporting");
    }
}
```

`ArchitectureRulesTest.java` (ArchUnit JUnit 5, `@AnalyzeClasses(packages = "vn.anlogistics.tms", importOptions = DoNotIncludeTests.class)`), mỗi luật một `@ArchTest`:
- `domainHasNoSpring`: lớp trong `..domain..` không phụ thuộc `org.springframework..`.
- `noWallClockCalls`: không lớp nào gọi `Instant.now()`, `LocalDateTime.now()`, `LocalDate.now()`, `ZonedDateTime.now()`, `OffsetDateTime.now()`, `LocalTime.now()`, `System.currentTimeMillis()`; ngoại lệ là lớp có tên `ClockConfig` trong `vn.anlogistics.tms.shared..`.
- `noPreAuthorize`: không dùng `@PreAuthorize`, `@PostAuthorize`, `@Secured`, `@RolesAllowed`.
- `transactionalOnlyInApplication`: phương thức hoặc lớp gắn trực tiếp `@Transactional` (cả `org.springframework.transaction.annotation` lẫn `jakarta.transaction`) chỉ nằm trong `..application..`.
- `noLombok`: không phụ thuộc `lombok..`.
- `eventsCreatedOnlyByOwningModule`: với mỗi phân hệ `m`, lời gọi constructor của lớp trong `vn.anlogistics.tms.shared.events.m..` chỉ đến từ lớp trong `vn.anlogistics.tms.m..` (dựng luật động bằng `ArchCondition` duyệt `JavaConstructorCall`).
- `noCrossModuleInternals`: lớp trong `vn.anlogistics.tms.(*)..` không truy cập `vn.anlogistics.tms.(*).(web|application|domain|infrastructure)..` của phân hệ khác. Viết bằng `SlicesRuleDefinition` hoặc `ArchCondition` so tên phân hệ.

Mọi luật có `.allowEmptyShould(true)`, vì lúc này chưa có lớp nào trong các package đó.

- [ ] **Step 2: Chạy thấy đỏ**

Run: `cd backend; ./mvnw -B test "-Dtest=ModularityTests"`
Expected: `hasFourteenModules` FAIL (chỉ có root package, Modulith không thấy phân hệ nào).

- [ ] **Step 3: Tạo 14 `package-info.java`**

Mẫu (`dispatch`):
```java
@ApplicationModule(
        displayName = "dispatch",
        allowedDependencies = {"shared", "shared :: events", "order", "fleet", "masterdata", "settings"})
@NullMarked
package vn.anlogistics.tms.dispatch;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
```
`shared/events/package-info.java`:
```java
@NamedInterface("events")
@NullMarked
package vn.anlogistics.tms.shared.events;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.NamedInterface;
```
Kiểm bằng kiểm thử: named interface trên `shared.events` có tự gồm các package con `shared.events.<m>` không. Nếu không, gắn `@NamedInterface("events")` lên từng `shared/events/<m>/package-info.java`.

Một package không có lớp nào thì Modulith không coi là phân hệ. Mỗi phân hệ cần ít nhất một lớp: tạo `<Module>Api.java` rỗng, kiểu `public interface DispatchApi {}`, kèm Javadoc một dòng trỏ tới tab 1. Riêng `shared` không có `SharedApi`; package gốc của nó sẽ có lớp từ T03.

- [ ] **Step 4: Chạy xanh**

Run: `./mvnw -B test "-Dtest=ModularityTests,ArchitectureRulesTest"`
Expected: PASS cả hai.

- [ ] **Step 5: Chứng minh luật bắt lỗi**

Thêm lần lượt từng vi phạm vào `src/main/java`, chạy kiểm thử, xác nhận đỏ đúng luật, rồi xoá:
1. Một lớp trong `order` gọi `DispatchApi`: Modulith báo `order` không được phụ thuộc `dispatch`.
2. Một lớp `vn.anlogistics.tms.order.domain.Bad` import `org.springframework.stereotype.Component`.
3. Một lớp gọi `Instant.now()`.
4. Record `shared.events.dispatch.Probe` được tạo trong `vn.anlogistics.tms.order..`.

Ghi kết quả (tên luật đỏ) vào mô tả PR.

- [ ] **Step 6: verify, spec-reviewer, tms-done-check, commit**

```powershell
cd backend; ./mvnw -B verify -DskipITs
git switch -c chore/P01-module-boundaries
git add backend docs/plan
git commit -m "chore(arch): P01-T01 14 phân hệ, Modulith verify và luật ArchUnit"
```

---

### Task P01-T02: Migration nền và hạ tầng kiểm thử tích hợp

**Files:**
- Create: `backend/src/main/resources/db/migration/V202612010900__shared_create_schemas.sql`
- Create: `backend/src/main/resources/db/migration/V202612010910__shared_create_companies_branches.sql`
- Create: `backend/src/main/resources/db/migration/R__shared_seed_company.sql`
- Modify: `backend/src/main/resources/application.yaml` (Flyway `default-schema: shared`, `create-schemas: true`)
- Create: `backend/src/test/resources/db/test-roles.sql`
- Create: `backend/src/test/java/vn/anlogistics/tms/IntegrationTestBase.java`
- Modify: `backend/src/test/java/vn/anlogistics/tms/TestcontainersConfiguration.java` → gộp vào `IntegrationTestBase`, xoá file cũ
- Modify: `backend/src/test/java/vn/anlogistics/tms/TmsApplicationIT.java` (kế thừa `IntegrationTestBase`)
- Test: `backend/src/test/java/vn/anlogistics/tms/shared/MigrationIT.java`
- Modify: `infra/local/db-init/01-roles.sh` (không đổi; kiểm lại cho khớp script kiểm thử)

**Interfaces:**
- Produces: `abstract class IntegrationTestBase` (annotation `@SpringBootTest(webEnvironment = RANDOM_PORT)`, `@ActiveProfiles("test")`; trường `protected JdbcClient ownerJdbc()` để kiểm quyền), container tĩnh `POSTGIS`, `REDIS`, `RUSTFS`. Mọi IT sau kế thừa lớp này.

- [ ] **Step 1: Kiểm thử đỏ** – `MigrationIT`:
```java
class MigrationIT extends IntegrationTestBase {

    @Autowired JdbcClient jdbc; // chạy bằng tms_app

    @Test
    void allFourteenSchemasExist() {
        var schemas = jdbc.sql("select schema_name from information_schema.schemata").query(String.class).set();
        assertThat(schemas).contains("shared", "settings", "identity", "audit", "notification", "masterdata",
                "fleet", "ordering", "dispatch", "execution", "tracking", "documents", "settlement", "reporting");
    }

    @Test
    void appRoleCannotCreateTables() {
        assertThatThrownBy(() -> jdbc.sql("create table shared.x(id int)").update())
                .hasMessageContaining("permission denied");
    }

    @Test
    void seedCompanyAndBranchExist() {
        assertThat(jdbc.sql("select count(*) from shared.companies").query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("select count(*) from shared.branches").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void appRoleCanReadWriteBusinessTablesButNotDelete() {
        assertThatThrownBy(() -> jdbc.sql("delete from shared.branches").update())
                .hasMessageContaining("permission denied");
    }
}
```

- [ ] **Step 2: Đẩy lên CI (hoặc chạy nếu có Docker), thấy đỏ** – thiếu `IntegrationTestBase` và migration.

- [ ] **Step 3: `test-roles.sql`** (chạy trong container lúc khởi động, bằng siêu người dùng `test`):
```sql
create role tms_owner login password 'owner';
create role tms_app login password 'app';
create role tms_readonly login password 'readonly';
grant create, connect on database test to tms_owner;
grant connect on database test to tms_app, tms_readonly;
revoke create on schema public from public;
```

- [ ] **Step 4: `IntegrationTestBase`**
```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    static final PostgreSQLContainer POSTGIS = new PostgreSQLContainer(
                    DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres"))
            .withInitScript("db/test-roles.sql");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8.12.0").withExposedPorts(6379);
    static final GenericContainer<?> RUSTFS = new GenericContainer<>("rustfs/rustfs:1.0.7")
            .withEnv("RUSTFS_ACCESS_KEY", "test-access").withEnv("RUSTFS_SECRET_KEY", "test-secret-key")
            .withExposedPorts(9000);

    static {
        Startables.deepStart(POSTGIS, REDIS, RUSTFS).join();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGIS::getJdbcUrl);
        r.add("spring.datasource.username", () -> "tms_app");
        r.add("spring.datasource.password", () -> "app");
        r.add("spring.flyway.user", () -> "tms_owner");
        r.add("spring.flyway.password", () -> "owner");
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        r.add("tms.storage.s3.endpoint", () -> "http://" + RUSTFS.getHost() + ":" + RUSTFS.getMappedPort(9000));
    }
}
```
Không dùng `@ServiceConnection` cho PostgreSQL, vì nó ghi đè user bằng siêu người dùng của container.

- [ ] **Step 5: Migration `V202612010900__shared_create_schemas.sql`**
```sql
create extension if not exists postgis;
create extension if not exists pg_trgm;

create schema if not exists shared;
create schema if not exists settings;
create schema if not exists identity;
create schema if not exists audit;
create schema if not exists notification;
create schema if not exists masterdata;
create schema if not exists fleet;
create schema if not exists ordering;
create schema if not exists dispatch;
create schema if not exists execution;
create schema if not exists tracking;
create schema if not exists documents;
create schema if not exists settlement;
create schema if not exists reporting;

-- tab 3 § Quyền cơ sở dữ liệu: tms_app SELECT, INSERT, UPDATE trên bảng nghiệp vụ; DELETE cấp riêng cho bảng kỹ thuật
do $$
declare s text;
begin
  foreach s in array array['shared','settings','identity','audit','notification','masterdata','fleet',
                           'ordering','dispatch','execution','tracking','documents','settlement'] loop
    execute format('grant usage on schema %I to tms_app', s);
    execute format('alter default privileges for role tms_owner in schema %I grant select, insert, update on tables to tms_app', s);
    execute format('alter default privileges for role tms_owner in schema %I grant usage, select on sequences to tms_app', s);
  end loop;
end $$;

grant usage on schema reporting to tms_app, tms_readonly;
alter default privileges for role tms_owner in schema reporting grant select on tables to tms_app, tms_readonly;
```
Bảng của thư viện và bảng kỹ thuật được `grant delete` ngay trong migration tạo ra bảng đó, ở T04, T05, T06 và các phase sau.

- [ ] **Step 6: `V202612010910__shared_create_companies_branches.sql`** – chép DDL Đ-13 kèm ba cột Đ-18:
```sql
create table shared.companies (
  id uuid primary key default uuidv7(),
  code text not null unique, name text not null, tax_code text,
  transport_license_no text, address_text text, phone text,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  version bigint not null default 0
);
create table shared.branches (
  id uuid primary key default uuidv7(),
  company_id uuid not null references shared.companies(id),
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null, name text not null, address_text text,
  archived_at timestamptz,
  unique (company_id, code)
);
create index ix_branches_company on shared.branches (company_id);
```

- [ ] **Step 7: `R__shared_seed_company.sql`** – chỉ thêm khi chưa có (tab 3 dòng 396):
```sql
insert into shared.companies (code, name) values ('ANL', 'An Logistics Vina') on conflict (code) do nothing;
insert into shared.branches (company_id, code, name)
select id, 'HCM', 'Trụ sở' from shared.companies where code = 'ANL'
on conflict (company_id, code) do nothing;
```
Mã `ANL`, tên chi nhánh `HCM`/`Trụ sở` là dữ liệu mẫu, quản trị sửa được qua giao diện ở P05. Ghi rõ điều này trong mô tả PR để chủ dự án đổi nếu muốn.

- [ ] **Step 8: Flyway trong `application.yaml`**
```yaml
spring:
  flyway:
    default-schema: shared
    create-schemas: true
```

- [ ] **Step 9: Chuyển `TmsApplicationIT` sang `IntegrationTestBase`, xoá `TestcontainersConfiguration`. `./mvnw -B verify -DskipITs` trên máy; push để CI chạy IT.**

- [ ] **Step 10: spec-reviewer, tms-done-check, commit** `chore(db): P01-T02 schema theo phân hệ, quyền DB, companies/branches, IntegrationTestBase`

---

### Task P01-T03: Lõi `shared` – ID, thời gian, lỗi, truy vết, OpenAPI

**Files (main, `vn.anlogistics.tms.shared`):**
- `IdGenerator.java` (interface `UUID newId()`), `infrastructure/UuidV7Generator.java` (uuid-creator `UuidCreator.getTimeOrderedEpoch()`)
- `BusinessTime.java` (`ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh")`), `infrastructure/ClockConfig.java` (`@Bean Clock clock() { return Clock.systemUTC(); }`)
- `ErrorCode.java` (enum đủ mã ở tab 4 dòng 23–33, mỗi mã có `HttpStatus`)
- `BusinessRuleViolation.java` (`RuntimeException`, `(ErrorCode code, List<FieldError> details)`), `FieldError.java` (record `field, code, message`)
- `web/ProblemDetailsFactory.java`, `web/GlobalExceptionHandler.java` (`@RestControllerAdvice`)
- `web/RequestIdFilter.java` (`OncePerRequestFilter`, header `X-Request-Id`, MDC `requestId`)
- `logging/PhoneMasker.java`, `logging/MaskingJsonMembersCustomizer.java` (Boot structured logging)
- `Actor.java` (record `@Nullable UUID userId, @Nullable UUID companyId, Set<String> roles`; `static Actor system()` trả `roles = {"SYSTEM"}`), `CompanyContext.java`, `AccessScope.java` (record rỗng có Javadoc "điều kiện thêm ở P02/P04")
- `infrastructure/JacksonConfig.java` (`FAIL_ON_UNKNOWN_PROPERTIES = true`)
- Modify: `application.yaml` (`logging.structured.format.console: logstash`, `spring.mvc.problemdetails.enabled: true`, `server.error.include-stacktrace: never`)
- Test: `shared/logging/PhoneMaskerTest.java`, `shared/web/ProblemDetailsFactoryTest.java`, `shared/ErrorHandlingIT.java`, `shared/RequestIdIT.java`, `shared/LogMaskingIT.java`, `OpenApiExportIT.java`
- Create: `api/openapi.yaml` (sinh bởi `OpenApiExportIT`)
- Modify: `.github/workflows/pr.yml` (bật job `api-contract`)

**Interfaces:**
- Produces: `IdGenerator.newId(): UUID`; `Clock` bean; `BusinessTime.BUSINESS_ZONE`; `ErrorCode`; `new BusinessRuleViolation(ErrorCode, List<FieldError>)`; `Actor`, `Actor.system()`; `AccessScope`; header `X-Request-Id`, MDC key `requestId`.

Kiểm thử chính:
- `PhoneMaskerTest`: `"+84901234567"` → `"+84****4567"`; `"0901234567"` → `"+84****4567"`; chuỗi có số điện thoại ở giữa câu được che; số 9 chữ số không phải điện thoại giữ nguyên.
- `ErrorHandlingIT` (controller kiểm thử chỉ có trong `src/test`, đường dẫn `/api/v1/test-errors/*`):
  - ném `BusinessRuleViolation(VEHICLE_NOT_ELIGIBLE, [OVER_CAPACITY])` → 422, `code=VEHICLE_NOT_ELIGIBLE`, `errors[0].code=OVER_CAPACITY`, có `requestId`, `type` đúng mẫu;
  - JSON sai cú pháp → 400 `MALFORMED_REQUEST`;
  - trường lạ → 400 `MALFORMED_REQUEST`;
  - `@Valid` sai → 422 `VALIDATION_FAILED` kèm `errors[].field`;
  - `ObjectOptimisticLockingFailureException` → 409 `VERSION_CONFLICT`;
  - `RuntimeException` → 500, thân chỉ có `status`, `code=INTERNAL_ERROR`, `requestId`, không có `detail`.

  `BootstrapSecurityConfig` mở thêm `/api/v1/test-errors/**`: chỉ trong `src/test`, bằng một `SecurityFilterChain` riêng ở cấu hình kiểm thử có `@Order` cao hơn.
- `RequestIdIT`: gửi `X-Request-Id: abc` thì nhận lại đúng `abc`; không gửi thì nhận mã mới.
- `LogMaskingIT`: dùng `OutputCaptureExtension`, ghi log có số điện thoại; đầu ra không chứa số đầy đủ.
- `OpenApiExportIT`: `GET /v3/api-docs.yaml` rồi ghi `../api/openapi.yaml`. Mở `/v3/api-docs*` trong cấu hình bảo mật chỉ khi profile `test`.

CI (`pr.yml`), bỏ chú thích job `api-contract`:
```yaml
  api-contract:
    needs: backend
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with: { fetch-depth: 0 }
      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
        with: { distribution: corretto, java-version: '25', cache: maven, cache-dependency-path: backend/pom.xml }
      - run: cd backend && ./mvnw -B verify "-Dit.test=OpenApiExportIT" -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false
      - run: git diff --exit-code api/openapi.yaml
      - name: oasdiff breaking
        run: |
          if git show origin/master:api/openapi.yaml > /tmp/base.yaml 2>/dev/null; then
            docker run --rm -v /tmp:/base -v "$PWD/api:/head" tufin/oasdiff:<tag ghim> breaking /base/base.yaml /head/openapi.yaml --fail-on ERR
          fi
```
Tra tag ảnh `tufin/oasdiff` mới nhất đủ 7 ngày lúc làm, ghim cụ thể. Máy chưa có Docker nên lần đầu không sinh được `api/openapi.yaml` trên máy. Lấy file từ log `git diff` của CI rồi commit; ghi cách làm này vào mô tả PR.

Commit: `feat(shared): P01-T03 IdGenerator, Clock, lỗi RFC 9457, X-Request-Id, che số điện thoại trong log, OpenAPI export`

---

### Task P01-T04: Mã hiển thị và chống gửi trùng

**Files:**
- Create: `db/migration/V202612011000__shared_create_code_counters_idempotency.sql`: DDL Đ-05 của `shared.code_counters` và `shared.idempotency_keys`, kèm `grant delete on shared.idempotency_keys to tms_app` (Đ-09)
- Create: `shared/CodeGenerator.java` (interface `String next(UUID companyId, CodePrefix prefix)`), `shared/CodePrefix.java` (enum `DH`, `CX`), `shared/infrastructure/JdbcCodeGenerator.java`
- Create: `shared/web/Idempotent.java` (annotation trên phương thức controller tạo mới), `shared/web/IdempotencyInterceptor.java`, `shared/infrastructure/IdempotencyStore.java`
- Test: `shared/CodeGeneratorIT.java`, `shared/IdempotencyIT.java`, `shared/infrastructure/CodeFormatTest.java`

`JdbcCodeGenerator.next`:
```java
String yymm = YearMonth.now(clock.withZone(BusinessTime.BUSINESS_ZONE)).format(DateTimeFormatter.ofPattern("yyMM"));
int n = jdbc.sql("""
        insert into shared.code_counters (company_id, prefix, yymm, last_value) values (:c, :p, :m, 1)
        on conflict (company_id, prefix, yymm) do update set last_value = shared.code_counters.last_value + 1
        returning last_value""")
        .param("c", companyId).param("p", prefix.name()).param("m", yymm).query(Integer.class).single();
return "%s-%s-%05d".formatted(prefix.name(), yymm, n);
```
Phương thức có `@Transactional(propagation = MANDATORY)` (chạy trong giao dịch của use case). Lớp đặt trong `shared.application` để đúng luật ArchUnit `@Transactional` chỉ ở `application`.

Kiểm thử:
- `CodeGeneratorIT.parallelCallsNeverDuplicate`: 50 luồng, mỗi luồng một giao dịch, gọi `next(company, DH)`, tập kết quả có đúng 50 phần tử.
- `CodeGeneratorIT.restartsEachVietnamMonth`: `Clock` cố định 2026-11-30T16:59:59Z (23:59:59 giờ VN ngày 30/11) ra `DH-2611-00001`; đổi sang 2026-11-30T17:00:00Z (00:00 ngày 01/12 giờ VN) ra `DH-2612-00001`.
- `IdempotencyIT` (controller kiểm thử `POST /api/v1/test-idem` có `@Idempotent`, trả 201 kèm UUID mới):
  - cùng khoá, cùng người, cùng thân → lần hai trả đúng status và thân của lần một, controller chỉ chạy một lần;
  - cùng khoá, khác thân → 409 `DUPLICATE` (Đ-05, Lệch 1);
  - khác người, cùng khoá → xử lý riêng;
  - không có header → xử lý bình thường (Lệch 3, chờ chủ dự án chốt).

Người gọi lấy từ `Actor` của phiên. Ở P01 chưa có đăng nhập, nên kiểm thử đặt `Authentication` có principal cài `ActorPrincipal` (interface trong `shared`, P04 cài thật).

Commit: `feat(shared): P01-T04 CodeGenerator theo tháng giờ Việt Nam, Idempotency-Key (Đ-05)`

---

### Task P01-T06: Redis cache và việc chạy nền

**Files:**
- Create: `shared/infrastructure/CacheConfig.java`: `RedisCacheManager` với `transactionAware()`, `computePrefixWith(name -> "tms:" + env + ":cache:" + name + "::")`, giá trị JSON, TTL theo bảng `docs/bao-cao-cong-nghe.md:169-177` (cấu hình theo tên cache, chưa tạo cache nào)
- Create: `shared/CacheKeys.java`: `static String company(UUID companyId, Object key)` → `companyId + ":" + key`; `static String global(Object key)` → `"global:" + key`
- Create: `shared/infrastructure/LoggingCacheErrorHandler.java`: ghi log, tăng `tms.cache.errors`, không ném lỗi
- Create: `db/migration/V202612011100__shared_create_shedlock.sql`: bảng `shared.shedlock` theo DDL của ShedLock, `grant delete … to tms_app`
- Create: `shared/infrastructure/SchedulingConfig.java`: `@EnableScheduling`, `@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")`, `JdbcTemplateLockProvider` với `usingDbTime()` và tên bảng `shared.shedlock`
- Modify: `pom.xml`: thêm dependency `shedlock-spring`, `shedlock-provider-jdbc-template` (phiên bản đã ghim)
- Modify: `application.yaml`: `management.health.redis.enabled: false` (Redis không làm health DOWN, tab 8 dòng 151); `tms.env: ${TMS_ENV:local}`
- Test: `shared/CacheKeysTest.java`, `shared/CacheFallbackIT.java`, `shared/ShedLockIT.java`

Kiểm thử:
- `CacheFallbackIT`: bean kiểm thử có `@Cacheable("settings")` đếm số lần gọi thật. Gọi hai lần thì lần hai lấy từ cache. Sau đó `REDIS.getDockerClient().pauseContainerCmd(…)`: gọi lại vẫn trả đúng, số lần gọi thật tăng, `tms.cache.errors` > 0. Cuối test `unpause`.
- `ShedLockIT`: hai `LockingTaskExecutor` (mô phỏng hai máy chủ) chạy cùng tên khoá song song; chỉ một chạy thân việc.
- `RedisHealthIT`: dừng Redis, `/actuator/health` vẫn trả `UP`.

Commit: `feat(shared): P01-T06 cache Redis theo ADR-20, ShedLock`

---

**Ghi chú khi làm T06:**
- Kiểm `/actuator/health` khi mất Redis được gộp vào `CacheFallbackIT`, không tách `RedisHealthIT`.
- Thêm `CacheConfigTest`: vòng ghi/đọc record lồng qua serializer JSON, so bảng TTL với § 2.7.
- Cache chưa khai báo trong `CacheConfig.TTL` bị từ chối (`disableCreateOnMissingCache`); cache không lưu null.
- Timeout Redis 500 ms là cấu hình hạ tầng, không phải tham số nghiệp vụ.

### Task P01-T05: Sự kiện qua outbox

**Files:**
- Create: `db/migration/V202612011200__shared_create_event_publication.sql`: DDL PostgreSQL của Modulith 2.1.3 (chép từ `spring-modulith-events-jdbc-2.1.3.jar!/schema-postgresql.sql`, chỉ thêm tiền tố schema `shared.`), `grant delete … to tms_app`
- Modify: `application.yaml`: `spring.modulith.events.jdbc.schema: shared`; `spring.modulith.events.republish-outstanding-events-on-restart: false`
- Create: `shared/application/EventRepublisher.java`: `@Scheduled(fixedDelay = 60_000)` + `@SchedulerLock(name = "event-republish")`. Gọi `FailedEventPublications.resubmit(ResubmissionOptions.defaults().withFilter(p -> p.getCompletionAttempts() < 10))`; đếm bản ghi đã hết 10 lần vào `tms.events.exhausted`; gauge `tms.events.failed` đếm bản ghi `FAILED` cũ hơn 10 phút. Chạy dưới `Actor.system()`. *Ghi chú khi làm:* việc này chưa ghi audit nên chưa cần đặt Actor; đánh dấu `@SystemOnly` và cơ chế đặt `Actor.system()` cho việc nền đến P04 (cùng ArchUnit bốn đánh dấu, Đ-25), khi đó thêm vào `EventRepublisher`. "Quá 10 phút" tính từ lần phát lại gần nhất (`coalesce(last_resubmission_date, publication_date)`).
- Create: `shared/events/DomainEvent.java`: interface `UUID eventId(); Instant occurredAt(); UUID companyId();`. Record sự kiện cài interface này; sự kiện mang dữ liệu đầy đủ có thêm `int schemaVersion()` qua interface `CarriedStateEvent extends DomainEvent`.
- Create: `shared/application/ProcessedEvents.java` cùng bảng `shared.processed_events(listener text, event_id uuid, processed_at timestamptz, primary key (listener, event_id))` trong cùng migration: mẫu idempotent dùng lại cho mọi listener. Bảng này tài liệu chưa có. **Hỏi chủ dự án trước khi thêm.** Nếu không muốn bảng chung, mỗi listener tự kiểm trùng bằng khoá nghiệp vụ trong bảng của mình.
- Test: `shared/EventOutboxIT.java` (Scenario API, kiểm bằng sự kiện và listener chỉ có trong `src/test`)

Kiểm thử:
- `publishedInSameTransaction`: use case kiểm thử ghi một dòng và phát sự kiện. Sau commit có dòng trong `shared.event_publication`, listener nhận đúng một lần.
- `rollbackDoesNotPublish`: use case ném lỗi sau `publishEvent`, không có bản ghi, listener không chạy.
- `failedListenerRetriedThenProcessedOnce`: listener ném lỗi lần đầu, bản ghi `FAILED`; gọi `EventRepublisher.republish()`, listener chạy lại thành công. Phát lại thêm lần nữa thì `ProcessedEvents` chặn xử lý trùng.
- `stopsAfterTenRetries`: listener luôn lỗi; sau lần chạy đầu và 10 lần phát lại thì không phát lại nữa, `tms.events.exhausted` = 1.

Commit: `feat(shared): P01-T05 outbox Modulith trong schema shared, phát lại tối đa 10 lần`

---

### Task P01-T07: Nhật ký thao tác (PLT-04, BR-30)

**Files:**
- Create: `db/migration/V202612011300__audit_create_audit_log.sql`: DDL tab 3 dòng 311–326 (bảng, hàm `audit.forbid_change`, trigger), kèm `revoke update on audit.audit_log from tms_app` (default privileges cấp `update`, tab 3 chỉ cho `SELECT, INSERT`)
- Create: `shared/AuditRecord.java`: record `(UUID companyId, String action, String entityType, @Nullable UUID entityId, @Nullable Object before, @Nullable Object after, @Nullable String reasonCode, @Nullable String reasonText)`. `companyId` lấy từ dữ liệu thay đổi vì `Actor.system()` không có công ty. Tên trường giữ như `docs/bao-cao-cong-nghe.md:407` cộng `companyId` và tách `reason` thành `reasonCode`/`reasonText` theo cột DDL.
- Create: `audit/application/AuditLogWriter.java`: `@EventListener` (đồng bộ) nhận `AuditRecord`, ghi bằng `JdbcClient` trong giao dịch đang chạy. Lấy `actor_user_id`, `actor_roles` từ `Actor` hiện tại (`{SYSTEM}` cho việc nền), `request_id` từ MDC, `before`/`after` dạng JSONB. *Ghi chú khi làm:* `ip`, `user_agent` để trống tới P04 (đăng nhập thật, cùng nhật ký truy cập ở tab 7); `occurred_at` lấy từ `Clock`. Thêm ca `BR30_auditRecordOutsideTransactionRejected` (phát ngoài giao dịch bị từ chối, `MANDATORY`). Ca rollback ép lỗi bằng giá trị `before` không chuyển được sang JSON, vì `AuditRecord` từ chối `entityType` null ngay khi tạo.
- Test: `audit/AuditLogIT.java`

Kiểm thử (tên mang mã BR):
- `BR30_recordsBeforeAndAfter`: use case kiểm thử sửa `shared.branches.name` và phát `AuditRecord`. Dòng `audit_log` có `before.name`, `after.name`, `actor_user_id`, `request_id`.
- `BR30_auditWriteFailureRollsBackChange`: ép ghi nhật ký lỗi (vd. `entity_type` null qua record cố ý sai), thì thay đổi `branches` cũng bị huỷ.
- `BR30_updateAuditLogRejectedByDatabase`: `tms_app` chạy `update audit.audit_log …` bị từ chối (permission denied).
- `BR30_deleteAuditLogRejectedByDatabase`: `tms_owner` chạy `delete` thì trigger báo `audit_log is append-only`.
- `BR30_systemActorRecordedAsSystemRole`: phát dưới `Actor.system()`, `actor_roles = {SYSTEM}`.

Commit: `feat(audit): PLT-04 ghi nhật ký thao tác cùng giao dịch, chặn sửa xoá (BR-30)`

---

### ~~Task P01-T08: Thử thư viện Web Push~~

Dời sang trước P09 (Lệch 8).

## Kết thúc phase

- [x] `./mvnw verify` trên CI xanh, gồm Modulith verify, ArchUnit, Spotless, JaCoCo và mọi IT (PR #15, chứa cả T01…T07).
- [x] `api/openapi.yaml` có trong repo; bước "api/openapi.yaml khớp bản trong repo" và oasdiff trong job `backend` chặn khi lệch (không tách job `api-contract` riêng).
- [x] BR-30 có ca đúng và ca vi phạm, xanh (`AuditLogIT`).
- [x] `CacheFallbackIT` xanh (tắt Redis vẫn đúng); ca health khi Redis tắt nằm luôn trong `CacheFallbackIT.redisDownFallsBackToSourceAndHealthStaysUp`, không tách `RedisHealthIT`.
- [x] `docs/plan/README.md`: P01 `XONG (2026-11-29)`; câu 422 → 409 `DUPLICATE` ở `docs/plan/P01-nen-tang-shared-audit.md` đã sửa ở T04 (Lệch 1).
