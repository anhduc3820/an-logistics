# P02 · Phân quyền jCasbin, bốn đánh dấu, kiểm thử ma trận quyền – plan chi tiết

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Phân quyền chạy và được kiểm thử đầy đủ trước use case nghiệp vụ đầu tiên: chính sách Casbin trong PostgreSQL, bốn đánh dấu use case, ArchUnit chặn use case thiếu đánh dấu, kiểm thử ma trận 5 × 32 và mọi endpoint × vai trò, `GET /audit-log` (PLT-04).

**Architecture:** `shared.security` công bố `Permission`, bốn đánh dấu và `PermissionChecker`; một `AuthorizationManager<MethodInvocation>` trong `shared.infrastructure` kiểm ở tầng use case. `identity` cài `PermissionChecker` bằng `SyncedEnforcer`; chính sách đọc/ghi `identity.casbin_rule` bằng adapter tự viết trên `JdbcClient` (ADR-25, xem "Kết quả thử P02-T01"). Sau commit máy hiện tại nạp lại và phát tin qua `RedisPolicyWatcher`; mọi máy còn so `authz_policy_version` mỗi 60 giây.

**Tech Stack:** Spring Boot 4.1.3, Spring Security 7.1.3 (method security), Spring Modulith 2.1.3, jCasbin 1.99.0, Spring Data Redis 4.1.3 (Lettuce), springdoc 3.1.1, ArchUnit 1.5.1, REST Assured 7.0.0, Testcontainers. Không thêm thư viện nào ngoài `org.casbin:jcasbin` (đã ghim ở P00); **bỏ** `org.casbin:jdbc-adapter` khỏi `pom.xml`.

## Global Constraints

- Mỗi use case có đúng một đánh dấu: `@RequiresPermission(value|anyOf)`, `@AuthenticatedOnly`, `@PublicEndpoint`, `@SystemOnly` (ADR-23). Không `@PreAuthorize`/`@Secured`. Kiểm theo mã quyền, không theo tên vai trò.
- `SYSTEM` không phải vai trò Casbin, không có dòng trong `casbin_rule`; `Actor.system()` chỉ qua được `@SystemOnly`; người dùng không gọi được `@SystemOnly`.
- Chính sách chỉ ghi qua use case của `identity` (`user.manage`), cùng giao dịch với nhật ký `AUTHZ_POLICY_CHANGED` và `authz_policy_version`; không sửa enforcer trong bộ nhớ trước commit.
- Không có bảng `role_permissions`, `user_roles`.
- 5 vai trò `ADMIN`, `DISPATCHER`, `ACCOUNTANT`, `DIRECTOR`, `DRIVER` (`is_system = true`); 32 mã quyền đúng tab 7.
- Chưa đăng nhập: 401; thiếu quyền: 403.
- `domain/` không import Spring; `@Transactional` chỉ ở `..application..`; `Clock` được tiêm vào; không Lombok; `@NullMarked`; lớp mặc định package-private (công khai khi package khác trong cùng phân hệ phải gọi).
- Migration `V{yyyyMMddHHmm}__{schema}_{mô_tả}.sql`; không sửa migration đã commit. `tms_app` chỉ được `DELETE` trên bảng kỹ thuật và `identity.casbin_rule`.
- Không ghi số điện thoại, mật khẩu, token vào log; không cache dữ liệu cá nhân.
- Máy chưa có Docker: trên máy chỉ `./mvnw verify -DskipITs`; mọi `*IT` do CI của PR kiểm.

---

**Duyệt:** chủ dự án duyệt plan này, ADR-25 và các mục "Lệch so với đặc tả" ngày 2026-12-01 (làm lần lượt cả phase, được push và mở PR, không merge). Công việc chạy trong worktree `.claude/worktrees/p02` để không đổi nhánh ở thư mục dùng chung.

---

## Kết quả thử P02-T01 (chạy ngày 2026-12-01)

Cách thử: đọc mã nguồn `jdbc-adapter` 2.13.0 và chạy một chương trình nháp (ngoài repo) với kết nối JDBC giả ghi lại mọi lời gọi, `TransactionAwareDataSourceProxy` và `DataSourceTransactionManager` thật. Chương trình **không** chạy trên PostgreSQL; hành vi `commit()` nằm trong thư viện nên không phụ thuộc cơ sở dữ liệu. Kiểm trên PostGIS thật của adapter tự viết làm ở T04a trên CI.

| Câu hỏi (ADR-21, báo cáo § 3.3) | Kết quả |
| --- | --- |
| Trỏ được `identity.casbin_rule`? | Được: tham số `tableName` thay chuỗi `casbin_rule` trong SQL |
| Tắt được tự tạo bảng? | Được: `autoCreateTable = false` |
| Ghi cùng giao dịch qua `TransactionAwareDataSourceProxy`? | **Không** |
| Watcher Redis dựng sẵn dùng được với Lettuce? | Có artifact nhưng **không đạt** ADR-21 |
| `model.conf` § 3.2 chạy đúng trên jCasbin 1.99.0? | Đúng: cùng người, khác công ty hoặc khác quyền thì bị từ chối |

Vì sao adapter thư viện không đi cùng giao dịch:
1. Lấy **một** `Connection` trong constructor và giữ suốt đời.
2. `addPolicies`, `removePolicies`, `savePolicy`, `updatePolicy` tự gọi `setAutoCommit(false)`, `commit()`, `setAutoCommit(true)`.
3. Chạy thử: adapter tạo lúc khởi động thì dòng chính sách ghi và **commit trên kết nối khác**, use case rollback vẫn còn; đặt `reobtainTransactionalConnections = true` cũng vậy; tạo adapter ngay trong giao dịch thì `commit()` của adapter **commit luôn giao dịch của use case** (cả dòng nhật ký) trước khi rollback.
4. Khi gặp `SQLException`, thư viện lấy kết nối mới rồi chạy lại, tức là ghi ra ngoài giao dịch.

Thêm: POM của adapter kéo theo `ojdbc6` (Oracle) và `mssql-jdbc` ở phạm vi `compile`.

Watcher: `jcasbin-lettuce-redis-watcher` 1.1.0 (một bản duy nhất, 09/2023) tự tạo `RedisClient` và thread pool riêng, tin không mang `version`, không nạp lại khi nối lại. `jcasbin-redis-watcher` dùng Jedis. → viết `RedisPolicyWatcher` đúng mặc định của ADR-21, **không** đổi quyết định.

Lưu ý khi cài: mặc định jCasbin ghi log INFO **mỗi lần kiểm quyền**, kèm mã người dùng → tắt (`enableLog(false)` và `logging.level.org.casbin: WARN`). `enforce(<mã vai trò>, …)` trả true, nên chỉ truyền UUID người dùng.

**Đề xuất:** ADR-25 "Adapter Casbin tự viết trên `JdbcClient`". ADR-21 đã cho phép tự viết khi không tắt được tạo bảng hoặc không đặt được schema; lý do ở đây khác (giao dịch), nên cần ADR mới.

---

## Căn cứ

| Nội dung | Nguồn |
| --- | --- |
| Spring Security chỉ xác thực; Casbin RBAC miền `company_id`; `PermissionChecker` ở `shared`, cài ở `identity`; `x-permission` | `docs/adr/ADR-18-phan-quyen-jcasbin.md:27-46` |
| `casbin_rule` là nguồn duy nhất, ghi cùng giao dịch, không sửa enforcer trước commit, watcher, bù 60 giây, nạp lại khi nối lại, bốn ca kiểm thử | `docs/adr/ADR-21-casbin-jdbc-va-watcher-redis.md:19-71` |
| Bốn đánh dấu, `SYSTEM` | `docs/adr/ADR-23-bon-danh-dau-quyen-use-case.md:19-33`; `docs/dinh-chinh-dac-ta.md:1089-1105` (Đ-25) |
| `model.conf` | `docs/bao-cao-cong-nghe.md:205-227` |
| Luồng ghi chính sách | `docs/bao-cao-cong-nghe.md:235-268` |
| `RequiresPermission`, `PermissionChecker`, `AuthorizationManager`, enum khớp bảng | `docs/bao-cao-cong-nghe.md:270-309` |
| Ba loại kiểm thử quyền, `permission-matrix.yaml` | `docs/bao-cao-cong-nghe.md:311-319`; `docs/09-quy-chuan-phat-trien.md:66-67` |
| Kênh `tms:{env}:authz:policy-changed` | `docs/bao-cao-cong-nghe.md:160` |
| Ma trận 5 × 32, mã vai trò, "hỗ trợ" | `docs/07-bao-mat.md:30-69`; `docs/dinh-chinh-dac-ta.md:422-440` (Đ-11) |
| Phạm vi `audit.read.settlement`, `AccessScope` | `docs/07-bao-mat.md:70-71` |
| Mỗi endpoint kiểm đúng quyền được, thiếu quyền 403 | `docs/07-bao-mat.md:73` |
| DDL `identity.users`, `permissions`, `roles`, `user_branches` | `docs/dinh-chinh-dac-ta.md:526-553` (Đ-13) |
| DDL `casbin_rule`, `authz_policy_version`, quy tắc ghi, `AUTHZ_POLICY_CHANGED`, `BR30_policyChangeIsAudited` | `docs/dinh-chinh-dac-ta.md:992-1019` (Đ-23) |
| `<cột chung>`, bảng thư viện | `docs/03-co-so-du-lieu.md:13,46-54` |
| `tms_app` được `DELETE` trên `casbin_rule` | `docs/03-co-so-du-lieu.md:382` |
| Hai kiểu `R__` | `docs/03-co-so-du-lieu.md:395-397`; `docs/dinh-chinh-dac-ta.md:598-602` |
| Chỉ mục cho cột tham chiếu phân hệ khác | `docs/03-co-so-du-lieu.md:368` |
| DDL `audit.audit_log` | `docs/03-co-so-du-lieu.md:308-327` |
| Phân trang `{items,page,size,total}`, `size` ≤ 200; `version` → 409; 401/403; `x-permission` | `docs/04-api-su-kien.md:11-15` |
| Mã lỗi | `docs/04-api-su-kien.md:25-33` |
| `GET /audit-log` | `docs/04-api-su-kien.md:76` |
| Phụ thuộc `shared`, `identity`, `audit`; một use case một giao dịch một đánh dấu | `docs/01-kien-truc.md:52-55,75,86` |
| Việc nền chạy dưới `Actor.system()`; so phiên bản 60 giây | `docs/01-kien-truc.md:89-103` |
| BR-30 | `docs/02-nghiep-vu.md:172` |

