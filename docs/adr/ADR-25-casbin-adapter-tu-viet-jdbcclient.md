# ADR-25: Đọc, ghi `identity.casbin_rule` bằng adapter tự viết trên `JdbcClient`, không dùng `jdbc-adapter` của jCasbin

- **Ngày:** 2026-12-01
- **Trạng thái:** Đã chốt
- **Thay thế:** một phần **ADR-21** (mục "Adapter": dùng JDBC adapter của jCasbin trên `TransactionAwareDataSourceProxy`)
- **Liên quan:** ADR-18, ADR-21 · Đ-23, Đ-32 · BR-30 · tab 7

## Bối cảnh

ADR-21 chọn JDBC adapter của jCasbin để ghi chính sách **cùng giao dịch** với use case và nhật ký thao tác, và chỉ cho tự viết adapter khi thư viện không tắt được tự tạo bảng hoặc không đặt được schema `identity`. Thử `org.casbin:jdbc-adapter` 2.13.0 ở P02-T01:

- Đặt được tên bảng `identity.casbin_rule` (tham số `tableName`) và tắt được tự tạo bảng (`autoCreateTable = false`).
- **Không** ghi cùng giao dịch được:
  - lấy một `Connection` trong constructor và giữ suốt đời;
  - `addPolicies`, `removePolicies`, `savePolicy`, `updatePolicy` tự gọi `setAutoCommit(false)`, `commit()`, `setAutoCommit(true)`;
  - chạy thử với kết nối JDBC giả, `TransactionAwareDataSourceProxy` và `DataSourceTransactionManager` thật: adapter tạo lúc khởi động thì ghi và commit trên kết nối khác, use case rollback mà dòng chính sách vẫn còn (bật `reobtainTransactionalConnections` cũng vậy); adapter tạo ngay trong giao dịch thì `commit()` của nó commit luôn giao dịch của use case, gồm cả dòng nhật ký;
  - gặp `SQLException` thì lấy kết nối mới rồi chạy lại, tức là ghi ra ngoài giao dịch.
- POM của adapter kéo theo `ojdbc6` (Oracle) và `mssql-jdbc` ở phạm vi `compile`.

Ràng buộc phải giữ nguyên từ ADR-21: một nguồn dữ liệu là `identity.casbin_rule`; ghi cùng giao dịch với nhật ký; bộ nhớ chỉ chứa dữ liệu đã commit.

## Quyết định

- **Không** dùng `org.casbin:jdbc-adapter`; bỏ khỏi `backend/pom.xml`.
- `identity` đọc và ghi `identity.casbin_rule` bằng `JdbcClient` (`CasbinRuleStore`). `JdbcClient` tham gia giao dịch Spring sẵn, nên không cần `TransactionAwareDataSourceProxy`. Thao tác ghi bắt buộc đang trong một giao dịch.
- jCasbin nạp chính sách qua `CasbinPolicyAdapter implements Adapter`. Adapter này chỉ đọc từ bản đã lấy trước, nên lỗi cơ sở dữ liệu khi nạp lại không xoá chính sách đang có trong bộ nhớ. Các hàm ghi của interface `Adapter` ném `UnsupportedOperationException`: ghi chính sách chỉ đi qua use case của `identity`.
- Mọi phần khác của ADR-21 giữ nguyên: cấu trúc bảng, đường ghi, `authz_policy_version`, việc sau commit, `RedisPolicyWatcher`, so phiên bản 60 giây, `SyncedEnforcer`.

## Phương án đã xem xét

- **Dùng thư viện qua `TransactionAwareDataSourceProxy` (ADR-21):** ít mã nhất. Nhưng sai ràng buộc "cùng giao dịch" như trên; một lần rollback để lại quyền đã ghi mà không có nhật ký.
- **Kế thừa adapter của thư viện và vá các hàm ghi:** giữ được phần đọc. Nhưng kết nối giữ riêng và `commit()` nằm rải trong lớp cha, mã vá phụ thuộc chi tiết bên trong và dễ vỡ khi nâng phiên bản; vẫn phải loại hai driver kéo theo.

## Hệ quả

- Thêm khoảng 100 dòng mã trong `identity.infrastructure`; bớt một thư viện và các gói kéo theo.
- Kiểm thử tích hợp phải chứng minh trên PostgreSQL thật: use case rollback hoặc ghi nhật ký lỗi thì `casbin_rule` và `authz_policy_version` không đổi (BR-30, `rollbackLeavesNoTrace`, `BR30_auditFailureRollsBackPolicy`).
- Đổi mô hình Casbin (thêm cột, thêm `ptype`) thì sửa `CasbinRuleStore` cùng lúc.

## Xem lại khi

- `jdbc-adapter` có bản không tự giữ kết nối và không tự `commit()`.
- Cần tính năng của adapter đầy đủ (nạp từng phần, `WatcherEx` cập nhật từng dòng).

## Lịch sử

- 2026-12-01: tạo sau thử nghiệm P02-T01, chủ dự án duyệt, trạng thái Đã chốt (Đ-32).
