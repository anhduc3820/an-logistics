# ADR-21: Casbin lưu chính sách bằng JDBC adapter, đồng bộ giữa các máy chủ qua watcher Redis

- **Ngày:** 2026-11-26
- **Trạng thái:** Thay thế một phần bởi ADR-25 (mục "Adapter"); phần còn lại đã chốt
- **Thay thế:** một phần **ADR-18** (nơi lưu chính sách và cách nạp lại)
- **Liên quan:** ADR-18, ADR-20, ADR-23 (`SYSTEM` không có dòng trong `casbin_rule`) · Đ-11, Đ-23, Đ-25 · tab 3, tab 7

## Bối cảnh

ADR-18 chọn jCasbin với adapter **chỉ đọc** từ `identity.role_permissions`, `user_roles`, và watcher `LISTEN/NOTIFY` ở mức C. Chủ dự án muốn:
- dùng **kiểu lưu JDBC** chuẩn của Casbin (bảng `casbin_rule`);
- đồng bộ thay đổi qua **watcher Redis** (ADR-20), để khi chạy nhiều máy chủ thì mọi máy luôn kiểm quyền theo cùng một chính sách.

Ràng buộc phải giữ:
- Thay đổi quyền có nhật ký thao tác và đi cùng giao dịch.
- Không có hai nơi cùng giữ dữ liệu gán quyền.
- Mất tin trên Redis (pub/sub không lưu tin) không được làm một máy chủ kiểm quyền theo chính sách cũ mãi.

## Quyết định

**Nơi lưu:**
- Bảng `identity.casbin_rule` (cấu trúc chuẩn của Casbin: `id, ptype, v0…v5`) do Flyway tạo. Đây là **nguồn dữ liệu duy nhất** cho gán quyền:
  - `p, <role_code>, <company_id>, <permission_code>`
  - `g, <user_id>, <role_code>, <company_id>`
- `identity.roles` chỉ còn giữ thông tin mô tả vai trò; `identity.permissions` giữ danh mục mã quyền.
- **Bỏ** hai bảng `role_permissions` và `user_roles` (Đ-23).

**Adapter:** JDBC adapter của jCasbin, chạy trên `DataSource` bọc bởi `TransactionAwareDataSourceProxy`.
- Ghi chính sách tham gia **cùng giao dịch** với use case và với bản ghi `audit_log`.
- Adapter không được tự tạo bảng, vì vai trò `tms_app` không có quyền DDL.
- Nếu bản adapter dùng ở Đợt 0 không cho tắt tự tạo bảng, hoặc không đặt được schema `identity`, thì tự viết adapter tương đương bằng `JdbcClient` trên đúng bảng này (khoảng 100 dòng).

> Thay bởi ADR-25: adapter của thư viện không ghi được cùng giao dịch (tự giữ kết nối và tự `commit()`), nên đọc và ghi `identity.casbin_rule` bằng adapter tự viết trên `JdbcClient`.

**Ghi chính sách:**
- Chỉ qua use case của `identity` (gán vai trò, sửa tập quyền của vai trò, lưu trữ vai trò), có `@RequiresPermission(Permission.USER_MANAGE)`. Lưu trữ một vai trò thì xoá các dòng `p` và `g` của nó; vai trò hệ thống không lưu trữ được (Đ-23).
- `SYSTEM` không có dòng nào trong `casbin_rule` (Đ-25).
- Use case kiểm vai trò và mã quyền có tồn tại (vì `casbin_rule` không có khoá ngoại), ghi qua adapter, ghi nhật ký, và tăng `identity.authz_policy_version` **trong cùng giao dịch**.
- Use case **không** sửa enforcer trong bộ nhớ khi giao dịch chưa xong. Nhờ vậy bộ nhớ chỉ phản ánh dữ liệu đã commit.

**Sau khi commit** (`TransactionSynchronization.afterCommit`):
- Máy hiện tại gọi `enforcer.loadPolicy()`.
- Watcher phát `PUBLISH tms:{env}:authz:policy-changed {instanceId, version}`.

