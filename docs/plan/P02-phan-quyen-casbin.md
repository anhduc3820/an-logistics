# P02 · Phân quyền jCasbin, bốn đánh dấu, kiểm thử ma trận quyền

> Đợt 0 · Chức năng: PLT-04 (tra cứu nhật ký) · Cần xong trước: P01 · Nhánh gợi ý: `feat/PLT-02-casbin-*`

## Mục tiêu

Phân quyền chạy và được kiểm thử đầy đủ **trước use case nghiệp vụ đầu tiên** (tab 10, Đợt 0). Từ đây mọi use case mới bắt buộc có một đánh dấu quyền, và mọi endpoint mới tự rơi vào kiểm thử quyền.

## Đọc trước (bắt buộc)

- `docs/adr/ADR-18-phan-quyen-jcasbin.md`, `ADR-21-casbin-jdbc-va-watcher-redis.md`, `ADR-23-bon-danh-dau-quyen-use-case.md`, `ADR-25-casbin-adapter-tu-viet-jdbcclient.md`
- `docs/bao-cao-cong-nghe.md` § 3.1–3.5 (mô hình `model.conf`, luồng ghi chính sách, `PermissionChecker`, `AuthorizationManager`, ba loại kiểm thử)
- `docs/07-bao-mat.md` § Quyền (ma trận 5 vai trò × 32 quyền, "hỗ trợ", phạm vi `audit.read.settlement`, kiểm tra theo dữ liệu)
- `docs/dinh-chinh-dac-ta.md` Đ-11 (vai trò mặc định), Đ-13 (DDL `identity.users`, `roles`, `permissions`, `user_branches`, `user_sessions`), Đ-20, Đ-23 (DDL `casbin_rule`, `authz_policy_version`), Đ-25, Đ-32
- `docs/03-co-so-du-lieu.md` § Migration (hai kiểu `R__`: ghi đè và chỉ thêm khi chưa có)
- `docs/04-api-su-kien.md` § Quy ước API (dòng Xác thực, `x-permission`), § Nền tảng (`/audit-log`)

## Task

### P02-T01 · Thử JDBC adapter và watcher (việc "Kiểm ở Đợt 0")

- Theo báo cáo công nghệ § 3.3: kiểm bản `jdbc-adapter` của jCasbin có trỏ được bảng `identity.casbin_rule`, có tắt được tự tạo bảng không, có chạy trên `TransactionAwareDataSourceProxy` (ghi cùng giao dịch) không. Không được thì viết adapter tương đương bằng `JdbcClient`.
- Kiểm có watcher Redis dựng sẵn dùng được với Lettuce không; không thì viết `RedisPolicyWatcher` (~50 dòng).
- Ghi kết quả vào PR và báo chủ dự án; nếu phải đổi cách làm so với ADR-21 thì viết ADR mới, không sửa ADR-21.
- **Kết quả (2026-12-01, chủ dự án duyệt):** adapter thư viện tự `commit()` → ADR-25, adapter tự viết trên `JdbcClient`; watcher tự viết `RedisPolicyWatcher`. Chi tiết ở `chi-tiet/P02-phan-quyen-casbin.md`.

### P02-T02 · Bảng `identity` cho phân quyền và dữ liệu khởi tạo

- Migration theo Đ-13, Đ-23: `identity.users`, `roles`, `permissions`, `user_branches`, `casbin_rule`, `authz_policy_version` (`user_sessions` làm ở P04-T01).
- `R__identity_permissions.sql` (ghi đè): đúng 32 mã quyền ở tab 7.
- `R__zz_identity_default_roles.sql` (chỉ thêm khi chưa có; tiền tố `zz_` để chạy sau seed công ty, Đ-32): 5 vai trò `ADMIN`, `DISPATCHER`, `ACCOUNTANT`, `DIRECTOR`, `DRIVER` (`is_system = true`) và các dòng `p, <role>, <company_id>, <permission>` theo ma trận tab 7 / Đ-11, gồm cả các ô "hỗ trợ" của Quản trị.
- Kiểm thử: chạy `R__` hai lần không nhân đôi; quản trị đã bỏ một quyền thì chạy lại không thêm lại.

### P02-T03 · Bốn đánh dấu và điểm kiểm tra

