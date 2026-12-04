# P04 · Đăng nhập, tài khoản, vai trò, cài đặt, đồng ý – plan chi tiết

> **For agentic workers:** Làm từng task theo TDD (kiểm thử mang mã BR viết trước, chạy đỏ, viết mã tối thiểu, chạy xanh). Mỗi task / sub-task một nhánh và một PR (~≤ 400 dòng không tính mã sinh). Đánh dấu `[x]` khi hoàn thành từng bước.

**Goal:** Người dùng thật đăng nhập bằng số điện thoại (`+84…`) và mật khẩu Argon2id, phiên cookie Spring Session JDBC (web 8 giờ, PWA 30 ngày) có CSRF và giới hạn gọi Bucket4j trên PostgreSQL; quản trị quản lý tài khoản, phiên thiết bị, vai trò/quyền, chi nhánh (`AccessScope`), 22 tham số cài đặt và 11 nhóm lý do (cache Redis); tài xế ghi nhận/rút đồng ý xử lý dữ liệu vị trí (`BR-28`) và phát `ConsentGranted`/`ConsentWithdrawn`.

**Architecture:**
- `identity`: giữ xác thực (Spring Security `SecurityFilterChain`, `Argon2PasswordEncoder`, `PhoneNormalizer` dùng libphonenumber, `LoginRateLimiter` dùng Bucket4j PostgreSQL trên `shared.rate_limit_buckets`), quản lý phiên (`identity.user_sessions` gắn `PRIMARY_ID` của `shared.spring_session`), tài khoản (`users`, `user_branches`), vai trò/quyền (gọi `ChangeRolePermissionsUseCase` và `AssignUserRolesUseCase` đã có từ P02), đồng ý vị trí (`identity.consents`). Công khai qua `IdentityApi` khi phân hệ khác cần.
- `shared`: bổ sung `AccessScope` có thêm `branchIds` (lọc chi nhánh), `AuditAction` (`PERSONAL_DATA_VIEWED`, `PERSONAL_DATA_EXPORTED`), `ErrorCode.LAST_USER_MANAGER` (422, Đ-34), `RequestMetadata` (lấy IP/User-Agent hiện tại để `AuditLogWriter` điền `audit_log.ip`, `audit_log.user_agent`), và hai record sự kiện `ConsentGranted`, `ConsentWithdrawn` trong `shared.events.identity` (triển khai `CarriedStateEvent`).
- `settings`: khai báo `SettingKey<T>` kiểu an toàn cho đúng 22 khoá ở Đ-12; `SettingsApi.get(SettingKey<T>)` và danh mục lý do dùng cache Redis `settings` (TTL 10 phút) và `reason-codes` (TTL 1 giờ) đã cấu hình sẵn trong `CacheConfig.TTL`, `@CacheEvict` sau commit (`transactionAware()`), `@Cacheable(unless = "#result == null")`.

**Tech Stack:** Spring Boot 4.1.3, Spring Security 7.1.3, Spring Session JDBC (`shared.spring_session*`), Spring Data Redis 4.1.3 (Lettuce), jCasbin 1.99.0, Flyway + PostgreSQL 18, `com.bucket4j:bucket4j_jdk17-postgresql:8.23.0` (đã ghim trong `dependencyManagement`), `com.googlecode.libphonenumber:libphonenumber:9.0.44` (đã ghim trong `dependencyManagement`), `org.bouncycastle:bcprov-jdk18on` (thư viện mới cần ghi lý do trong PR vì `Argon2PasswordEncoder` của Spring Security yêu cầu BouncyCastle lúc chạy).

## Global Constraints

- Mọi use case có đúng một đánh dấu: `@RequiresPermission(value|anyOf)`, `@AuthenticatedOnly`, `@PublicEndpoint`, `@SystemOnly` (ADR-23). Không dùng `@PreAuthorize`.
- Mọi controller method mang `@UseCaseEndpoint` khớp use case để `PermissionOperationCustomizer` xuất `x-permission` vào `api/openapi.yaml`.
- Không sửa migration đã commit; tạo migration mới `V{yyyyMMddHHmm}__{schema}_{mô_tả}.sql`. Dữ liệu khởi tạo phụ thuộc công ty đặt tiền tố `R__zz_` và dùng `insert … on conflict do nothing` (Đ-13, Đ-32).
- Không ghi số điện thoại đầy đủ, mật khẩu, cookie, token vào log (dùng `PhoneMasker`). Không cache dữ liệu cá nhân vào Redis (ADR-20).
- Thời gian lấy từ `Clock` tiêm vào; lưu UTC; ngày nghiệp vụ theo `Asia/Ho_Chi_Minh`.
- `domain/` không import Spring; `@Transactional` chỉ ở `..application..`; không Lombok; `@NullMarked`; coverage `domain/` ≥ 90%.
- Máy cục bộ chưa có Docker: chạy `./mvnw verify -DskipITs` và `pnpm verify` tại máy; mọi `*IT` chạy trên CI của PR.

