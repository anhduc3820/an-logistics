# P04 · Đăng nhập, tài khoản, vai trò, cài đặt, đồng ý

> Đợt 1 · Chức năng: PLT-01, PLT-02, PLT-05, PLT-06 · BR-28 (phần đồng ý) · Cần xong trước: P02 · Nhánh gợi ý: `feat/PLT-01-login`, `feat/PLT-05-settings`…

## Mục tiêu

Người dùng thật đăng nhập được bằng số điện thoại, phiên cookie chạy đúng cho web (8 giờ) và PWA (30 ngày), quản trị quản lý tài khoản, vai trò, tham số và danh mục lý do; tài xế ghi nhận được đồng ý xử lý vị trí.

## Đọc trước (bắt buộc)

- `docs/07-bao-mat.md` § Đăng nhập và phiên, § Quyền, § Dữ liệu cá nhân (đồng ý, `PERSONAL_DATA_VIEWED`)
- `docs/adr/ADR-07-phien-cookie-spring-session-jdbc.md`
- `docs/dinh-chinh-dac-ta.md` Đ-13 (DDL `users`, `user_sessions` với cột `client`, `settings`, `reason_codes`; Bucket4j trên PostgreSQL; hai kiểu `R__`), Đ-12 (nhóm lý do và mã mặc định, bảng khoá cài đặt, ngưỡng bảo mật là biến môi trường), Đ-05 (DDL `identity.consents`)
- `docs/04-api-su-kien.md` § Nền tảng, § Dành cho tài xế (`/driver/consents`), § Sự kiện nghiệp vụ (`ConsentGranted`, `ConsentWithdrawn`)
- `docs/bao-cao-cong-nghe.md` § 4.1 (PLT-01, PLT-02, PLT-05, PLT-06), § 2.7 (cache `settings`, `reason-codes`)
- `docs/02-nghiep-vu.md` BR-28

## Task

### P04-T01 · PLT-01 đăng nhập và phiên

- `POST /auth/login` (`@PublicEndpoint`, JSON): chuẩn hoá số điện thoại về `+84…` bằng libphonenumber, Argon2id (`Argon2PasswordEncoder`), cùng một thông báo cho mọi trường hợp sai.
- Khoá 15 phút sau 5 lần sai (`failed_login_count`, `locked_until`); Bucket4j module PostgreSQL, bảng `shared.rate_limit_buckets`, 20 lần/phút/IP → 429 `RATE_LIMITED`. Ngưỡng đọc từ biến môi trường (Đ-12), không từ bảng cài đặt.
- Spring Session JDBC (bảng trong schema `shared`), cookie `SESSION` `HttpOnly; Secure; SameSite=Lax; Path=/`, đổi mã phiên sau đăng nhập; thời hạn theo `client` (`WEB` 8 giờ, `DRIVER_PWA` 30 ngày, gia hạn khi dùng); `identity.user_sessions` lưu `deviceId`, tên máy, IP, `last_seen_at` (tối đa 5 phút cập nhật một lần).
- CSRF bằng `CookieCsrfTokenRepository` (`XSRF-TOKEN` → header `X-XSRF-TOKEN`).
- `POST /auth/logout`, `GET /me` (`@AuthenticatedOnly`, trả quyền bằng `getImplicitPermissionsForUser`), `POST /me/password` (buộc đổi ở lần đầu khi `must_change_password`).
- Thay cơ chế đăng nhập giả trong `EndpointPermissionIT` (P02-T06) bằng đăng nhập thật.
- Bổ sung `infra/bin/smoke.sh` (P03 mới kiểm health, Đ-33): đăng nhập bằng tài khoản kiểm thử trên `staging`; cảnh báo khi `sos.hotline` trống (sau P04-T04, Đ-19).
- Kiểm log khởi động không còn dòng `Using generated security password` của người dùng mặc định Spring Boot.
- Kiểm thử: khoá sau 5 lần sai; 21 lần/phút cùng IP → 429; thu hồi phiên → 401 `SESSION_REVOKED`; thiếu CSRF → 403; sai mật khẩu và sai số điện thoại trả cùng thông báo.

### P04-T02 · PLT-01 quản lý tài khoản

- `GET, POST, PUT /users`, `POST /users/{id}/reset-password`, `POST /users/{id}/revoke-sessions` (`user.manage`); danh sách phiên theo thiết bị và thu hồi từng phiên (xoá trong Spring Session + đặt `revoked_at`).
- Mật khẩu tối thiểu 8 ký tự, không nằm trong danh sách mật khẩu phổ biến (file danh sách trong resources); mật khẩu quản trị đặt thì `must_change_password = true`.
- Ghi `AuditRecord` mọi thay đổi; không ghi số điện thoại đầy đủ vào log.
- `AuditLogWriter` (P01-T07) để trống `audit_log.ip`, `user_agent`: điền từ yêu cầu khi có đăng nhập thật; chốt tên hành động `PERSONAL_DATA_VIEWED` / `PERSONAL_DATA_EXPORTED` (tab 7 dòng 96, báo cáo công nghệ dòng 407 viết tắt).