## Lệch so với đặc tả

Đã được duyệt cùng plan (2026-12-01); ghi vào Đ-32 (hoặc ADR) trong PR của task nêu ở cột cuối.

| # | Chỗ | Làm khác thế nào, vì sao | Task |
| --- | --- | --- | --- |
| 1 | ADR-21: "JDBC adapter của jCasbin trên `TransactionAwareDataSourceProxy`" | Adapter tự viết trên `JdbcClient` (đã tham gia giao dịch Spring, không cần proxy). ADR-25. ADR-21 chỉ thêm ghi chú `> Thay bởi ADR-25` và dòng Lịch sử theo `docs/adr/README.md`, không sửa nội dung | T01 |
| 2 | Plan phase đặt tên `R__identity_default_roles.sql` | Flyway chạy `R__` theo thứ tự tên: "identity …" chạy **trước** `R__shared_seed_company`, DB trống sẽ không có vai trò nào. Đặt `R__zz_identity_default_roles.sql`; quy ước: dữ liệu khởi tạo phụ thuộc công ty bắt đầu bằng `R__zz_` (sẽ cần cho `settings`, `reason_codes`, `compliance_document_types`) | T02 |
| 3 | Tab 3: vai trò mặc định ghi bằng `insert … on conflict do nothing` | Riêng với dòng `p`, câu đó sẽ **thêm lại** quyền quản trị đã bỏ. Chỉ ghi dòng `p` cho vai trò **vừa được tạo** trong lần chạy đó. Hệ quả: quyền mới thêm về sau phải thêm vào file `R__` và viết migration `V` cho vai trò đã có | T02 |
| 4 | Plan phase: nhận biết use case bằng "`@Transactional` hoặc tên `UseCase`" | Loại trừ phương thức `propagation = MANDATORY` và dịch vụ kỹ thuật trong `shared` (`IdempotencyStore`, `ProcessedEvents`, `CodeGenerator`): chúng không phải điểm vào của người dùng. `@Scheduled` và `@ApplicationModuleListener` **bắt buộc** `@SystemOnly` | T03a |
| 5 | Tab 1: mọi việc nền dùng ShedLock "chỉ chạy một nơi" | Việc so phiên bản chính sách chạy trên **mọi** máy (mỗi máy có bản trong bộ nhớ riêng), không ShedLock; ghi chú vào tab 1 | T04b |
| 6 | Plan phase: `EndpointPermissionIT` đọc `api/openapi.yaml` | Đọc `/v3/api-docs` của ứng dụng đang chạy (cùng nội dung `OpenApiExportIT` ghi ra file; không phụ thuộc thứ tự chạy IT). CI vẫn chặn khi file trong repo lệch | T06b |
| 7 | Plan phase: `PermissionMatrixTest` "nạp dữ liệu khởi tạo vào Enforcer" | Không cần cơ sở dữ liệu nên đọc khối `grants` ngay trong file `R__`; `IdentitySeedIT` so thêm dữ liệu thật trong DB với cùng file YAML | T05 |
| 8 | Tab 9: PR dưới ~400 dòng không tính mã sinh | PR của T01 vượt vì mang theo file plan chi tiết (tài liệu), như PR đầu của P01 | T01 |

Chi tiết tài liệu chưa nói, plan tự đề xuất (duyệt cùng):

- `identity.permissions.module`: theo phân hệ sở hữu endpoint ở tab 4 (bảng trong T02).
- Tên vai trò hiển thị: "Quản trị", "Điều phối", "Kế toán", "Ban giám đốc", "Tài xế".
- Mã trong `errors[]` khi ghi chính sách: `UNKNOWN_PERMISSION`, `UNKNOWN_ROLE` (422 `VALIDATION_FAILED`); vai trò/người dùng không thuộc công ty hoặc đã lưu trữ: 404 `NOT_FOUND`. `audit_log.entity_type`: `Role`, `User`.
- Định dạng `x-permission`: `public` | `authenticated` | `{allOf: [...], anyOf: [...]}` (bỏ khoá rỗng).
- `GET /audit-log`: tham số `entityType`, `entityId`, `actorUserId`, `from` (gồm), `to` (không gồm), `page`, `size`, `sort=occurredAt,asc|desc`; trả `id, occurredAt, actorUserId, actorRoles, action, entityType, entityId, before, after, reasonCode, reasonText, requestId`; **không** trả `ip`, `userAgent`; không trả tên người (phân hệ `audit` không được gọi `identity`; giao diện ghép ở P06). Thêm ba chỉ mục.

## Cần chủ dự án chốt (nghiệp vụ, tài liệu chưa nói)

1. **Khoá cả công ty:** đổi quyền hoặc gán vai trò có thể khiến không còn ai giữ `user.manage` (chỉ gỡ được bằng SQL). **Chốt 2026-12-01:** không chặn ở P02; quy tắc chốt ở P04-T03, khi có tài khoản thật.
2. `identity.user_branches` không nằm trong danh sách bảng `tms_app` được `DELETE`; P04 gỡ chi nhánh của người dùng sẽ cần. Ghi vào "Điểm chặn" của P04, không đổi ở P02.

## Cách chia nhánh và kiểm

| Task | Nhánh | Kiểm trên máy | Kiểm trên CI |
| --- | --- | --- | --- |
| T01 | `chore/P02-casbin-spike` | `verify -DskipITs` | toàn bộ |
| T02 | `feat/PLT-02-casbin-tables` | biên dịch, Spotless | `IdentitySeedIT` |
| T03a | `feat/PLT-02-casbin-markers` | `UseCaseSecurityTest`, `UseCaseRulesTest`, `ArchitectureRulesTest`, `ModularityTests` | toàn bộ |
| T03b | `feat/PLT-02-casbin-enforcer` | `PolicyReloaderTest`, `CasbinPermissionCheckerTest` | `PermissionEnumMatchesTableIT` |
| T04a | `feat/PLT-02-casbin-write` | biên dịch | `PolicyWriteIT` (BR-30) |
| T04b | `feat/PLT-02-casbin-sync` | `RedisPolicyWatcherTest` | `PolicySyncIT` |
| T05 | `test/PLT-02-casbin-matrix` | `PermissionMatrixTest` | `CasbinMultiInstanceIT` |
| T06a | `feat/PLT-04-audit-search` | `UseCasePermissionTest`, ArchUnit | `AuditLogApiIT`, `OpenApiExportIT` |
| T06b | `test/PLT-04-endpoint-permissions` | `EndpointExpectationTest` | `EndpointPermissionIT` |

Nhánh sau tách từ `master` nếu PR trước đã merge, chưa thì tách từ nhánh trước (merge theo thứ tự, như P01). Trước mỗi commit: `spec-reviewer`, `tms-done-check`. Chủ dự án cho phép push và mở PR cho cả P02 (2026-12-01); không merge. Mỗi PR dưới ~400 dòng, không tính `api/openapi.yaml` và tài liệu plan.