---

## Căn cứ

| Nội dung | Nguồn |
| --- | --- |
| Đăng nhập SĐT `+84…`, Argon2id, mật khẩu ≥ 8 ký tự, danh sách phổ biến, buộc đổi lần đầu | `docs/07-bao-mat.md:7-10`; `docs/bao-cao-cong-nghe.md:335` |
| Khoá 15 phút sau 5 lần sai; 20 lần/phút/IP (Bucket4j PostgreSQL); ngưỡng là biến môi trường | `docs/07-bao-mat.md:11`; `docs/dinh-chinh-dac-ta.md:509,598` (Đ-12, Đ-13) |
| Spring Session JDBC, cookie `SESSION`, đổi mã phiên, web 8h / PWA 30 ngày, `user_sessions` | `docs/07-bao-mat.md:12-13`; `docs/adr/ADR-07-phien-cookie-spring-session-jdbc.md:17-24`; `docs/dinh-chinh-dac-ta.md:555-566` (Đ-13) |
| CSRF `CookieCsrfTokenRepository` (`XSRF-TOKEN` / `X-XSRF-TOKEN`) | `docs/07-bao-mat.md:14`; `docs/04-api-su-kien.md:15` |
| Vai trò `is_system`, `casbin_rule`, `AccessScope` chi nhánh, `user_branches` rỗng = mọi chi nhánh | `docs/07-bao-mat.md:19-28,67,71`; `docs/dinh-chinh-dac-ta.md:541-554` (Đ-13) |
| `PERSONAL_DATA_VIEWED` / `PERSONAL_DATA_EXPORTED` | `docs/07-bao-mat.md:96`; `docs/bao-cao-cong-nghe.md:338` |
| DDL `settings.settings`, `settings.reason_codes`, 22 khoá cài đặt, 11 nhóm lý do | `docs/dinh-chinh-dac-ta.md:460-509,568-583` (Đ-12, Đ-13) |
| Cache Redis `settings` (10m), `reason-codes` (1h), `CacheKeys.company(...)`, không cache null | `docs/bao-cao-cong-nghe.md:165-182`; `backend/src/main/java/vn/anlogistics/tms/shared/infrastructure/CacheConfig.java:30-58` |
| DDL `identity.consents`, BR-28, sự kiện `ConsentGranted` / `ConsentWithdrawn` | `docs/dinh-chinh-dac-ta.md:136-146` (Đ-05); `docs/02-nghiep-vu.md:170`; `docs/04-api-su-kien.md:145,148,189`; `docs/07-bao-mat.md:93-94` |
| Danh mục endpoint nền tảng và `/driver/consents`, mã lỗi HTTP | `docs/04-api-su-kien.md:21-34,63-76,145-148` |
| Quyền `tms_app` trên bảng kỹ thuật và `DELETE` | `docs/03-co-so-du-lieu.md:378-385` |
| Chốt hai điểm mở P04 (chặn gỡ `user.manage` cuối cùng; `GRANT DELETE` trên `user_branches`) | Đ-34 (xem mục **Lệch so với đặc tả** bên dưới) |

---

## Lệch so với đặc tả (đã chốt với chủ dự án ngày 2026-12-03 → Đ-34)

1. **`GRANT DELETE` trên `identity.user_branches` cho `tms_app`:**
   - **Lý do:** P04-T02/T03 cho phép cập nhật danh sách chi nhánh được gán của người dùng; `identity.user_branches` là bảng nối `(user_id, branch_id)` không có `archived_at` (Đ-13), nên đổi tập chi nhánh cần xoá dòng cũ.
   - **Hành động (trong PR P04-T02):** thêm migration `grant delete on identity.user_branches to tms_app`, bổ sung `identity.user_branches` vào danh sách bảng `tms_app` được `DELETE` tại `docs/03-co-so-du-lieu.md` § Quyền cơ sở dữ liệu, và ghi mục **Đ-34** vào `docs/dinh-chinh-dac-ta.md`.