### P04-T03 · PLT-02 vai trò và quyền qua API

- `GET /roles`, `GET, PUT /roles/{id}/permissions` (`user.manage`) gọi use case ghi chính sách ở P02-T04; gán vai trò cho người dùng trong `PUT /users`.
- Vai trò `is_system` không lưu trữ được; mã quyền không tồn tại → 422.
- `AccessScope` theo chi nhánh: `identity.user_branches` không có dòng = thấy mọi chi nhánh (Đ-13); cung cấp điều kiện SQL cho các truy vấn danh sách sau này.
- Kiểm thử: đổi quyền có hiệu lực ở lần gọi kế tiếp, không cần đăng nhập lại.

### P04-T04 · PLT-05 cài đặt và danh mục lý do

- Khoá cài đặt khai báo trong mã: `SettingKey<T>` (kiểu, giới hạn, mặc định) cho **đúng** các khoá ở bảng Đ-12; giá trị JSONB trong `settings.settings`; `R__` chỉ thêm khi chưa có.
- `SettingsApi.get(SettingKey<T>)` cho mọi phân hệ, cache Redis tên `settings`, `@CacheEvict` sau commit. Cache `settings` và `reason-codes` đã khai báo TTL trong `CacheConfig.TTL` (P01-T06); khoá dùng `CacheKeys.company(...)`; `@Cacheable(unless = "#result == null")` vì cache không lưu null.
- `settings.reason_codes` + `R__` mã mặc định theo Đ-12 (nhãn tiếng Việt ở cột `label`); cache `reason-codes`.
- Endpoint `GET /settings`, `GET /reason-codes` (`@AuthenticatedOnly`); `PUT /settings`, `POST, PUT /reason-codes` (`settings.manage`); trả kèm thông tin khoá (kiểu, giới hạn) để giao diện sinh biểu mẫu.
- Kiểm thử: giá trị ngoài giới hạn bị từ chối; cache được làm mới sau khi ghi; Redis tắt vẫn đọc được.

### P04-T05 · PLT-06 đồng ý xử lý dữ liệu vị trí

- `identity.consents` theo Đ-05; khoá cài đặt (hoặc hằng có phiên bản) cho phiên bản chính sách hiện hành; chính sách đổi phiên bản thì coi như chưa đồng ý.
- `POST /driver/consents` (`driver.self`): đồng ý hoặc rút đồng ý, lưu `device_id`, `ip`.
- Record `ConsentGranted`, `ConsentWithdrawn` trong `shared.events.identity`, có `schemaVersion`, mang `userId`, `policyVersion`, thời điểm (đủ cho `execution` và `tracking` dựng bảng tra cứu, Đ-24).
- Kiểm thử: `BR28_withdrawPublishesEvent`, `BR28_newPolicyVersionRequiresConsentAgain`.

### P04-T06 · Kiểm thử quyền cho mọi endpoint của phase

- Mọi endpoint mới có trong `EndpointPermissionIT` (5 vai trò); `api/openapi.yaml` cập nhật; tab 4 khớp (nếu thêm trường hay endpoint thì sửa tab 4 trong cùng PR).

## Tiêu chí ra phase

- [x] Đăng nhập, khoá, giới hạn gọi, thu hồi phiên, CSRF có kiểm thử xanh (unit tests xanh cục bộ; `AuthFlowIT` và `EndpointPermissionIT` sẵn sàng chạy trên CI có Docker).
- [x] 22 khoá cài đặt và 11 nhóm lý do của Đ-12 có trong dữ liệu khởi tạo (`R__zz_settings_defaults.sql`, `SettingValidatorTest`, `SettingsCacheIT`).
- [x] BR-28 phần đồng ý có ca đúng và ca vi phạm (`LocationConsentTest`: `BR28_grantStoresConsentAndPublishesEvent`, `BR28_withdrawPublishesEvent`, `BR28_newPolicyVersionRequiresConsentAgain`).

## Điểm chặn / câu hỏi

- Nội dung văn bản chính sách xử lý dữ liệu vị trí (tiếng Việt) do khách/tư vấn pháp lý cung cấp; đang dùng bản nháp phiên bản `1.0` trong `LocationConsentPolicy` cho tới khi có bản chính thức.
- ~~(từ P02) `tms_app` chưa có quyền `DELETE` trên `identity.user_branches`~~: đã chốt 2026-12-03 (Đ-34, `V202612041000__identity_grant_delete_user_branches.sql`).
- ~~(từ P02) Tài liệu chưa nói có chặn gỡ người giữ `user.manage` cuối cùng hay không~~: đã chốt 2026-12-03 — chặn và trả `422 LAST_USER_MANAGER` (Đ-34).