- Trong `shared/security`: enum `Permission` (32 mã dạng chuỗi), `@RequiresPermission(value, anyOf)`, `@AuthenticatedOnly`, `@PublicEndpoint`, `@SystemOnly` (đặt trên **phương thức** use case, theo báo cáo công nghệ § 3.4), interface `PermissionChecker`.
- `identity` cài `PermissionChecker` bằng `SyncedEnforcer` với `authz/model.conf` (copy đúng § 3.2), miền là `company_id`.
- `AuthorizationManager<MethodInvocation>` đăng ký vào method security: đọc đánh dấu, lấy `Actor`, gọi `PermissionChecker`; từ chối → `AccessDeniedException` → 403 `FORBIDDEN`. `Actor.system()` chỉ qua được `@SystemOnly`; người dùng không gọi được `@SystemOnly`.
- ArchUnit: mọi phương thức public của lớp trong `..application..` có `@Transactional` hoặc tên lớp kết thúc `UseCase` mang **đúng một** trong bốn đánh dấu (quy ước nhận biết use case đã chọn khác và ghi vào CLAUDE.md, Đ-32: loại trừ giao dịch `MANDATORY` và dịch vụ kỹ thuật của `shared`).
- Việc nền đã có từ P01 (`shared/application/EventRepublisher`, dời từ P01-T05) nhận `@SystemOnly` và chạy dưới `Actor.system()`; luật ArchUnit phủ cả phương thức `@Scheduled` và listener `@ApplicationModuleListener`, không chỉ use case gọi từ controller.
- Kiểm thử: `PermissionEnumMatchesTableIT` (enum khớp `identity.permissions`); mỗi loại đánh dấu một ca được, một ca bị chặn.

### P02-T04 · Đường ghi chính sách và đồng bộ nhiều máy chủ

- Hai use case `identity` (`@RequiresPermission(USER_MANAGE)`): đổi tập quyền của vai trò, gán vai trò cho người dùng. Trong một giao dịch: kiểm vai trò và mã quyền tồn tại, ghi qua `CasbinRuleStore` (ADR-25), tăng `authz_policy_version`, ghi `AuditRecord`.
- Không sửa enforcer trong bộ nhớ trước commit. Sau commit (`TransactionSynchronization.afterCommit`): `loadPolicy()` rồi phát `tms:{env}:authz:policy-changed` (kèm phiên bản). Máy nhận tin có phiên bản mới hơn thì nạp lại.
- Việc nền 60 giây so `authz_policy_version`, lệch thì nạp lại; nạp lại ngay khi kết nối Redis được lập lại.
- Endpoint `/roles`, `/roles/{id}/permissions` để P04-T03 (cần đăng nhập thật).

### P02-T05 · Kiểm thử chính sách và bốn ca nhiều máy chủ

- `PermissionMatrixTest` (không cần HTTP): nạp dữ liệu khởi tạo vào `Enforcer`, so toàn bộ 5 × 32 với `src/test/resources/authz/permission-matrix.yaml`. File YAML chép tay từ bảng tab 7 (không sinh từ migration, để hai nguồn kiểm chéo nhau).
- `CasbinMultiInstanceIT` (PostGIS + Redis, hai `SyncedEnforcer` mô phỏng hai máy), đủ bốn ca ở báo cáo công nghệ § 3.5 mục 3: đổi ở A → B thấy trong 1 giây; dừng Redis rồi đổi → B bắt kịp trong 60 giây (dùng `Clock`/chu kỳ rút ngắn trong test); use case rollback → không máy nào thấy; Redis khởi động lại → B nạp ngay.

### P02-T06 · Khung kiểm thử quyền endpoint và `GET /audit-log`

- springdoc `OperationCustomizer` thêm `x-permission` cho mỗi API từ đánh dấu của use case mà controller gọi (cách lấy: annotation phụ trên controller method trỏ tới use case, hoặc bảng đăng ký; chọn cách đơn giản nhất và ghi vào CLAUDE.md).
- `EndpointPermissionIT`: đọc `/v3/api-docs` của ứng dụng đang chạy (cùng nội dung ghi ra `api/openapi.yaml`, Đ-32), với mỗi endpoint × 5 vai trò gọi bằng REST Assured và kiểm 2xx / 403 / 404 theo `x-permission` và ma trận. Endpoint mới tự vào bảng; endpoint thiếu `x-permission` làm build lỗi. Tạm dùng cơ chế đăng nhập giả trong test cho tới P04-T01.
- `GET /audit-log` (PLT-04): `@RequiresPermission(anyOf = {AUDIT_READ, AUDIT_READ_SETTLEMENT})`; chỉ có `audit.read.settlement` thì `AccessScope` lọc theo danh sách `entity_type` ở tab 7. Lọc theo đối tượng, người, thời gian; phân trang `{items,page,size,total}`.

## Tiêu chí ra phase

- [x] Ma trận 5 × 32 xanh; bốn ca ADR-21 xanh.
- [x] Use case không có đánh dấu (hoặc có hai) làm build lỗi.
- [x] `EndpointPermissionIT` chạy trên `/audit-log`.
- [x] Không có bảng `role_permissions`, `user_roles`; không có `@PreAuthorize`.

Kiểm ngày 2026-12-02 trên CI của PR #24 (commit `3fa99f8`): `PermissionMatrixTest` 162/162, `CasbinMultiInstanceIT` 4/4, `IdentitySeedIT` 11/11, `UseCaseRulesTest` 22/22, `ArchitectureRulesTest` 19/19, `EndpointPermissionIT` 6/6.

## Điểm chặn / câu hỏi

- ~~Kết quả P02-T01 cần chủ dự án duyệt nếu phải tự viết adapter~~: đã duyệt 2026-12-01 (ADR-25).