2. **Chặn mất quyền `user.manage` cuối cùng (`422 LAST_USER_MANAGER`):**
   - **Lý do:** Tránh trường hợp quản trị tự khoá tài khoản, gỡ vai trò hoặc bỏ quyền `user.manage` khiến không còn tài khoản `ACTIVE` nào trong công ty có quyền `user.manage`.
   - **Hành động (trong PR P04-T02 & P04-T03):**
     - Thêm `ErrorCode.LAST_USER_MANAGER(422)` và cập nhật bảng mã lỗi ở `docs/04-api-su-kien.md` + quy tắc ở `docs/07-bao-mat.md` + mục **Đ-34** trong `docs/dinh-chinh-dac-ta.md`.
     - Kiểm tra dưới khoá `rules.lockVersion()` khi: (a) khoá tài khoản (`status = DISABLED`), (b) đổi vai trò của tài khoản (`AssignUserRolesUseCase`), (c) bỏ `user.manage` khỏi một vai trò (`ChangeRolePermissionsUseCase`), hoặc (d) lưu trữ vai trò tuỳ chỉnh đang giữ `user.manage`. Nếu sau thao tác không còn ít nhất 1 người dùng `ACTIVE` có quyền `user.manage` trong công ty → ném `BusinessRuleViolation(ErrorCode.LAST_USER_MANAGER, …)`.
3. **Thư viện bổ sung trong `backend/pom.xml`:**
   - Kích hoạt `bucket4j_jdk17-postgresql` và `libphonenumber` (đã có sẵn trong `dependencyManagement`).
   - Thêm `org.bouncycastle:bcprov-jdk18on` (ghim phiên bản cụ thể, ghi lý do trong PR P04-T01a: `Argon2PasswordEncoder` của Spring Security yêu cầu BouncyCastle lúc chạy).
4. **Văn bản chính sách dữ liệu vị trí (PLT-06):**
   - Chưa có bản chính thức từ khách/tư vấn pháp lý → dùng bản nháp nội bộ gắn phiên bản `1.0` (lưu trong `ConsentPolicy` / hằng có phiên bản hoặc tham số ứng dụng), giữ nguyên hợp đồng API để thay nội dung và tăng số phiên bản khi có bản chính thức.

---

## Kế hoạch từng task (TDD)

### P04-T01a · Nền tảng xác thực, Spring Session JDBC, rate limit, CSRF
Nhánh: `feat/PLT-01-auth-foundation`

- [ ] **Bước 1: Khai báo thư viện và cấu hình môi trường**
  - Sửa `backend/pom.xml`: thêm dependencies `bucket4j_jdk17-postgresql`, `libphonenumber`, và `org.bouncycastle:bcprov-jdk18on` (ghim version).
  - Sửa `backend/src/main/resources/application.yaml`:
    - Bật lại `spring.session.jdbc.cleanup-cron` (hằng giờ `0 0 * * * *`), `spring.session.jdbc.table-name: shared.SPRING_SESSION`, `server.servlet.session.cookie.name: SESSION`, `http-only: true`, `same-site: lax`, `path: /` (`secure: true` ở profile prod/staging, linh hoạt theo `TMS_COOKIE_SECURE:true`, `false` ở `local`/test HTTP).
    - Thêm cấu hình biến môi trường bảo mật dưới `tms.security.*` (Đ-12, không nằm trong bảng `settings`): `max-failed-logins` (5), `lock-duration` (`PT15M`), `login-rate-limit-per-minute` (20), `web-session-timeout` (`PT8H`), `driver-session-timeout` (`P30D`), `last-seen-update-interval` (`PT5M`).
- [ ] **Bước 2: Migration cho phiên và giới hạn gọi**
  - Tạo `backend/src/main/resources/db/migration/V202612040900__shared_create_session_and_rate_limit.sql`:
    - Bảng `shared.spring_session` và `shared.spring_session_attributes` đúng chuẩn Spring Session JDBC PostgreSQL + chỉ mục.
    - Bảng `shared.rate_limit_buckets` đúng cấu trúc Bucket4j PostgreSQL (`id bigint primary key, state bytea`).
    - Bảng `identity.user_sessions` theo Đ-13 (`session_primary_id`, `company_id`, `user_id`, `client`, `device_id`, `device_name`, `ip`, `user_agent`, `created_at`, `last_seen_at`, `revoked_at`, `revoked_by`) + chỉ mục `(company_id, user_id, created_at desc)`.
    - Cấp `SELECT, INSERT, UPDATE, DELETE` cho `tms_app` trên `shared.spring_session`, `shared.spring_session_attributes`, `shared.rate_limit_buckets`, `identity.user_sessions` (đúng danh sách Đ-09, tab 3 § Quyền cơ sở dữ liệu).