Lệnh trên máy (PowerShell), dùng ở mọi bước "Chạy":

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\scoop\apps\corretto25-jdk\current"; cd D:\code\an-logistics\.claude\worktrees\p02\backend; .\mvnw.cmd -B verify -DskipITs
```

Chạy riêng một lớp: thêm `"-Dtest=<TênLớp>"` và thay `verify -DskipITs` bằng `test`.

---

### Task P02-T01: Ghi kết quả thử, ADR-25

**Files:**
- Create: `docs/adr/ADR-25-casbin-adapter-tu-viet-jdbcclient.md`
- Modify: `docs/adr/ADR-21-casbin-jdbc-va-watcher-redis.md` (chỉ dòng Trạng thái, ghi chú `> Thay bởi ADR-25: …` dưới đoạn **Adapter**, một dòng Lịch sử)
- Modify: `docs/11-adr.md` (thêm dòng ADR-25, đổi trạng thái ADR-21, bảng quan hệ, đóng việc mở "Kiểm jdbc-adapter"), `docs/07-bao-mat.md:21`, `docs/00-tong-quan.md`, `docs/10-ke-hoach-dot.md`, `docs/bao-cao-cong-nghe.md` § 3.3 (ghi chú trỏ ADR-25, kết quả "Kiểm ở Đợt 0"), `docs/dinh-chinh-dac-ta.md` (mở Đ-32, mục adapter), `AGENTS.md` và `CLAUDE.md` (ADR-01…ADR-25, Đ-01…Đ-32; câu "Policy is stored with the JDBC adapter")
- Modify: `backend/pom.xml` (xoá property `jcasbin-jdbc-adapter.version` và mục `org.casbin:jdbc-adapter` trong `dependencyManagement`)
- Modify: `docs/plan/README.md` (P02 → `ĐANG LÀM (P02-T01)`)
- Kèm theo (có sẵn, chưa commit): dòng sửa trong `CLAUDE.md` (bốn đánh dấu từ P02-T03) và `docs/plan/P02-phan-quyen-casbin.md` (T03 thêm `@SystemOnly` cho `EventRepublisher`); file plan chi tiết này

- [ ] **Step 1:** Viết ADR-25 theo mẫu `docs/adr/README.md`. Nội dung phần Quyết định:
  - Không dùng `org.casbin:jdbc-adapter`.
  - `identity` đọc, ghi `identity.casbin_rule` bằng `JdbcClient` (`CasbinRuleStore`); thao tác ghi bắt buộc đang trong giao dịch nên đi cùng nhật ký và `authz_policy_version`.
  - jCasbin nạp qua `CasbinPolicyAdapter implements Adapter` chỉ đọc từ bản đã lấy trước (lỗi DB không xoá chính sách đang có trong bộ nhớ); các hàm ghi của interface ném `UnsupportedOperationException`.
  - Giữ nguyên mọi phần khác của ADR-21 (bảng, đường ghi, sau commit, watcher, bù 60 giây, `SyncedEnforcer`).
  - Phương án đã xem xét: dùng thư viện với proxy (bác: bốn lý do ở "Kết quả thử"); kế thừa và vá thư viện (bác: `conn` và `commit()` nằm khắp lớp, khoá vào chi tiết nội bộ).
- [ ] **Step 2:** Sửa các tab, Đ-32, `pom.xml`, README plan.
- [ ] **Step 3:** Chạy `verify -DskipITs`. Expected: `BUILD SUCCESS` (không mã nào dùng jdbc-adapter).
- [ ] **Step 4:** `spec-reviewer`, `tms-done-check`, commit: `docs(adr): PLT-02 ADR-25 adapter Casbin tự viết, plan chi tiết P02 (Đ-32)`. Mô tả PR chép bảng "Kết quả thử P02-T01".

---

### Task P02-T02: Bảng `identity` và dữ liệu khởi tạo

**Files:**
- Create: `backend/src/main/resources/db/migration/V202612020900__identity_create_authz_tables.sql`
- Create: `backend/src/main/resources/db/migration/R__identity_permissions.sql`
- Create: `backend/src/main/resources/db/migration/R__zz_identity_default_roles.sql`
- Test: `backend/src/test/java/vn/anlogistics/tms/identity/IdentitySeedIT.java`
- Modify: `docs/03-co-so-du-lieu.md` (quy ước `R__zz_`, cách ghi dòng `p`), Đ-32, tên file trong `docs/plan/P02-phan-quyen-casbin.md`

**Interfaces – Produces:** bảng `identity.users`, `permissions`, `roles`, `user_branches`, `casbin_rule`, `authz_policy_version` (một dòng `id = 1`); hai dấu `-- grants:begin` / `-- grants:end` trong `R__zz_…` (T05 đọc).

- [ ] **Step 1: Kiểm thử đỏ** `IdentitySeedIT extends IntegrationTestBase`:
  - `all32PermissionsSeeded`: `count(*)` của `identity.permissions` = 32.
  - `fiveSystemRolesPerCompany`: công ty `ANL` có đúng 5 mã vai trò, `is_system` đều true.
  - `defaultGrantCountsFollowTab7`: số dòng `p` theo `v0`: `ADMIN` 18, `DISPATCHER` 16, `ACCOUNTANT` 16, `DIRECTOR` 13, `DRIVER` 1.
  - `rerunningSeedDoesNotDuplicate`: đọc hai file `R__` từ classpath, chạy hai lần bằng kết nối `tms_owner` (`DriverManager.getConnection(POSTGIS.getJdbcUrl(), "tms_owner", "owner")`, `statement.execute(sql)`); số dòng không đổi.
  - `rerunningSeedDoesNotRestoreRemovedPermission`: xoá `p, ADMIN, <ANL>, order.write`, chạy lại, dòng vẫn không có; `finally` chèn lại.
  - `noRolePermissionTables`: `to_regclass` của `identity.role_permissions`, `identity.user_roles` đều null.
  - `appRoleMayDeleteCasbinRulesButNotUsers`: `has_table_privilege('tms_app','identity.casbin_rule','DELETE')` true; `identity.users` false.
- [ ] **Step 2:** `verify -DskipITs` để kiểm biên dịch (IT đỏ chỉ thấy trên CI; ghi trong PR).
- [ ] **Step 3: Migration `V202612020900__identity_create_authz_tables.sql`**

```sql
-- Phân quyền: DDL Đ-13 (users, permissions, roles, user_branches) và Đ-23 (casbin_rule, authz_policy_version).
-- user_sessions làm ở P04-T01. Không có role_permissions, user_roles (ADR-21).
create table identity.users (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  phone text not null unique,            -- E.164; duy nhất toàn hệ thống
  full_name text not null,
  password_hash text not null,           -- Argon2id
  must_change_password boolean not null default true,
  status text not null default 'ACTIVE' check (status in ('ACTIVE','DISABLED')),
  failed_login_count smallint not null default 0,
  locked_until timestamptz,
  last_login_at timestamptz
);
create index ix_users_company on identity.users (company_id);

create table identity.permissions (
  code text primary key, module text not null, description text not null
);

create table identity.roles (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  code text not null, name text not null, is_system boolean not null default false,
  archived_at timestamptz,
  unique (company_id, code)
);

create table identity.user_branches (    -- không có dòng nào = thấy mọi chi nhánh
  user_id uuid not null references identity.users (id),
  branch_id uuid not null,
  company_id uuid not null,
  primary key (user_id, branch_id)
);
create index ix_user_branches_branch on identity.user_branches (branch_id);
create index ix_user_branches_company on identity.user_branches (company_id);

-- bảng chuẩn của Casbin: p: v0 = role_code, v1 = company_id, v2 = permission_code
--                        g: v0 = user_id,   v1 = role_code,  v2 = company_id
create table identity.casbin_rule (
  id bigint generated always as identity primary key,
  ptype varchar(100) not null,
  v0 varchar(100), v1 varchar(100), v2 varchar(100),
  v3 varchar(100), v4 varchar(100), v5 varchar(100)
);
create unique index uq_casbin_rule on identity.casbin_rule (ptype, v0, v1, v2, v3, v4, v5) nulls not distinct;
create index ix_casbin_rule_g_user on identity.casbin_rule (v0) where ptype = 'g';
grant delete on identity.casbin_rule to tms_app;

create table identity.authz_policy_version (
  id smallint primary key default 1 check (id = 1),
  version bigint not null default 0,
  updated_at timestamptz not null default now()
);
insert into identity.authz_policy_version (id, version) values (1, 0);
```

- [ ] **Step 4: `R__identity_permissions.sql`** (ghi đè; mô tả chép cột "Ý nghĩa" tab 7)

```sql
insert into identity.permissions (code, module, description) values
  ('user.manage', 'identity', 'Tài khoản, vai trò, phiên'),
  ('settings.manage', 'settings', 'Tham số, danh mục lý do'),
  ('masterdata.read', 'masterdata', 'Xem danh mục'),
  ('masterdata.write', 'masterdata', 'Khách hàng, bên gửi/nhận, địa điểm'),
  ('contract.write', 'masterdata', 'Hợp đồng, quy tắc kỳ'),
  ('carrier.write', 'masterdata', 'Nhà xe thuê ngoài'),
  ('fleet.read', 'fleet', 'Xem xe, tài xế, giấy tờ'),
  ('fleet.write', 'fleet', 'Sửa hồ sơ xe, tài xế, giấy tờ, gắn thiết bị, loại giấy tờ'),
  ('fleet.status', 'fleet', 'Đổi trạng thái sẵn sàng, ngày nghỉ tài xế'),
  ('order.read', 'order', 'Xem đơn'),
  ('order.write', 'order', 'Tạo, sửa, tách, huỷ đơn'),
  ('trip.read', 'dispatch', 'Xem chuyến, màn hình điều phối, việc cần xử lý'),
  ('trip.dispatch', 'dispatch', 'Lập, gán, gửi, thu hồi, huỷ, chuyển chuyến'),
  ('trip.backfill', 'execution', 'Nhập bù'),
  ('trip.edit_completed', 'dispatch', 'Sửa số liệu sau hoàn thành'),
  ('edit.approve', 'dispatch', 'Xác nhận lần sửa vượt ngưỡng (không tự duyệt, Đ-15)'),
  ('workitem.handle', 'dispatch', 'Nhận, xử lý, đóng việc cần xử lý; nhận SOS'),
  ('map.view', 'tracking', 'Bản đồ đội xe trực tiếp'),
  ('paperwork.read', 'documents', 'Xem chứng từ gốc'),
  ('paperwork.office', 'documents', 'Xác nhận đã nhận, đã trả khách'),
  ('statement.read', 'settlement', 'Xem bảng kê'),
  ('statement.export', 'settlement', 'Xuất bảng kê'),
  ('statement.manage', 'settlement', 'Ghi nhận khách xác nhận'),
  ('period.close', 'settlement', 'Chốt kỳ'),
  ('period.reopen.request', 'settlement', 'Đề nghị mở lại kỳ'),
  ('period.reopen.approve', 'settlement', 'Duyệt mở lại kỳ'),
  ('report.read', 'reporting', 'Xem báo cáo'),
  ('report.export', 'reporting', 'Xuất báo cáo'),
  ('audit.read', 'audit', 'Xem toàn bộ nhật ký'),
  ('audit.read.settlement', 'audit', 'Xem nhật ký phần đối soát'),
  ('sos.escalation', 'dispatch', 'Nhận SOS khi bị leo thang (Đ-19)'),
  ('driver.self', 'execution', 'Dùng API tài xế với dữ liệu của mình')