**Watcher Redis:** lớp `RedisPolicyWatcher` cài interface `Watcher` của jCasbin, dùng `RedisMessageListenerContainer` của Spring Data Redis (Lettuce). Cả ứng dụng chỉ dùng một client Redis. Máy nhận tin có `version` mới hơn bản đang giữ thì `loadPolicy()`.

**Cơ chế bù khi mất tin:**
- Mỗi máy nhớ `version` đã nạp. Việc nền mỗi 60 giây so với `identity.authz_policy_version`; lệch thì nạp lại. Khi Redis hỏng, độ trễ tối đa là 60 giây; bình thường là tức thì.
- Khi kết nối Redis được lập lại thì nạp lại ngay.
- Khoá tài khoản hoặc thu hồi phiên **không** phụ thuộc Casbin: xoá phiên trong Spring Session JDBC có hiệu lực ngay trên mọi máy.

**Enforcer:** `SyncedEnforcer`. `loadPolicy()` giữ khoá ghi, nên một lần kiểm quyền không bao giờ thấy chính sách đang nạp dở.

## Phương án đã xem xét

- **Adapter chỉ đọc từ bảng `identity` (ADR-18):** có khoá ngoại. Nhưng không theo kiểu JDBC chuẩn mà chủ dự án muốn, và phải tự viết toàn bộ phần chuyển đổi.
- **Giữ cả `role_permissions` lẫn `casbin_rule`, đồng bộ hai chiều:** hai nguồn dữ liệu, dễ lệch, kiểm thử phức tạp.
- **Sửa enforcer trong bộ nhớ ngay trong giao dịch (autoSave):** đơn giản. Nhưng giao dịch rollback thì bộ nhớ đã lệch, và các request khác thấy quyền chưa commit.
- **Watcher dựng sẵn của jCasbin dùng client Redis riêng:** ít mã. Nhưng thêm một client Redis thứ hai với cấu hình riêng. Ở Đợt 0 xem lại nếu có bản dùng được với Lettuce.
- **Watcher `LISTEN/NOTIFY`:** không cần Redis. Nhưng chủ dự án đã chọn Redis làm kênh tin chung (ADR-20).

## Hệ quả

- Flyway tạo `identity.casbin_rule` và `identity.authz_policy_version`. Dữ liệu khởi tạo vai trò mặc định (Đ-11) ghi thành các dòng `p` trong `R__`, theo kiểu chỉ thêm khi chưa có.
- `casbin_rule` là bảng của thư viện, giống `shedlock` và `spring_session`: không có `<cột chung>`. `tms_app` được `INSERT, UPDATE, DELETE` trên bảng này.
- Thêm kiểm thử tích hợp hai enforcer cùng Redis:
  - đổi quyền ở máy A, máy B thấy trong 1 giây;
  - dừng Redis, máy B vẫn bắt kịp nhờ so phiên bản trong 60 giây;
  - rollback giao dịch thì không máy nào thấy thay đổi;
  - Redis khởi động lại thì máy B nạp lại ngay.
- Đợt 0 kiểm jdbc-adapter của jCasbin: đặt được schema `identity` không, tắt được tự tạo bảng không. Không được thì tự viết adapter như mục Quyết định.

## Xem lại khi

- Chính sách vượt vài chục nghìn dòng: cân nhắc nạp từng phần, hoặc dùng `WatcherEx` để cập nhật từng dòng.

## Lịch sử

- 2026-11-26: tạo theo yêu cầu của chủ dự án (Casbin kiểu JDBC, chia sẻ watcher qua Redis), trạng thái Đã chốt (Đ-23).
- 2026-11-26: `SYSTEM` không có dòng trong `casbin_rule` (Đ-25, ADR-23).
- 2026-12-01: mục "Adapter" thay bởi ADR-25 sau thử nghiệm P02-T01 (Đ-32).