- [ ] **Bước 3: Domain chuẩn hoá SĐT & chính sách mật khẩu (TDD)**
  - Viết test trước: `PhoneNormalizerTest` (`0901234567` → `+84901234567`, `+84901234567`, SĐT sai → lỗi) và `PasswordPolicyTest` (< 8 ký tự bị chặn, nằm trong danh sách mật khẩu phổ biến bị chặn, hợp lệ thì qua).
  - Cài `vn.anlogistics.tms.identity.domain.PhoneNormalizer` (libphonenumber vùng `VN`, định dạng E.164 `+84…`) và `vn.anlogistics.tms.identity.domain.PasswordPolicy` + danh sách mật khẩu phổ biến ở `backend/src/main/resources/identity/common-passwords.txt`.
  - Chạy `./mvnw test -Dtest=PhoneNormalizerTest,PasswordPolicyTest`.
- [ ] **Bước 4: Cấu hình `SecurityFilterChain`, Argon2id, CSRF, `UserDetailsService` rỗng**
  - Cài `vn.anlogistics.tms.identity.infrastructure.SecurityConfig`:
    - `PasswordEncoder` dùng `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`.
    - Tắt người dùng mặc định của Spring Boot (đăng ký `AuthenticationManager` hoặc `UserDetailsService` không tạo password ngẫu nhiên → kiểm log khởi động không còn `Using generated security password`).
    - `CookieCsrfTokenRepository.withHttpOnlyFalse()` với `XorCsrfTokenRequestAttributeHandler` / SPA handler (bỏ qua CSRF cho `/auth/login` nếu chưa có phiên, hoặc nhận từ cookie `XSRF-TOKEN` → header `X-XSRF-TOKEN`; xác nhận hành vi theo tab 7: mọi yêu cầu ghi gửi `X-XSRF-TOKEN`).
    - EntryPoint trả 401 `UNAUTHENTICATED` (hoặc `SESSION_REVOKED` nếu phiên có `revoked_at` trong `identity.user_sessions`), AccessDenied trả 403 `FORBIDDEN` theo RFC 9457 (`ProblemDetailsFactory`).
    - Filter cập nhật `identity.user_sessions.last_seen_at` tối đa 5 phút/lần và gia hạn thời hạn phiên (`WEB` 8h, `DRIVER_PWA` 30 ngày).
  - Cài `vn.anlogistics.tms.identity.infrastructure.LoginRateLimiter` dùng Bucket4j PostgreSQL (`shared.rate_limit_buckets`), 20 lần/phút/IP (đọc từ `tms.security.login-rate-limit-per-minute`).
- [ ] **Bước 5: Kiểm tra & commit**
  - Chạy `./mvnw verify -DskipITs` (unit tests, ArchUnit, Modulith, Spotless, JaCoCo).
  - Commit: `feat(identity): PLT-01 nền tảng phiên Spring Session JDBC, CSRF, Argon2id và Bucket4j`.

---

### P04-T01b · PLT-01 endpoints đăng nhập, đăng xuất, `/me`, đổi mật khẩu & `EndpointPermissionIT` thật
Nhánh: `feat/PLT-01-login-endpoints`

- [ ] **Bước 1: Viết kiểm thử trước (TDD)**
  - Unit tests cho `LoginUseCaseTest`:
    - Sai SĐT và sai mật khẩu trả cùng thông báo và mã lỗi (`401 UNAUTHENTICATED`).
    - Sai 5 lần liên tiếp → tăng `failed_login_count`, đặt `locked_until = now + 15m`; lần thứ 6 dù đúng mật khẩu vẫn bị khoá.
    - Tài khoản `DISABLED` trả cùng thông báo sai đăng nhập (không lộ trạng thái tài khoản).
    - Đăng nhập đúng reset `failed_login_count = 0`, `locked_until = null`, cập nhật `last_login_at`.
  - Unit tests cho `ChangeOwnPasswordUseCaseTest`: sai mật khẩu cũ bị từ chối; mật khẩu mới vi phạm `PasswordPolicy` → 422; thành công thì đặt `must_change_password = false` và ghi `AuditRecord`.
  - Integration test `AuthFlowIT` (chạy trên CI với PostGIS + Redis):
    - Khoá sau 5 lần sai; 21 lần/phút cùng IP → 429 `RATE_LIMITED`.
    - Đổi mã phiên (`SESSION` cookie đổi sau login), `WEB` 8h / `DRIVER_PWA` 30 ngày, `identity.user_sessions` ghi `device_id`, `device_name`, `ip`.
    - Thu hồi phiên → 401 `SESSION_REVOKED`.
    - Thiếu `X-XSRF-TOKEN` trên POST ghi → 403.
    - `GET /me` trả vai trò và tập quyền từ Casbin (`getImplicitPermissionsForUser`), kèm `mustChangePassword`.