on conflict (code) do update set module = excluded.module, description = excluded.description;
```

- [ ] **Step 5: `R__zz_identity_default_roles.sql`**

```sql
-- "Chỉ thêm khi chưa có" (tab 3, Đ-13, Đ-23). Tên bắt đầu bằng zz_ để chạy SAU R__shared_seed_company (Đ-32).
-- Dòng p chỉ ghi cho vai trò vừa tạo: quyền quản trị đã bỏ không bị thêm lại. Quyền mới về sau: migration V.
with defaults (code, name) as (values
  ('ADMIN', 'Quản trị'), ('DISPATCHER', 'Điều phối'), ('ACCOUNTANT', 'Kế toán'),
  ('DIRECTOR', 'Ban giám đốc'), ('DRIVER', 'Tài xế')
),
new_roles as (
  insert into identity.roles (company_id, code, name, is_system)
  select c.id, d.code, d.name, true from shared.companies c cross join defaults d
  on conflict (company_id, code) do nothing
  returning company_id, code
),
grants (role_code, permission_code) as (values
-- grants:begin
  ('ADMIN','user.manage'), ('ADMIN','settings.manage'), ('ADMIN','masterdata.read'),
  ('ADMIN','masterdata.write'), ('ADMIN','contract.write'), ('ADMIN','carrier.write'),
  ('ADMIN','fleet.read'), ('ADMIN','fleet.write'), ('ADMIN','fleet.status'), ('ADMIN','order.read'),
  ('ADMIN','order.write'), ('ADMIN','trip.read'), ('ADMIN','trip.dispatch'), ('ADMIN','map.view'),
  ('ADMIN','paperwork.read'), ('ADMIN','statement.read'), ('ADMIN','report.read'), ('ADMIN','audit.read'),
  ('DISPATCHER','masterdata.read'), ('DISPATCHER','masterdata.write'), ('DISPATCHER','carrier.write'),
  ('DISPATCHER','fleet.read'), ('DISPATCHER','fleet.status'), ('DISPATCHER','order.read'),
  ('DISPATCHER','order.write'), ('DISPATCHER','trip.read'), ('DISPATCHER','trip.dispatch'),
  ('DISPATCHER','trip.backfill'), ('DISPATCHER','trip.edit_completed'), ('DISPATCHER','workitem.handle'),
  ('DISPATCHER','map.view'), ('DISPATCHER','paperwork.read'), ('DISPATCHER','statement.read'),
  ('DISPATCHER','report.read'),
  ('ACCOUNTANT','masterdata.read'), ('ACCOUNTANT','contract.write'), ('ACCOUNTANT','fleet.read'),
  ('ACCOUNTANT','order.read'), ('ACCOUNTANT','trip.read'), ('ACCOUNTANT','edit.approve'),
  ('ACCOUNTANT','map.view'), ('ACCOUNTANT','paperwork.read'), ('ACCOUNTANT','paperwork.office'),
  ('ACCOUNTANT','statement.read'), ('ACCOUNTANT','statement.export'), ('ACCOUNTANT','statement.manage'),
  ('ACCOUNTANT','period.close'), ('ACCOUNTANT','period.reopen.request'), ('ACCOUNTANT','report.read'),
  ('ACCOUNTANT','audit.read.settlement'),
  ('DIRECTOR','masterdata.read'), ('DIRECTOR','fleet.read'), ('DIRECTOR','order.read'),
  ('DIRECTOR','trip.read'), ('DIRECTOR','map.view'), ('DIRECTOR','paperwork.read'),
  ('DIRECTOR','statement.read'), ('DIRECTOR','statement.export'), ('DIRECTOR','period.reopen.approve'),
  ('DIRECTOR','report.read'), ('DIRECTOR','report.export'), ('DIRECTOR','audit.read'),
  ('DIRECTOR','sos.escalation'),
  ('DRIVER','driver.self')
-- grants:end
),
new_rules as (
  insert into identity.casbin_rule (ptype, v0, v1, v2)
  select 'p', n.code, n.company_id::text, g.permission_code
  from new_roles n join grants g on g.role_code = n.code
  on conflict do nothing
  returning id
)
update identity.authz_policy_version set version = version + 1, updated_at = now()
where id = 1 and exists (select 1 from new_rules);
```

- [ ] **Step 6:** `verify -DskipITs` → SUCCESS. Commit: `feat(identity): PLT-02 bảng phân quyền và vai trò mặc định (Đ-11, Đ-13, Đ-23)`. CI phải xanh `IdentitySeedIT`.

---

### Task P02-T03a: Bốn đánh dấu, điểm kiểm tra, luật ArchUnit

**Files:**
- Create trong `backend/src/main/java/vn/anlogistics/tms/shared/security/`: `package-info.java`, `Permission.java`, `RequiresPermission.java`, `AuthenticatedOnly.java`, `PublicEndpoint.java`, `SystemOnly.java`, `PermissionChecker.java`
- Create trong `shared/infrastructure/`: `UseCaseAuthorizationManager.java`, `SystemActorInterceptor.java`, `MethodSecurityConfig.java`
- Modify: 13 `package-info.java` (mọi phân hệ trừ `shared`): thêm `"shared :: security"` vào `allowedDependencies`
- Modify: `shared/application/EventRepublisher.java` (`@SystemOnly` trên `republish()`)
- Test: `shared/infrastructure/UseCaseSecurityTest.java`, `UseCaseRules.java`, `UseCaseRulesTest.java`, `archfixture/application/*.java`, `archfixture/web/CallsSystemOnly.java`, `ArchitectureRulesTest.java`
- Modify: `CLAUDE.md` (quy ước nhận biết use case; bỏ câu "arrive in P02-T03"), `docs/plan/P02-phan-quyen-casbin.md`, Đ-32

`shared/security/package-info.java` khai `@NamedInterface("security")` và `@NullMarked`, như `shared.events`; thiếu thì `"shared :: security"` làm Modulith verify lỗi.

**Interfaces – Produces:**
```java
package vn.anlogistics.tms.shared.security;
public enum Permission { USER_MANAGE("user.manage"), …; public String code(); }
public @interface RequiresPermission { Permission[] value() default {}; Permission[] anyOf() default {}; }
public @interface AuthenticatedOnly {}   public @interface PublicEndpoint {}   public @interface SystemOnly {}
public interface PermissionChecker { boolean isAllowed(Actor actor, Permission permission); }
```
Bốn annotation: `@Documented @Target(ElementType.METHOD) @Retention(RetentionPolicy.RUNTIME)`. Enum đủ 32 hằng theo thứ tự tab 7: `USER_MANAGE, SETTINGS_MANAGE, MASTERDATA_READ, MASTERDATA_WRITE, CONTRACT_WRITE, CARRIER_WRITE, FLEET_READ, FLEET_WRITE, FLEET_STATUS, ORDER_READ, ORDER_WRITE, TRIP_READ, TRIP_DISPATCH, TRIP_BACKFILL, TRIP_EDIT_COMPLETED, EDIT_APPROVE, WORKITEM_HANDLE, MAP_VIEW, PAPERWORK_READ, PAPERWORK_OFFICE, STATEMENT_READ, STATEMENT_EXPORT, STATEMENT_MANAGE, PERIOD_CLOSE, PERIOD_REOPEN_REQUEST, PERIOD_REOPEN_APPROVE, REPORT_READ, REPORT_EXPORT, AUDIT_READ, AUDIT_READ_SETTLEMENT, SOS_ESCALATION, DRIVER_SELF`, mã là đúng chuỗi ở `R__identity_permissions.sql`.

- [ ] **Step 1: Kiểm thử đỏ** `UseCaseSecurityTest` (không cần Docker): `new AnnotationConfigApplicationContext(MethodSecurityConfig.class, Probes.class, FakeCheckerConfig.class)`; `Probes` có một phương thức cho mỗi đánh dấu và một phương thức `@Scheduled(fixedDelayString = "PT1H") @SystemOnly`; checker giả cho phép theo `Set<Permission>`. Đặt người gọi bằng `SecurityContextHolder` (principal cài `ActorPrincipal`), `@AfterEach` xoá. Các ca:

| Ca | Người gọi | Mong đợi |
| --- | --- | --- |
| `requiresPermission_allowsUserWithPermission` | user có `trip.dispatch` | chạy |
| `requiresPermission_deniesUserWithout` | user không quyền | `AccessDeniedException` |
| `requiresPermission_deniesSystemActor` | `Actor.system()` | `AccessDeniedException` |
| `requiresPermission_anonymousIsUnauthenticated` | `AnonymousAuthenticationToken` | `AuthenticationException` |
| `anyOf_allowsEither` / `anyOf_deniesNeither` | user có `trip.read` / không có | chạy / từ chối |
| `authenticatedOnly_allowsUser` / `_anonymousIsUnauthenticated` / `_deniesSystem` | | chạy / 401 / từ chối |
| `publicEndpoint_allowsAnonymous` / `_deniesSystem` | | chạy / từ chối |
| `systemOnly_allowsSystem` / `_deniesUser` | | chạy / từ chối |
| `scheduledMethodRunsAsSystemWhenNoOneIsLoggedIn` | không có `Authentication` | chạy; sau đó context rỗng lại |
| `scheduledMethodCalledByUserIsDenied` | user | từ chối |

Chạy `test "-Dtest=UseCaseSecurityTest"` → đỏ (chưa biên dịch được).

- [ ] **Step 2: `UseCaseAuthorizationManager`**

```java
/** Điểm kiểm tra quyền ở tầng use case (ADR-18, ADR-23): đọc đúng một đánh dấu của phương thức. */
final class UseCaseAuthorizationManager implements AuthorizationManager<MethodInvocation> {

    private static final AuthorizationDecision GRANTED = new AuthorizationDecision(true);
    private static final AuthorizationDecision DENIED = new AuthorizationDecision(false);

    private final ObjectProvider<PermissionChecker> checker; // lười: advisor tạo trước bean của identity

    UseCaseAuthorizationManager(ObjectProvider<PermissionChecker> checker) {
        this.checker = checker;
    }

    @Override
    public AuthorizationResult authorize(
            Supplier<? extends Authentication> authentication, MethodInvocation invocation) {
        var target = invocation.getThis();
        var method = AopUtils.getMostSpecificMethod(
                invocation.getMethod(), target == null ? null : AopUtils.getTargetClass(target));
        var required = method.getAnnotation(RequiresPermission.class);
        boolean authenticatedOnly = method.isAnnotationPresent(AuthenticatedOnly.class);
        boolean publicEndpoint = method.isAnnotationPresent(PublicEndpoint.class);
        boolean systemOnly = method.isAnnotationPresent(SystemOnly.class);
        long markers = Stream.of(required != null, authenticatedOnly, publicEndpoint, systemOnly)
                .filter(Boolean::booleanValue)
                .count();
        if (markers != 1) {
            return DENIED; // ArchUnit chặn từ lúc build; lúc chạy thì đóng cửa
        }
        var caller = authentication.get();
        var actor = caller != null && caller.getPrincipal() instanceof ActorPrincipal p ? p.actor() : null;
        if (publicEndpoint) {
            return actor != null && actor.isSystem() ? DENIED : GRANTED;
        }
        if (actor == null) {
            throw new AuthenticationCredentialsNotFoundException("Login required"); // → 401 UNAUTHENTICATED
        }
        if (systemOnly) {
            return new AuthorizationDecision(actor.isSystem());
        }
        if (actor.isSystem() || actor.userId() == null) {
            return DENIED;
        }
        if (authenticatedOnly) {
            return GRANTED;
        }
        return new AuthorizationDecision(allowed(actor, Objects.requireNonNull(required)));
    }

    private boolean allowed(Actor actor, RequiresPermission required) {
        if (required.value().length == 0 && required.anyOf().length == 0) {
            return false;
        }
        var permissions = checker.getObject();
        return Arrays.stream(required.value()).allMatch(p -> permissions.isAllowed(actor, p))
                && (required.anyOf().length == 0
                        || Arrays.stream(required.anyOf()).anyMatch(p -> permissions.isAllowed(actor, p)));
    }
}
```

- [ ] **Step 3: `SystemActorInterceptor` và `MethodSecurityConfig`**

```java
/**
 * Việc nền ({@code @Scheduled}, {@code @ApplicationModuleListener}) chạy dưới {@link Actor#system()} (tab 1 § Việc chạy
 * nền). Chỉ đặt khi luồng chưa có ai đăng nhập: người dùng gọi tới thì giữ nguyên người dùng, nên bị @SystemOnly chặn.
 */
