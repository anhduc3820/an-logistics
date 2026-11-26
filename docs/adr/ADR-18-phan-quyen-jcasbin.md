# ADR-18: Phân quyền bằng jCasbin

- **Ngày:** 2026-11-26
- **Trạng thái:** Đã chốt. Thay thế một phần bởi:
  - **ADR-21**: nơi lưu chính sách (JDBC adapter, bảng `casbin_rule`) và cách nạp lại (watcher Redis, so phiên bản 60 giây);
  - **ADR-23**: bốn loại đánh dấu use case; `SYSTEM` không phải vai trò trong Casbin.
- **Thay thế:** tab 7 bản gốc (mục "Quyền", `@PreAuthorize("hasAuthority…")`); câu "Kiểm tra quyền bằng @PreAuthorize…" trong AGENTS.md bản gốc
- **Liên quan:** ADR-07, ADR-20, ADR-21, ADR-23 · Đ-11, Đ-20 · BR-19, BR-22, BR-25 · tab 7, tab 9

Các đoạn đã bị thay được đánh dấu `> Thay bởi …` ngay tại chỗ; đọc ADR thay thế để biết cách làm hiện hành.

## Bối cảnh

Tab 7 chọn `@PreAuthorize("hasAuthority('trip.dispatch')")`. Theo cách này, danh sách quyền của người dùng được nạp vào `Authentication` lúc đăng nhập. Chủ dự án muốn dùng Casbin làm công nghệ phân quyền chính. Ngoài ý muốn đó, cách cũ còn ba điểm yếu:

- Đổi quyền của một vai trò thì các phiên đang mở vẫn mang danh sách quyền cũ cho tới khi đăng nhập lại.
- Không có khái niệm miền (công ty). Khi bật nhiều công ty dùng chung (PTN-01), một người có vai trò khác nhau ở các công ty khác nhau thì phải tự viết thêm.
- Chính sách nằm rải trong chuỗi SpEL ở các annotation, không kiểm thử độc lập được.

Ràng buộc phải giữ:
- Kiểm quyền ở tầng use case.
- Theo mã quyền, không theo tên vai trò.
- Không thêm dịch vụ hạ tầng.
- Mọi thay đổi quyền có nhật ký thao tác.
- Tài xế truy cập chuyến của người khác nhận 404.

## Quyết định

- Spring Security chỉ lo **xác thực** (phiên, cookie, CSRF, khoá đăng nhập).
- **jCasbin** lo **phân quyền chức năng**:
  - Mô hình RBAC có miền: `r = sub, dom, perm`, `g = _, _, _`, miền là `company_id`, `perm` là mã quyền ở tab 7.
  - Dùng `SyncedEnforcer`, toàn bộ chính sách nằm trong bộ nhớ.
  - Adapter **chỉ đọc** từ các bảng `identity.roles`, `role_permissions`, `user_roles`. Không dùng bảng `casbin_rule`.
  - Nạp lại khi có sự kiện `AuthorizationPolicyChanged`. Ở mức C, thêm watcher dùng `LISTEN/NOTIFY` của PostgreSQL.

  > Thay bởi ADR-21: chính sách lưu ở `identity.casbin_rule` qua JDBC adapter, không còn `role_permissions`, `user_roles`; nạp lại sau commit, phát qua watcher Redis, kèm so `authz_policy_version` mỗi 60 giây.
- **Điểm kiểm tra:**
  - Annotation `@RequiresPermission(Permission.X)` đặt trên use case.
  - Một `AuthorizationManager<MethodInvocation>` của method security gọi `PermissionChecker` (interface trong `shared`, cài bằng Casbin trong `identity`).
  - Việc nền chạy dưới vai trò `SYSTEM`; use case chỉ dành cho việc nền đánh dấu `@SystemOnly`.
  - ArchUnit bắt buộc mọi use case công khai phải có một trong hai annotation.

  > Thay bởi ADR-23: bốn đánh dấu (`@RequiresPermission` có `anyOf`, `@AuthenticatedOnly`, `@PublicEndpoint`, `@SystemOnly`); việc nền chạy dưới `Actor.system()`, không phải vai trò Casbin.
- **Phạm vi dữ liệu** (BR-19, giới hạn chi nhánh) **không** dùng Casbin; vẫn là điều kiện trong SQL qua `AccessScope`. Quy tắc về người làm (BR-22, BR-25) vẫn nằm trong domain.
- Không viết chính sách theo đường dẫn HTTP. Quyền của mỗi API được công bố qua trường `x-permission` trong `openapi.yaml`.
- Không dùng `casbin-spring-boot-starter`; tự cấu hình để chắc chắn tương thích Spring Boot 4.

## Phương án đã xem xét

- **`@PreAuthorize` + `hasAuthority` (đặc tả cũ):** đơn giản, có sẵn. Nhưng quyền nằm cứng trong phiên, không có miền, chính sách không kiểm thử độc lập được.
- **Casbin theo đường dẫn HTTP (`keyMatch2`):** thấy ngay API nào cần quyền gì. Nhưng không bảo vệ use case gọi từ việc nền, và vỡ khi đổi đường dẫn.
- **OPA, OpenFGA, Cerbos:** mạnh, nhưng thêm một dịch vụ phải chạy và vận hành; quá sức với vài trăm dòng chính sách.
- **Bảng `casbin_rule` qua JDBC adapter có sẵn:** ít mã. Nhưng hai nơi cùng giữ dữ liệu vai trò, và việc đổi quyền không đi qua use case có nhật ký.

  > Về sau ADR-21 chọn đúng phương án này, sau khi bỏ hẳn hai bảng `role_permissions`, `user_roles` (chỉ còn một nơi giữ dữ liệu) và bắt mọi thay đổi đi qua use case của `identity`, cùng giao dịch với nhật ký.

## Hệ quả

- Thêm thư viện `jcasbin` (ghi lý do trong PR ở Đợt 0); không thêm hạ tầng.
- Đợt 0 phải dựng `CasbinPolicyAdapter`, `PermissionChecker`, `@RequiresPermission`, quy tắc ArchUnit và bộ kiểm thử chính sách **trước** use case đầu tiên. *(Theo ADR-21 và ADR-23: JDBC adapter, `RedisPolicyWatcher`, bốn đánh dấu.)*
- Đổi quyền có hiệu lực ngay ở lần gọi kế tiếp, không cần đăng nhập lại.
- Sẵn sàng cho PTN-01: chỉ cần thêm chính sách theo từng `company_id`.

## Xem lại khi

- Cần phân quyền theo thuộc tính cho người dùng bên ngoài (cổng khách hàng, giai đoạn 3): mở rộng mô hình sang ABAC.
- Chính sách vượt vài chục nghìn dòng: xem lại cách nạp toàn bộ vào bộ nhớ.

## Lịch sử

- 2026-11-26: tạo theo yêu cầu của chủ dự án (Casbin là công nghệ phân quyền chính), trạng thái Đã chốt (Đ-20).
- 2026-11-26: nơi lưu và cách nạp lại chính sách thay bởi ADR-21 (Đ-23).
- 2026-11-26: đánh dấu use case và vai trò `SYSTEM` thay bởi ADR-23 (Đ-25).