- [ ] **Bước 2: Cài use cases & controllers**
  - `LoginUseCase` (`@PublicEndpoint`), `LogoutUseCase` (`@AuthenticatedOnly`), `GetCurrentUserUseCase` (`@AuthenticatedOnly`), `ChangeOwnPasswordUseCase` (`@AuthenticatedOnly`).
  - `AuthController` (`/api/v1/auth/login`, `/api/v1/auth/logout`) và `MeController` (`/api/v1/me`, `/api/v1/me/password`) mang `@UseCaseEndpoint`.
  - Thêm phương thức đọc quyền của người dùng vào `CasbinPermissionChecker` / `IdentityPolicyReader` (dùng `enforcer.getImplicitPermissionsForUser(userId, companyId)`).
- [ ] **Bước 3: Thay đăng nhập giả trong `EndpointPermissionIT` & cập nhật `infra/bin/smoke.sh`**
  - Sửa `EndpointPermissionIT` (P02-T06): bỏ cơ chế đăng nhập giả, đăng nhập thật qua `POST /api/v1/auth/login` cho 5 vai trò.
  - Sửa `infra/bin/smoke.sh`: bổ sung bước đăng nhập kiểm thử trên `staging` (khi có biến môi trường tài khoản smoke).
  - Kiểm tra log khởi động không còn `Using generated security password`.
- [ ] **Bước 4: Kiểm tra & commit**
  - Chạy `./mvnw verify -DskipITs`.
  - Commit: `feat(identity): PLT-01 đăng nhập, đăng xuất, /me, đổi mật khẩu và xác thực thật cho EndpointPermissionIT`.

---

### P04-T02 · PLT-01 quản lý tài khoản, phiên thiết bị và hoàn thiện `AuditLogWriter`
Nhánh: `feat/PLT-01-user-management`

- [ ] **Bước 1: Migration Đ-34 (`GRANT DELETE` trên `identity.user_branches`) & `ErrorCode.LAST_USER_MANAGER`**
  - Tạo `backend/src/main/resources/db/migration/V202612041000__identity_grant_delete_user_branches.sql`:
    - `grant delete on identity.user_branches to tms_app;`
  - Thêm `ErrorCode.LAST_USER_MANAGER(422)` trong `shared`.
  - Thêm `AuditActions` trong `shared` với `PERSONAL_DATA_VIEWED`, `PERSONAL_DATA_EXPORTED` (chốt tên theo tab 7 dòng 96).
  - Thêm `RequestMetadata` (ThreadLocal/filter nhỏ trong `shared.web`) lưu `clientIp` và `userAgent` để `AuditLogWriter` điền `audit_log.ip` và `audit_log.user_agent` (chỉ điền khi có HTTP request, null với việc nền).
- [ ] **Bước 2: Viết kiểm thử trước (TDD)**
  - `ManageUsersUseCaseTest`:
    - Tạo tài khoản: chuẩn hoá SĐT `+84…`, kiểm `PasswordPolicy`, đặt `must_change_password = true`, trùng SĐT → 409 `DUPLICATE`, ghi `AuditRecord` (không ghi SĐT đầy đủ vào log).
    - Sửa tài khoản: kiểm `version` → 409 `VERSION_CONFLICT`; khoá tài khoản `DISABLED` đồng thời thu hồi mọi phiên; chặn khoá quản trị viên giữ `user.manage` cuối cùng → 422 `LAST_USER_MANAGER` (Đ-34).
    - Đặt lại mật khẩu (`POST /users/{id}/reset-password`): kiểm `PasswordPolicy`, đặt `must_change_password = true`, thu hồi phiên cũ, ghi `AuditRecord`.
    - Xem danh sách phiên (`GET /users/{id}/sessions`), thu hồi từng phiên (`POST /users/{id}/sessions/{sessionId}/revoke`) và thu hồi tất cả (`POST /users/{id}/revoke-sessions`): xoá trong `shared.spring_session` + đặt `revoked_at`, `revoked_by` trong `identity.user_sessions`.
  - `AuditLogRequestMetadataTest`: `AuditLogWriter` ghi đúng `ip` và `user_agent` khi có request.