final class SystemActorInterceptor implements MethodInterceptor {

    private record SystemPrincipal(Actor actor) implements ActorPrincipal {}

    @Override
    public @Nullable Object invoke(MethodInvocation invocation) throws Throwable {
        var holder = SecurityContextHolder.getContextHolderStrategy();
        if (holder.getContext().getAuthentication() != null) {
            return invocation.proceed();
        }
        var context = holder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SystemPrincipal(Actor.system()), null, List.of()));
        holder.setContext(context);
        try {
            return invocation.proceed();
        } finally {
            holder.clearContext();
        }
    }
}
```

```java
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity(prePostEnabled = false)
class MethodSecurityConfig {

    /** Sau @Async (ngoài cùng), trước kiểm quyền (200) và giao dịch (thấp nhất). */
    static final int SYSTEM_ACTOR_ORDER = 100;

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor useCaseAuthorization(ObjectProvider<PermissionChecker> checker) {
        var interceptor = new AuthorizationManagerBeforeMethodInterceptor(
                annotatedWithAny(
                        RequiresPermission.class, AuthenticatedOnly.class, PublicEndpoint.class, SystemOnly.class),
                new UseCaseAuthorizationManager(checker));
        interceptor.setOrder(AuthorizationInterceptorsOrder.PRE_AUTHORIZE.getOrder());
        return interceptor;
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor systemActorForBackgroundMethods() {
        var advisor = new DefaultPointcutAdvisor(
                annotatedWithAny(Scheduled.class, Schedules.class, ApplicationModuleListener.class),
                new SystemActorInterceptor());
        advisor.setOrder(SYSTEM_ACTOR_ORDER);
        return advisor;
    }

    @SafeVarargs
    private static Pointcut annotatedWithAny(Class<? extends Annotation>... annotations) {
        var pointcut = new ComposablePointcut((Pointcut) AnnotationMatchingPointcut.forMethodAnnotation(annotations[0]));
        for (int i = 1; i < annotations.length; i++) {
            pointcut.union((Pointcut) AnnotationMatchingPointcut.forMethodAnnotation(annotations[i]));
        }
        return pointcut;
    }
}
```

Chạy `UseCaseSecurityTest` → xanh.

- [ ] **Step 4: Luật ArchUnit, đỏ trước.** `UseCaseRulesTest` nạp từng lớp mẫu bằng `new ClassFileImporter().importClasses(X.class)` và `assertThatThrownBy(() -> rule.check(classes)).isInstanceOf(AssertionError.class)`; lớp `GoodUseCase` thì mọi luật qua. Lớp mẫu: `NoMarkerUseCase`, `TwoMarkersUseCase` (`@AuthenticatedOnly @SystemOnly`), `TransactionalWithoutMarker` (tên không kết thúc `UseCase`, có `@Transactional`), `ScheduledNotSystemOnly` (`@Scheduled @AuthenticatedOnly`), `EmptyPermissionUseCase` (`@RequiresPermission` trống), `PrivateMarkedUseCase`, `web.CallsSystemOnly`.

`UseCaseRules` (lõi nhận biết):

```java
static boolean isUseCase(JavaMethod method) {
    if (isBackground(method)) {
        return true;
    }
    var owner = method.getOwner();
    if (!owner.getPackageName().contains(".application") || method.getModifiers().contains(JavaModifier.PRIVATE)) {
        return false;
    }
    if (owner.getSimpleName().endsWith("UseCase") && method.getModifiers().contains(JavaModifier.PUBLIC)) {
        return true;
    }
    // dịch vụ kỹ thuật của shared (khoá chống gửi trùng, mã hiển thị…) không phải điểm vào của người dùng
    return !owner.getPackageName().startsWith("vn.anlogistics.tms.shared.") && opensTransaction(method);
}

/** @Transactional (Spring hoặc Jakarta, trên phương thức, không có thì trên lớp) mà không phải MANDATORY. */
static boolean opensTransaction(JavaMethod method) {
    var spring = method.tryGetAnnotationOfType(org.springframework.transaction.annotation.Transactional.class)
            .or(() -> method.getModifiers().contains(JavaModifier.PUBLIC)
                    ? method.getOwner()
                            .tryGetAnnotationOfType(org.springframework.transaction.annotation.Transactional.class)
                    : Optional.empty());
    if (spring.isPresent()) {
        return spring.get().propagation() != Propagation.MANDATORY;
    }
    return method.tryGetAnnotationOfType(jakarta.transaction.Transactional.class)
            .or(() -> method.getOwner().tryGetAnnotationOfType(jakarta.transaction.Transactional.class))
            .map(t -> t.value() != jakarta.transaction.Transactional.TxType.MANDATORY)
            .orElse(false);
}
```

Năm luật (`static final ArchRule`, `allowEmptyShould(true)`), tên cố định:
1. `useCasesHaveExactlyOneMarker`: phương thức `isUseCase` có đúng 1 trong 4 đánh dấu.
2. `backgroundMethodsAreSystemOnly`: `@Scheduled`/`@Schedules`/`@ApplicationModuleListener` → `@SystemOnly`.
3. `requiresPermissionNamesAPermission`: `value` hoặc `anyOf` khác rỗng.
4. `markedMethodsAreProxyable`: phương thức có đánh dấu không `private`/`static`/`final`, lớp không `final` (nếu không, proxy bỏ qua và quyền không được kiểm).
5. `webNeverCallsSystemOnly`: lớp trong `..web..` không gọi phương thức `@SystemOnly`.

`ArchitectureRulesTest`: thêm `@ArchTest` trỏ tới `UseCaseRules`, sửa Javadoc.

*Ghi chú khi làm (sau `spec-reviewer`):* thêm năm luật `inheritedUseCaseMethodsAreMarked`, `markedMethodsAreNeverCalledFromTheirOwnClass`, `backgroundMethodsAreNeverCalledDirectly`, `webCallsOnlyMarkedUseCases`, `webStaysOutOfPersistence`; giao dịch nhận bằng `AnnotationTransactionAttributeSource` của Spring; ngoại lệ `shared` liệt kê đích danh ba lớp; `Actor.isSystem()` đòi không có mã người dùng.

- [ ] **Step 5:** Chạy `ArchitectureRulesTest` trước khi sửa `EventRepublisher` → đỏ ở luật 1 và 2 (`EventRepublisher.republish`). Thêm `@SystemOnly`, thêm `"shared :: security"` vào 13 `package-info`. Chạy `verify -DskipITs` → SUCCESS.
- [ ] **Step 6:** Commit: `feat(shared): PLT-02 bốn đánh dấu quyền, điểm kiểm tra ở use case, luật ArchUnit (ADR-23, Đ-25)`. CI: `EventOutboxIT` vẫn xanh (gọi `republish()` từ luồng không đăng nhập → chạy dưới system).

---

### Task P02-T03b: `identity` cài `PermissionChecker` bằng jCasbin

**Files:**
- Modify: `backend/pom.xml` (dependency `org.casbin:jcasbin`, không ghi version; lý do trong PR: ADR-18)
- Create: `backend/src/main/resources/authz/model.conf` (chép nguyên khối ở `docs/bao-cao-cong-nghe.md:208-222`, bỏ dòng chú thích đường dẫn)
- Create trong `identity/infrastructure/`: `PolicyRow.java`, `PolicySource.java`, `CasbinRuleStore.java`, `CasbinPolicyAdapter.java`, `PolicyReloader.java`, `CasbinConfig.java`, `CasbinPermissionChecker.java`
- Modify: `application.yaml` (`logging.level.org.casbin: WARN`)
- Test: `identity/infrastructure/PolicyReloaderTest.java`, `CasbinPermissionCheckerTest.java`, `identity/PermissionEnumMatchesTableIT.java`

**Interfaces – Produces:**
```java
record PolicyRow(String ptype, List<String> values) {}
interface PolicySource { long currentVersion(); List<PolicyRow> fetch(); }
public class CasbinRuleStore implements PolicySource {}      // công khai: use case ở application/ gọi (T04a)
final class CasbinPolicyAdapter implements Adapter {}
public class PolicyReloader { PolicyReloader(PolicySource source, CasbinPolicyAdapter adapter, SyncedEnforcer enforcer);
    public synchronized void reload(); public void reloadIfNewer(long version);
    public void reloadIfStale(); public long loadedVersion(); }
static SyncedEnforcer CasbinConfig.newEnforcer(CasbinPolicyAdapter adapter)
```

- [ ] **Step 1: Kiểm thử đỏ** (không cần Docker, `PolicySource` giả trong bộ nhớ):
  - `PolicyReloaderTest.loadsRowsAndRemembersVersion`
  - `PolicyReloaderTest.failedFetchKeepsPreviousPolicy`: nạp xong, nguồn ném lỗi, `reload()` ném lỗi nhưng quyền cũ vẫn đúng, `loadedVersion` giữ nguyên.
  - `PolicyReloaderTest.readsVersionBeforeRows`: nguồn giả tăng phiên bản giữa `currentVersion` và `fetch`; `loadedVersion` là số cũ nên `reloadIfStale` nạp lại.
  - `PolicyReloaderTest.ignoresOlderMessage`: `reloadIfNewer(version cũ)` không gọi `fetch`.
  - `CasbinPermissionCheckerTest`: được trong công ty mình; công ty khác bị từ chối; quyền khác bị từ chối; `Actor.system()` bị từ chối; người không có vai trò bị từ chối.
- [ ] **Step 2: Mã**

```java
@Component
public class CasbinRuleStore implements PolicySource {
    private final JdbcClient jdbc;
    CasbinRuleStore(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Override
    public long currentVersion() {
        return jdbc.sql("select version from identity.authz_policy_version where id = 1")
                .query(Long.class).single();
    }

    @Override
    public List<PolicyRow> fetch() {
        return jdbc.sql("select ptype, v0, v1, v2, v3, v4, v5 from identity.casbin_rule")
                .query((rs, n) -> {
                    var values = new ArrayList<String>();
                    for (int column = 2; column <= 7; column++) {
                        var value = rs.getString(column);
                        if (value == null) {
                            break;
                        }
                        values.add(value);
                    }
                    return new PolicyRow(rs.getString(1), List.copyOf(values));
                })
                .list();
    }
}
```

```java
/** jCasbin chỉ đọc qua đây, từ bản đã lấy trước; ghi chính sách đi qua CasbinRuleStore trong use case (ADR-25). */
final class CasbinPolicyAdapter implements Adapter {
    private volatile List<PolicyRow> staged = List.of();