- [ ] **Bước 3: Cài use cases & `UserController`**
  - Use cases (`@RequiresPermission(Permission.USER_MANAGE)`): `ListUsersUseCase`, `GetUserUseCase`, `CreateUserUseCase`, `UpdateUserUseCase`, `ResetUserPasswordUseCase`, `ListUserSessionsUseCase`, `RevokeUserSessionsUseCase`, `RevokeSingleSessionUseCase`.
  - `UserController`: `GET/POST /api/v1/users`, `GET/PUT /api/v1/users/{id}`, `POST /api/v1/users/{id}/reset-password`, `GET /api/v1/users/{id}/sessions`, `POST /api/v1/users/{id}/sessions/{sessionId}/revoke`, `POST /api/v1/users/{id}/revoke-sessions`.
  - Cập nhật tài liệu Đ-34 ngay trong PR này: `docs/03-co-so-du-lieu.md`, `docs/04-api-su-kien.md`, `docs/07-bao-mat.md`, `docs/dinh-chinh-dac-ta.md`.
- [ ] **Bước 4: Kiểm tra & commit**
  - Chạy `./mvnw verify -DskipITs`.
  - Commit: `feat(identity): PLT-01 quản lý tài khoản, thu hồi phiên và ghi IP/User-Agent vào audit_log (Đ-34)`.

---

### P04-T03 · PLT-02 vai trò, quyền qua API và `AccessScope` chi nhánh
Nhánh: `feat/PLT-02-roles-branches-api`

- [ ] **Bước 1: Viết kiểm thử trước (TDD)**
  - `LastUserManagerGuardTest`:
    - `ChangeRolePermissionsUseCase`: bỏ `user.manage` khỏi vai trò cuối cùng đang có người dùng `ACTIVE` giữ → 422 `LAST_USER_MANAGER` (Đ-34); nếu còn người dùng `ACTIVE` khác có `user.manage` thì cho phép.
    - `AssignUserRolesUseCase`: gỡ vai trò giữ `user.manage` khỏi người dùng `ACTIVE` cuối cùng → 422 `LAST_USER_MANAGER`.
    - Không lưu trữ được vai trò có `is_system = true` → 422.
    - Mã quyền không tồn tại → 422 `UNKNOWN_PERMISSION`.
  - `AccessScopeBranchTest`:
    - Người dùng không có dòng trong `identity.user_branches` → `AccessScope.branchIds() == null` (thấy mọi chi nhánh, Đ-13).
    - Có dòng trong `identity.user_branches` → `AccessScope.branchIds()` chứa đúng tập chi nhánh; kiểm tra helper điều kiện SQL.
  - `RolePermissionLiveEffectIT`: đổi quyền qua `PUT /roles/{id}/permissions`, gọi lại API ngay ở request kế tiếp (không đăng nhập lại) thấy hiệu lực tức thì.
- [ ] **Bước 2: Mở rộng `AccessScope` & bảo vệ `LAST_USER_MANAGER`**
  - Cập nhật `vn.anlogistics.tms.shared.AccessScope`: thêm `@Nullable Set<UUID> branchIds` (null = thấy mọi chi nhánh; rỗng không hợp lệ khi hạn chế chi nhánh). Cập nhật các chỗ gọi hiện có (`SearchAuditLogUseCase`).
  - Cập nhật `ChangeRolePermissionsUseCase` và `AssignUserRolesUseCase`: kiểm điều kiện `LAST_USER_MANAGER` dưới `rules.lockVersion()`.
  - Tích hợp gán vai trò và chi nhánh trong `PUT /api/v1/users/{id}` (gọi `AssignUserRolesUseCase` cùng giao dịch hoặc cập nhật `identity.user_branches` an toàn).
- [ ] **Bước 3: Cài `RoleController` & use cases đọc/tạo/lưu trữ vai trò**
  - `ListRolesUseCase`, `GetRolePermissionsUseCase`, `CreateRoleUseCase` / `ArchiveRoleUseCase` (chặn `is_system = true`) — tất cả `@RequiresPermission(Permission.USER_MANAGE)`.
  - `RoleController`: `GET /api/v1/roles`, `GET/PUT /api/v1/roles/{id}/permissions`.
- [ ] **Bước 4: Kiểm tra & commit**
  - Chạy `./mvnw verify -DskipITs`.
  - Commit: `feat(identity): PLT-02 API vai trò, quyền, AccessScope chi nhánh và bảo vệ LAST_USER_MANAGER (Đ-34)`.

---

### P04-T04 · PLT-05 cài đặt (22 khoá) và danh mục lý do (11 nhóm)
Nhánh: `feat/PLT-05-settings-reason-codes`

- [ ] **Bước 1: Migration bảng & dữ liệu khởi tạo Đ-12**
  - Tạo `backend/src/main/resources/db/migration/V202612041100__settings_create_tables.sql`:
    - `settings.settings` và `settings.reason_codes` đúng DDL Đ-13 (`group_code` CHECK đủ 11 nhóm: `ORDER_EDIT`, `CANCEL`, `RESCHEDULE`, `FAILED`, `REJECT`, `ISSUE`, `SKIP`, `INCIDENT`, `BACKFILL`, `EDIT`, `REOPEN`).
    - Cấp `SELECT, INSERT, UPDATE` cho `tms_app`.
  - Tạo `backend/src/main/resources/db/migration/R__zz_settings_defaults.sql` (chỉ thêm khi chưa có — `insert … on conflict do nothing`):
    - Đủ **22 khoá cài đặt** theo bảng Đ-12 với giá trị mặc định JSONB đúng kiểu.
    - Đủ **11 nhóm lý do** và toàn bộ mã mặc định theo bảng Đ-12 kèm nhãn tiếng Việt rõ ràng ở cột `label` và `sort_order`.
- [ ] **Bước 2: Viết kiểm thử trước (TDD)**
  - `SettingRegistryTest`:
    - Kiểm đúng 22 khoá khớp Đ-12; mỗi khoá kiểm giới hạn kiểu/min/max/enum (ví dụ `geofence.default_radius_m` âm → 422; `settlement.default_period_type` ngoài danh sách → 422; `driver.min_app_version` sai semver → 422).
  - `SettingsCacheIT`:
    - `SettingsApi.get(SettingKey<T>)` đọc từ cache `settings` (`CacheKeys.company(companyId, key)`), không cache `null`.
    - `PUT /settings` cập nhật DB, ghi `AuditRecord`, xoá cache sau commit → lần đọc tiếp theo trả giá trị mới.
    - Dừng Redis → vẫn đọc được từ PostgreSQL nhờ `LoggingCacheErrorHandler`.
  - `ReasonCodesIT`:
    - `R__zz_settings_defaults.sql` chạy lại 2 lần không nhân đôi và không ghi đè sửa đổi của quản trị.
    - `POST/PUT /reason-codes` kiểm nhóm hợp lệ, `version` → 409, làm mới cache `reason-codes`.
- [ ] **Bước 3: Cài `SettingKey<T>`, `SettingsApi`, use cases & controllers**
  - Công khai `SettingKey<T>` (sealed/typed definitions cho 22 khoá) và `SettingsApi.get(UUID companyId, SettingKey<T> key)` (và overload lấy công ty hiện tại nếu cần) trong `vn.anlogistics.tms.settings`.
  - Use cases:
    - `ListSettingsUseCase`, `ListReasonCodesUseCase` (`@AuthenticatedOnly`).
    - `UpdateSettingsUseCase`, `CreateReasonCodeUseCase`, `UpdateReasonCodeUseCase` (`@RequiresPermission(Permission.SETTINGS_MANAGE)`).
  - Controllers: `GET/PUT /api/v1/settings` (trả kèm metadata kiểu, giới hạn, mặc định để giao diện sinh biểu mẫu), `GET/POST/PUT /api/v1/reason-codes`.
  - Cập nhật `infra/bin/smoke.sh`: cảnh báo khi `sos.hotline` trống (Đ-19).
- [ ] **Bước 4: Kiểm tra & commit**
  - Chạy `./mvnw verify -DskipITs`.
  - Commit: `feat(settings): PLT-05 22 khoá cài đặt, 11 nhóm lý do và cache Redis`.

---

### P04-T05 · PLT-06 đồng ý xử lý dữ liệu vị trí (BR-28)
Nhánh: `feat/PLT-06-location-consent`