    void stage(List<PolicyRow> rows) { staged = List.copyOf(rows); }

    @Override
    public void loadPolicy(Model model) {
        for (var row : staged) {
            model.addPolicy(row.ptype().substring(0, 1), row.ptype(), new ArrayList<>(row.values()));
        }
    }

    @Override public void savePolicy(Model model) { throw readOnly(); }
    @Override public void addPolicy(String sec, String ptype, List<String> rule) { throw readOnly(); }
    @Override public void removePolicy(String sec, String ptype, List<String> rule) { throw readOnly(); }
    @Override public void removeFilteredPolicy(String sec, String ptype, int index, String... values) { throw readOnly(); }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Policy is written only by identity use cases (ADR-21, ADR-25)");
    }
}
```

```java
public class PolicyReloader {
    private final PolicySource source;
    private final CasbinPolicyAdapter adapter;
    private final SyncedEnforcer enforcer;
    private volatile long loadedVersion = -1;

    PolicyReloader(PolicySource source, CasbinPolicyAdapter adapter, SyncedEnforcer enforcer) {
        this.source = source;
        this.adapter = adapter;
        this.enforcer = enforcer;
    }

    // đọc phiên bản TRƯỚC dòng: lỡ có commit chen giữa thì chỉ nạp thừa một lần, không bao giờ sót
    public synchronized void reload() {
        long version = source.currentVersion();
        adapter.stage(source.fetch()); // lỗi DB dừng ở đây, bộ nhớ giữ nguyên
        enforcer.loadPolicy();
        loadedVersion = version;
    }
    public void reloadIfNewer(long version) { if (version > loadedVersion) reload(); }
    public void reloadIfStale() { if (source.currentVersion() != loadedVersion) reload(); }
    public long loadedVersion() { return loadedVersion; }
}
```

```java
@Configuration(proxyBeanMethods = false)
class CasbinConfig {
    static SyncedEnforcer newEnforcer(CasbinPolicyAdapter adapter) {
        try {
            var model = new Model();
            model.loadModelFromText(
                    new ClassPathResource("authz/model.conf").getContentAsString(StandardCharsets.UTF_8));
            var enforcer = new SyncedEnforcer(model, adapter);
            enforcer.enableLog(false); // mặc định ghi mọi lần kiểm quyền, kèm mã người dùng
            enforcer.enableAutoSave(false);
            return enforcer;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    CasbinPolicyAdapter casbinPolicyAdapter() {
        return new CasbinPolicyAdapter();
    }

    @Bean
    SyncedEnforcer casbinEnforcer(CasbinPolicyAdapter adapter) {
        return newEnforcer(adapter);
    }

    @Bean
    PolicyReloader policyReloader(CasbinRuleStore store, CasbinPolicyAdapter adapter, SyncedEnforcer enforcer) {
        var reloader = new PolicyReloader(store, adapter, enforcer);
        reloader.reload(); // JdbcClient phụ thuộc Flyway nên bảng đã có
        return reloader;
    }
}
```
`CasbinPermissionChecker` nhận `SyncedEnforcer` **và** `PolicyReloader` (để chắc chính sách đã nạp trước lần kiểm đầu):

```java
@Override
public boolean isAllowed(Actor actor, Permission permission) {
    if (actor.isSystem() || actor.userId() == null || actor.companyId() == null) {
        return false;
    }
    return enforcer.enforce(actor.userId().toString(), actor.companyId().toString(), permission.code());
}
```

- [ ] **Step 3:** `PermissionEnumMatchesTableIT`: tập `code` trong `identity.permissions` bằng tập `Permission.values().code()`.
- [ ] **Step 4:** `verify -DskipITs` → SUCCESS. Commit: `feat(identity): PLT-02 kiểm quyền bằng jCasbin trên identity.casbin_rule (ADR-18, ADR-25)`.

---

### Task P02-T04a: Đường ghi chính sách (BR-30)

**Files:**
- Modify: `identity/infrastructure/CasbinRuleStore.java` (thêm `grant`, `revoke`, `assign`, `unassign`, `permissionsOfRole`, `rolesOfUser`, `lockVersion`, `bumpVersion`)
- Create: `identity/infrastructure/RoleDirectory.java` (đọc/khoá vai trò, người dùng, mã quyền; tăng `version` của dòng)
- Create: `identity/application/ChangeRolePermissionsUseCase.java`, `AssignUserRolesUseCase.java`, `PolicyChangePublisher.java`
- Test: `identity/PolicyWriteIT.java`, `identity/TestAccounts.java` (fixture dùng lại ở T06)
- Modify: Đ-32 (mã `errors[]`, `entity_type`)

**Interfaces – Produces:**
```java
public class ChangeRolePermissionsUseCase {
    public record Command(UUID roleId, Set<String> permissionCodes, long expectedVersion) {}
    @RequiresPermission(Permission.USER_MANAGE) @Transactional public void handle(Command command)
}
public class AssignUserRolesUseCase {
    public record Command(UUID userId, Set<String> roleCodes, long expectedVersion) {}
    @RequiresPermission(Permission.USER_MANAGE) @Transactional public void handle(Command command)
}
public final class TestAccounts { // chỉ trong kiểm thử: chèn users + dòng g, tăng phiên bản, reload()
    public static UUID create(JdbcClient jdbc, PolicyReloader reloader, UUID companyId, String... roleCodes)
}
// identity/infrastructure
public class RoleDirectory {
    public record Row(UUID id, String code, long version) {}          // code của người dùng = id dạng chữ
    public Optional<Row> lockRole(UUID companyId, UUID roleId);        // for update, archived_at is null
    public Optional<Row> lockUser(UUID companyId, UUID userId);        // for update
    public Set<String> knownPermissions(Set<String> codes);
    public Set<String> activeRoleCodes(UUID companyId, Set<String> codes);
    public void touchRole(UUID roleId, Instant at, UUID by);           // version + 1
    public void touchUser(UUID userId, Instant at, UUID by);
}
// CasbinRuleStore thêm
public void lockVersion();            public long bumpVersion();
public Set<String> permissionsOfRole(UUID companyId, String roleCode);
public Set<String> rolesOfUser(UUID companyId, UUID userId);
public void grant(UUID companyId, String roleCode, String permission);
public void revoke(UUID companyId, String roleCode, String permission);
public void assign(UUID companyId, UUID userId, String roleCode);
public void unassign(UUID companyId, UUID userId, String roleCode);
```

Trình tự trong **một giao dịch** (cả hai use case):
1. `companyId` lấy từ `Actor`. Khoá dòng đích `for update` theo `(id, company_id)` (vai trò: thêm `archived_at is null`); không có → 404 `NOT_FOUND`.
2. `version` khác `expectedVersion` → 409 `VERSION_CONFLICT`. Rồi khoá dòng phiên bản chính sách (`for update`) **trước** khi kiểm mã, để lần ghi khác không chen giữa kiểm và ghi.
3. Kiểm mã: quyền không có trong `identity.permissions` → 422 `VALIDATION_FAILED`, `errors[] = {permissionCodes, UNKNOWN_PERMISSION}`; vai trò không có hoặc đã lưu trữ → `{roleCodes, UNKNOWN_ROLE}`.
4. Đọc tập hiện tại, tính phần thêm và bớt. Không đổi gì → trả về, không ghi.
5. `revoke`/`grant` (hoặc `unassign`/`assign`); `update … set version = version + 1, updated_at = :now (Clock), updated_by = :actor`.
6. `bumpVersion()` trả số mới; `publishEvent(new AuditRecord(companyId, "AUTHZ_POLICY_CHANGED", "Role"|"User", id, Map.of("permissions"|"roles", trước đã sắp xếp), Map.of(…sau), null, null))`.
7. `publisher.afterCommit(newVersion)`.

Thao tác ghi của store bắt đầu bằng `Assert.state(TransactionSynchronizationManager.isActualTransactionActive(), "…")`.

```java
@Component
class PolicyChangePublisher {
    void afterCommit(long version) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    reloader.reload();
                } catch (RuntimeException e) { // đã commit: không trả lỗi cho người dùng, việc 60 giây sẽ bù
                    log.warn("Authorization policy reload failed after commit of version {}", version, e);
                }
            }
        });
    }
}
```

- [ ] **Step 1: Kiểm thử đỏ** `PolicyWriteIT` (người gọi đặt vào `SecurityContextHolder`):
  `BR30_policyChangeIsAudited` (dòng nhật ký có hành động, `before`, `after`, người sửa; phiên bản +1; `casbin_rule` đổi; checker thấy ngay sau commit), `BR30_roleAssignmentIsAudited`, `unchangedPermissionsWriteNothing`, `unknownPermissionIs422AndNothingChanges`, `unknownRoleIs422`, `roleOfAnotherCompanyIsNotFound`, `staleVersionIsConflict`, `callerWithoutUserManageIsForbidden`, `systemActorIsForbidden`, `rollbackLeavesNoTrace` (gọi use case trong `TransactionTemplate` rồi ném lỗi: dòng, phiên bản, nhật ký, quyền trong bộ nhớ đều không đổi), `BR30_auditFailureRollsBackPolicy` (bean kiểm thử `@EventListener` nhận `AuditRecord`, ném lỗi khi cờ bật: chính sách và phiên bản không đổi).
- [ ] **Step 2:** Viết `RoleDirectory`, bổ sung `CasbinRuleStore`, hai use case, publisher.
- [ ] **Step 3:** `verify -DskipITs` (ArchUnit kiểm đánh dấu). Commit: `feat(identity): PLT-02 đổi quyền vai trò và gán vai trò cùng giao dịch với nhật ký (BR-30, Đ-23)`.

---

### Task P02-T04b: Đồng bộ nhiều máy chủ

**Files:**
- Create: `shared/infrastructure/RedisMessagingConfig.java` (một `RedisMessageListenerContainer` cho cả ứng dụng, có `ErrorHandler` ghi log)
- Create: `identity/infrastructure/RedisPolicyWatcher.java`, `identity/application/PolicyVersionCheck.java`
- Modify: `identity/application/PolicyChangePublisher.java` (sau `reload()` gọi `watcher.publish(version)`, kể cả khi nạp lỗi), `application.yaml` (`tms.authz.version-check-interval: PT60S`), tab 1 § Việc chạy nền, Đ-32
- Test: `identity/infrastructure/RedisPolicyWatcherTest.java` (không cần Docker), `identity/PolicySyncIT.java`

```java
/** Watcher của jCasbin trên Spring Data Redis, dùng chung một client Redis (ADR-20, ADR-21). */
@Component
public class RedisPolicyWatcher implements Watcher, MessageListener, SubscriptionListener {

    record PolicyChanged(String instanceId, long version) {}

    private static final Logger log = LoggerFactory.getLogger(RedisPolicyWatcher.class);

    private final String instanceId = UUID.randomUUID().toString();
    private final String channel;
    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final PolicyReloader reloader;
    private final Counter publishErrors;
    private volatile Consumer<String> callback;

    RedisPolicyWatcher(RedisMessageListenerContainer container, StringRedisTemplate redis, JsonMapper json,
            PolicyReloader reloader, @Value("${tms.env}") String env, MeterRegistry meters) {
        this.channel = "tms:" + env + ":authz:policy-changed";
        this.redis = redis;
        this.json = json;
        this.reloader = reloader;
        this.publishErrors = meters.counter("tms.authz.publish.errors");
        this.callback = payload ->
                reloader.reloadIfNewer(json.readValue(payload, PolicyChanged.class).version());
        container.addMessageListener(this, ChannelTopic.of(channel));
    }

    public void publish(long version) {
        try {
            redis.convertAndSend(channel, json.writeValueAsString(new PolicyChanged(instanceId, version)));
        } catch (DataAccessException e) { // Redis hỏng: máy khác bắt kịp nhờ so phiên bản
            publishErrors.increment();
            log.warn("Could not announce authorization policy version {}", version, e);
        }
    }

    @Override
    public void update() {
        publish(reloader.loadedVersion());
    }

    @Override
    public void onMessage(Message message, byte @Nullable [] pattern) {
        try {
            callback.accept(new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            log.warn("Could not apply authorization policy message", e);
        }
    }

    /** Đăng ký lần đầu và mỗi lần nối lại: tin phát trong lúc mất kết nối đã mất, nên nạp lại ngay. */
    @Override
    public void onChannelSubscribed(byte[] subscribed, long count) {
        try {
            reloader.reload();
        } catch (RuntimeException e) {
            log.warn("Could not reload authorization policy after subscribing", e);
        }
    }

    @Override
    public void setUpdateCallback(Runnable runnable) {
        this.callback = payload -> runnable.run();
    }

    @Override
    public void setUpdateCallback(Consumer<String> consumer) {
        this.callback = consumer;
    }
}
```
Ứng dụng **không** gọi `enforcer.setWatcher` (hàm đó nạp lại không qua `PolicyReloader`).

```java
@Component
public class PolicyVersionCheck {
    // Chạy trên MỌI máy chủ (không ShedLock): mỗi máy giữ bản chính sách riêng trong bộ nhớ (Đ-32)
    @Scheduled(fixedDelayString = "${tms.authz.version-check-interval:PT60S}")
    @SystemOnly
    public void run() { reloader.reloadIfStale(); }
}
```

- [ ] **Step 1: Kiểm thử đỏ** `RedisPolicyWatcherTest`:
  - `startsWhenRedisIsDown`: `LettuceConnectionFactory` trỏ cổng không ai nghe (cổng vừa mở rồi đóng); tạo container + watcher, `start()` không ném lỗi trong 10 giây.
  - `publishWithRedisDownDoesNotThrow`.
  - `olderOrMalformedMessageDoesNotReload` (reloader trên nguồn giả).
  Nếu `startsWhenRedisIsDown` đỏ vì `RedisMessageListenerContainer.start()` ném lỗi: đặt `setAutoStartup(false)` và khởi động ở luồng nền có thử lại; ghi cách làm vào PR.
- [ ] **Step 2:** Viết watcher, cấu hình, việc nền. `PolicySyncIT`: `publishesNewVersionAfterCommit` (nghe kênh bằng container riêng), `nothingPublishedOnRollback`, `versionCheckReloadsAfterExternalBump` (sửa bảng + tăng phiên bản bằng SQL, gọi `PolicyVersionCheck.run()` không đăng nhập).
- [ ] **Step 3:** `verify -DskipITs`. Commit: `feat(identity): PLT-02 watcher Redis và so phiên bản chính sách mỗi 60 giây (ADR-21)`.

---

### Task P02-T05: Ma trận quyền và bốn ca nhiều máy chủ

**Files:**
- Create: `backend/src/test/resources/authz/permission-matrix.yaml` (**chép tay từ bảng tab 7**, không sinh từ migration)
- Create: `identity/infrastructure/PermissionMatrixTest.java`, `CasbinMultiInstanceIT.java`
- Modify: `identity/IdentitySeedIT.java` (thêm `databaseSeedMatchesMatrix`: tập `(v0, v2)` của dòng `p` công ty `ANL` bằng tập trong YAML)
- Modify: `docs/dinh-chinh-dac-ta.md` (Đ-32: mục lệch số 7)

Nội dung YAML:
```yaml
# Chép tay từ docs/07-bao-mat.md § Quyền. Sửa ở đây khi và chỉ khi bảng tab 7 đổi.
user.manage: [ADMIN]
settings.manage: [ADMIN]
masterdata.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
masterdata.write: [ADMIN, DISPATCHER]
contract.write: [ADMIN, ACCOUNTANT]
carrier.write: [ADMIN, DISPATCHER]
fleet.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
fleet.write: [ADMIN]
fleet.status: [ADMIN, DISPATCHER]
order.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
order.write: [ADMIN, DISPATCHER]
trip.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
trip.dispatch: [ADMIN, DISPATCHER]
trip.backfill: [DISPATCHER]
trip.edit_completed: [DISPATCHER]
edit.approve: [ACCOUNTANT]
workitem.handle: [DISPATCHER]
map.view: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
paperwork.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
paperwork.office: [ACCOUNTANT]
statement.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
statement.export: [ACCOUNTANT, DIRECTOR]
statement.manage: [ACCOUNTANT]
period.close: [ACCOUNTANT]
period.reopen.request: [ACCOUNTANT]
period.reopen.approve: [DIRECTOR]
report.read: [ADMIN, DISPATCHER, ACCOUNTANT, DIRECTOR]
report.export: [DIRECTOR]
audit.read: [ADMIN, DIRECTOR]
audit.read.settlement: [ACCOUNTANT]
sos.escalation: [DIRECTOR]
driver.self: [DRIVER]
```

- [ ] **Step 1:** `PermissionMatrixTest` (không cần Docker): đọc YAML (SnakeYAML); đọc khối giữa `-- grants:begin` và `-- grants:end` của `R__zz_identity_default_roles.sql` bằng regex `\('([A-Z]+)','([a-z_.]+)'\)`; nạp thành `PolicyRow` qua `PolicyReloader` (mỗi vai trò một người); `@ParameterizedTest` 160 ô: `isAllowed(user, permission) == matrix.get(permission).contains(role)`; thêm `matrixCoversExactlyThe32Permissions`. Chạy → đỏ (chưa có YAML) → viết YAML → xanh. Chứng minh bắt lỗi: tạm đổi một ô trong YAML, thấy đỏ đúng ô, trả lại.
- [ ] **Step 2:** `CasbinMultiInstanceIT`. Máy A = bean của ứng dụng. Máy B dựng tay: `CasbinPolicyAdapter`, `CasbinConfig.newEnforcer`, `PolicyReloader`, container + `RedisPolicyWatcher`, `ScheduledExecutorService` chạy `reloadIfStale` theo chu kỳ của ca. Mọi thay đổi làm qua `ChangeRolePermissionsUseCase` ở A; `@AfterEach` trả quyền cũ.

| Ca | Chu kỳ so của B | Cách làm | Mong đợi |
| --- | --- | --- | --- |
| `changeOnAIsSeenByBWithinOneSecond` | 1 giờ | đổi ở A | `await().atMost(1s)` B thấy |
| `withRedisDownBCatchesUpByVersionCheck` | 2 giây | `pauseContainerCmd` Redis, đổi ở A; `finally` unpause, chờ `PING` | B thấy trong ≤ 60 giây |
| `rolledBackChangeIsSeenByNobody` | 1 giây | use case trong giao dịch rồi rollback | sau 3 giây A, B, DB không đổi |
| `bReloadsAsSoonAsItsRedisIsBack` | 1 giờ | B nghe một Redis **riêng** cổng cố định; `stopContainerCmd`, đổi ở A, `startContainerCmd` | B thấy trong ≤ 30 giây dù chu kỳ 1 giờ ("nạp lại ngay" của ADR-21; 30 giây là dung sai cho container khởi động và Lettuce nối lại) |

Nếu ca 4 đỏ vì `onChannelSubscribed` không được gọi lại khi Lettuce tự nối lại: nghe thêm `ConnectionActivatedEvent` trên `ClientResources.eventBus()` trong `RedisPolicyWatcher`.

- [ ] **Step 3:** `verify -DskipITs`. Commit: `test(identity): PLT-02 ma trận 5×32 và bốn ca đồng bộ nhiều máy chủ (ADR-21)`.

---

### Task P02-T06a: `GET /audit-log` (PLT-04) và `x-permission`

**Files:**
- Modify: `shared/AccessScope.java`; Create: `shared/PageResult.java`, `shared/security/UseCaseEndpoint.java`, `shared/web/PermissionOperationCustomizer.java`, `shared/web/UseCasePermission.java`
- Create: `db/migration/V202612020910__audit_index_audit_log.sql`
- Create: `audit/application/SearchAuditLogUseCase.java`, `AuditEntry.java`, `audit/infrastructure/AuditLogQuery.java`, `audit/web/AuditLogController.java`
- Modify: `TestWebSecurityConfig.java` (chuỗi kiểm thử phủ mọi `/api/v1/**`; thêm header `X-Test-Company`, `X-Test-Roles`)
- Test: `shared/web/UseCasePermissionTest.java`, `audit/AuditLogApiIT.java`, `UseCaseRules` (luật 6)
- Modify: `api/openapi.yaml`, tab 4 (`x-permission`, tham số `/audit-log`), tab 3 (chỉ mục), Đ-32, `CLAUDE.md` (cách khai `x-permission`)

**Interfaces – Produces:**
```java
public record AccessScope(UUID companyId, @Nullable Set<String> auditEntityTypes) { // null = mọi loại đối tượng
    public static AccessScope company(UUID companyId);
    public static AccessScope auditLimitedTo(UUID companyId, Set<String> entityTypes);
}
public record PageResult<T>(List<T> items, int page, int size, long total) {}
@Target(METHOD) @Retention(RUNTIME) public @interface UseCaseEndpoint { Class<?> value(); }
```

Chỉ mục:
```sql
create index ix_audit_log_company_time on audit.audit_log (company_id, occurred_at desc, id desc);
create index ix_audit_log_entity on audit.audit_log (company_id, entity_type, entity_id);
create index ix_audit_log_actor on audit.audit_log (company_id, actor_user_id, occurred_at desc);
```

Use case:
```java
@Component
public class SearchAuditLogUseCase {
    /** Phạm vi của audit.read.settlement (tab 7, Đ-11). */
    static final Set<String> SETTLEMENT_ENTITY_TYPES = Set.of(
            "SettlementPeriod", "StatementLine", "StatementVersion",
            "PeriodReopenRequest", "Correction", "Paperwork");