- [ ] **Bước 1: Migration `identity.consents` & sự kiện `shared.events.identity`**
  - Tạo `backend/src/main/resources/db/migration/V202612041200__identity_create_consents.sql`:
    - Bảng `identity.consents` và chỉ mục duy nhất `uq_consents_active on identity.consents (user_id) where withdrawn_at is null` đúng Đ-05 + chỉ mục `(company_id, user_id, granted_at desc)`.
    - Cấp `SELECT, INSERT, UPDATE` cho `tms_app`.
  - Tạo hai record trong `vn.anlogistics.tms.shared.events.identity` (triển khai `CarriedStateEvent`, `schemaVersion = 1`):
    - `ConsentGranted(UUID eventId, Instant occurredAt, UUID companyId, int schemaVersion, UUID userId, String policyVersion, Instant grantedAt)`
    - `ConsentWithdrawn(UUID eventId, Instant occurredAt, UUID companyId, int schemaVersion, UUID userId, String policyVersion, Instant withdrawnAt)`
- [ ] **Bước 2: Viết kiểm thử trước (TDD)**
  - `LocationConsentTest` (mang mã `BR28` trong tên):
    - `BR28_grantStoresConsentAndPublishesEvent`: đồng ý với phiên bản hiện hành → lưu `device_id`, `ip`, phát `ConsentGranted`, ghi `AuditRecord`.
    - `BR28_withdrawPublishesEvent`: rút đồng ý → đặt `withdrawn_at = clock.instant()`, phát `ConsentWithdrawn`, có hiệu lực ngay.
    - `BR28_newPolicyVersionRequiresConsentAgain`: khi phiên bản chính sách hiện hành tăng (`1.0` → `2.0`), đồng ý bản cũ được coi là chưa đồng ý cho đến khi tài xế đồng ý bản mới (tự đóng bản cũ trong cùng giao dịch nếu cần để thoả `uq_consents_active`).
- [ ] **Bước 3: Cài `RecordDriverConsentUseCase`, `IdentityApi` & `DriverConsentController`**
  - `RecordDriverConsentUseCase` (`@RequiresPermission(Permission.DRIVER_SELF)`): nhận `GRANT` / `WITHDRAW`, `policyVersion`, `deviceId`, đọc `ip` từ request.
  - `DriverConsentController`: `POST /api/v1/driver/consents` (kèm `GET /api/v1/driver/consents/current` hoặc trạng thái đồng ý qua `IdentityApi` cho `/driver/bootstrap` ở P07).
  - Công khai phương thức kiểm tra trạng thái đồng ý trong `IdentityApi` (nếu cần cho `identity`/`bootstrap`; lưu ý `execution` và `tracking` nhận qua sự kiện `ConsentGranted`/`ConsentWithdrawn` theo Đ-24).
- [ ] **Bước 4: Kiểm tra & commit**
  - Chạy `./mvnw verify -DskipITs`.
  - Commit: `feat(identity): PLT-06 đồng ý xử lý dữ liệu vị trí và sự kiện BR-28`.

---

### P04-T06 · Kiểm thử quyền, OpenAPI và đóng phase P04
Nhánh: `chore/P04-permissions-openapi-close`

- [ ] **Bước 1: Đủ mọi endpoint mới trong `EndpointPermissionIT` (5 vai trò)**
  - Rà soát mọi endpoint của P04 (`/auth/login`, `/auth/logout`, `/me`, `/me/password`, `/users`, `/users/{id}`, `/users/{id}/reset-password`, `/users/{id}/sessions`, `/users/{id}/sessions/{sessionId}/revoke`, `/users/{id}/revoke-sessions`, `/roles`, `/roles/{id}/permissions`, `/settings`, `/reason-codes`, `/driver/consents`).
  - Xác nhận mỗi endpoint có `x-permission` trong `api/openapi.yaml` và đủ ca 2xx / 401 / 403 trên 5 vai trò.
- [ ] **Bước 2: Cập nhật `api/openapi.yaml` và đối chiếu `docs/04-api-su-kien.md`**
  - Xuất lại `api/openapi.yaml` (qua `OpenApiExportIT` trên CI hoặc chạy cục bộ nếu có DB) và kiểm `pnpm verify` ở `frontend/`.
  - Đảm bảo `docs/04-api-su-kien.md` khớp mọi endpoint và trường mới (nếu có `/users/{id}/sessions` thì ghi rõ vào tab 4).
- [ ] **Bước 3: Kiểm tra tiêu chí ra phase & cập nhật trạng thái**
  - Đánh dấu tiêu chí ra phase ở `docs/plan/P04-identity-settings.md` và cập nhật `docs/plan/README.md` sang `XONG (yyyy-mm-dd)`.
  - Chạy `spec-reviewer` và `tms-done-check` trước commit.
  - Commit: `chore(P04): hoàn thiện kiểm thử quyền, OpenAPI và đóng phase P04`.