    public record Query(@Nullable String entityType, @Nullable UUID entityId, @Nullable UUID actorUserId,
            @Nullable Instant from, @Nullable Instant to, int page, int size, boolean ascending) {}

    @RequiresPermission(anyOf = {Permission.AUDIT_READ, Permission.AUDIT_READ_SETTLEMENT})
    @Transactional(readOnly = true)
    public PageResult<AuditEntry> handle(Query query) {
        if (query.from() != null && query.to() != null && !query.from().isBefore(query.to())) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("to", "INVALID_RANGE", "to phải sau from")));
        }
        var actor = context.currentActor().orElseThrow();
        var companyId = context.requireCompanyId();
        var scope = permissions.isAllowed(actor, Permission.AUDIT_READ)
                ? AccessScope.company(companyId)
                : AccessScope.auditLimitedTo(companyId, SETTLEMENT_ENTITY_TYPES);
        return log.search(scope, query);
    }
}
```
`AuditLogQuery.search`: SQL tham số hoá, luôn `company_id = :company`; `scope.auditEntityTypes()` khác null thì thêm `entity_type in (:allowed)` (bộ lọc của người dùng chỉ thu hẹp thêm); `count(*)` rồi `order by occurred_at <dir>, id <dir> limit :size offset :page*size`. `<dir>` chọn từ hai hằng chuỗi, không ghép dữ liệu người dùng.

Controller: `GET /api/v1/audit-log`, `@UseCaseEndpoint(SearchAuditLogUseCase.class)`, `page` `@Min(0)` mặc định 0, `size` `@Min(1) @Max(200)` mặc định 50, `sort` `@Pattern(regexp = "occurredAt,(asc|desc)")` mặc định `occurredAt,desc`.

`UseCasePermission.describe(Class<?>)`: tìm **đúng một** phương thức có đánh dấu; `@PublicEndpoint` → `"public"`; `@AuthenticatedOnly` → `"authenticated"`; `@RequiresPermission` → `Map` chỉ gồm `allOf`/`anyOf` khác rỗng; `@SystemOnly`, không có hoặc hơn một phương thức → `IllegalStateException`. `PermissionOperationCustomizer implements OperationCustomizer`: có `@UseCaseEndpoint` thì `operation.addExtension("x-permission", describe(…))`.

Luật 6 `endpointCallsItsDeclaredUseCase`: phương thức `@UseCaseEndpoint(X.class)` có lời gọi tới `X`.

- [ ] **Step 1: Kiểm thử đỏ** `UseCasePermissionTest` (bốn loại + hai lỗi) và `AuditLogApiIT`: `adminSeesEveryEntityType`, `settlementOnlySeesSettlementEntityTypes`, `settlementOnlyCannotWidenByFilter` (`entityType=Role` → rỗng), `driverIsForbidden`, `anonymousIs401`, `filtersByEntityActorAndTime`, `paginatesWithTotal`, `sizeAbove200Is422`, `unknownSortIs422`, `otherCompanyEntriesAreHidden`. Dữ liệu tạo bằng `AuditRecord` với `entityId` riêng từng ca (nhật ký không xoá được).
- [ ] **Step 2:** Viết mã cho tới khi `verify -DskipITs` xanh.
- [ ] **Step 3:** `api/openapi.yaml`: máy chưa có Docker, lấy bản sinh ra từ log bước "api/openapi.yaml khớp bản trong repo" của CI rồi commit (cách của P01-T03).
- [ ] **Step 4:** Commit: `feat(audit): PLT-04 tra cứu nhật ký theo phạm vi quyền, x-permission trong OpenAPI (Đ-32)`.

---

### Task P02-T06b: Kiểm thử quyền mọi endpoint, đóng phase

**Files:**
- Create: `backend/src/test/java/vn/anlogistics/tms/EndpointExpectation.java`, `EndpointExpectationTest.java`, `EndpointPermissionIT.java`
- Modify: `docs/plan/README.md`, `CLAUDE.md` (Current state, Commands), `docs/plan/P04-identity-settings.md` (điểm chặn `user_branches`, quy tắc `user.manage` cuối cùng), `docs/dinh-chinh-dac-ta.md` (Đ-32: mục lệch số 6)

`static Set<Integer> EndpointExpectation.of(@Nullable Object xPermission, @Nullable String role, Map<String, List<String>> matrix, boolean hasPathParameter)` (`role = null` là chưa đăng nhập; `matrix` đọc từ `permission-matrix.yaml`) trả tập mã HTTP chấp nhận:

| `x-permission` | Chưa đăng nhập | Đủ quyền | Thiếu quyền |
| --- | --- | --- | --- |
| thiếu hoặc sai dạng | lỗi kiểm thử | lỗi | lỗi |
| `public` | 2xx, 404 nếu có tham số đường dẫn, 429 | như bên trái | – |
| `authenticated` | 401 | 2xx (404 nếu có tham số) | – |
| `allOf`/`anyOf` | 401 | 2xx (404 nếu có tham số) | 403 |

`EndpointPermissionIT`: `@TestFactory` đọc `/v3/api-docs`; mỗi (đường dẫn × phương thức) × (5 vai trò + chưa đăng nhập) một `DynamicTest`; tham số đường dẫn thay bằng UUID ngẫu nhiên; endpoint có `requestBody` phải có mẫu thân trong bảng `BODIES` (khoá `"POST /api/v1/…"`), thiếu thì lỗi; người dùng mỗi vai trò tạo bằng `TestAccounts`; thêm ca `coversAtLeastAuditLog` để bảng không bao giờ rỗng. Đăng nhập giả bằng header của `TestWebSecurityConfig` tới khi P04-T01 thay.

- [ ] **Step 1:** `EndpointExpectationTest` đỏ → `EndpointExpectation` → xanh (không cần Docker), gồm ca `missingXPermissionFails`.
- [ ] **Step 2:** `EndpointPermissionIT`; `verify -DskipITs`; commit `test(audit): PLT-04 kiểm thử quyền mọi endpoint theo x-permission`.
- [ ] **Step 3:** Sau khi CI xanh: kiểm từng ô "Tiêu chí ra phase" (mục dưới), đặt P02 `XONG (yyyy-mm-dd)`.

---

## Kết thúc phase

- [x] Ma trận 5 × 32 xanh (`PermissionMatrixTest`, `IdentitySeedIT.databaseSeedMatchesMatrix`); bốn ca ADR-21 xanh (`CasbinMultiInstanceIT`) – bằng chứng: lượt CI.
- [x] Use case thiếu đánh dấu hoặc có hai làm build lỗi (`UseCaseRulesTest` với lớp mẫu, `ArchitectureRulesTest`).
- [x] `EndpointPermissionIT` chạy trên `GET /api/v1/audit-log`.
- [x] Không có bảng `role_permissions`, `user_roles` (`IdentitySeedIT.noRolePermissionTables`); `grep -r "@PreAuthorize" backend/src` rỗng và luật `noMethodSecurityAnnotations` xanh.
- [x] `docs/plan/README.md` cập nhật; Đ-32, ADR-25, tab 1/3/4/7 khớp mã.

## Chuyển sang phase sau

- `EndpointPermissionIT` chỉ thấy `/api/v1/**` (springdoc `paths-to-match`): P15 làm `/p/{code}` phải kiểm quyền công khai và 429 bằng kiểm thử riêng.
- `EndpointPermissionIT` thay tham số đường dẫn bằng UUID ngẫu nhiên và chấp nhận 404 cho người đủ quyền: phase làm API tài xế phải có kiểm thử riêng cho "tài xế khác thì 404" (BR-19).
- P04-T01: thay đăng nhập giả của `TestWebSecurityConfig`/`EndpointPermissionIT`; trả 401 ở tầng bộ lọc; `BootstrapSecurityConfig` hiện chặn `/api/v1/audit-log` trên môi trường thật cho tới lúc đó.
- P04: `IdempotencyFilter` lưu cả phản hồi 403 trong 24 giờ và trả lại phản hồi thành công cũ mà không kiểm lại quyền; chốt cách xử lý khi có đăng nhập thật.
- P04-T01: `@PublicEndpoint` đầu tiên (`/auth/login`) cần Bucket4j và kiểm thử 429 (ADR-23).
- P04-T03: endpoint `/roles` gọi hai use case của T04a; lưu trữ vai trò (xoá dòng `p`, `g`; vai trò hệ thống không lưu trữ được), use case lưu trữ khoá dòng vai trò rồi dòng phiên bản như hai use case của T04a; tab 4 chưa có endpoint lưu trữ, P04 sửa tab 4 nếu thêm.
