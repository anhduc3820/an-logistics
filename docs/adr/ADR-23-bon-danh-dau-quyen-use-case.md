# ADR-23: Bốn đánh dấu quyền cho use case; `SYSTEM` không phải vai trò Casbin

- **Ngày:** 2026-11-26
- **Trạng thái:** Đã chốt (theo Đ-25)
- **Thay thế:** một phần **ADR-18** ("vai trò `SYSTEM`", "hai loại annotation", ArchUnit kiểm một trong hai)
- **Liên quan:** ADR-07, ADR-18, ADR-21 · Đ-11, Đ-20, Đ-25 · tab 4, tab 7, tab 9

## Bối cảnh

- ADR-18 chỉ có hai đánh dấu: `@RequiresPermission` và `@SystemOnly`. Việc nền chạy dưới vai trò `SYSTEM` có tập quyền riêng trong Casbin.
- Danh mục API ở tab 4 có những loại không khớp với hai đánh dấu đó:
  - chỉ cần đăng nhập: `/me`, đổi mật khẩu, thông báo của mình, đọc tham số và danh mục lý do;
  - công khai: `/auth/login`, đường dẫn ảnh `/p/{code}`;
  - chấp nhận một trong hai quyền: `/stream` (`map.view` hoặc `trip.read`).
- Giữ `SYSTEM` là vai trò Casbin thì phải duy trì thêm một tập quyền, và ma trận kiểm thử chính sách phình ra.

## Quyết định

Mọi use case có **đúng một** trong bốn đánh dấu:

| Đánh dấu | Nghĩa | Ví dụ |
| --- | --- | --- |
| `@RequiresPermission(Permission.X)` hoặc `@RequiresPermission(anyOf = {X, Y})` | Casbin kiểm theo mã quyền, không theo tên vai trò | Hầu hết use case; `/stream` dùng `anyOf = {MAP_VIEW, TRIP_READ}` |
| `@AuthenticatedOnly` | Chỉ cần đăng nhập, không gọi Casbin | `/me`, đổi mật khẩu, thông báo của mình, đọc tham số và danh mục lý do |
| `@PublicEndpoint` | Không cần đăng nhập; **bắt buộc** có giới hạn số lần gọi (Bucket4j) | `/auth/login`, `/p/{code}` |
| `@SystemOnly` | Chỉ việc nền và nơi nhận sự kiện (`Actor.system()`); người dùng gọi thì 403 | Tạo việc cần xử lý từ sự kiện, cập nhật dòng bảng kê |

- `SYSTEM` **không phải vai trò Casbin** và không có dòng nào trong `casbin_rule`.
  - Việc nền chỉ được gọi use case `@SystemOnly`.
  - `Actor.system()` gọi use case `@RequiresPermission` thì bị từ chối.
- ArchUnit kiểm mọi use case công khai có đúng một đánh dấu. Use case `@PublicEndpoint` phải có giới hạn gọi, kiểm bằng kiểm thử tích hợp (gọi quá ngưỡng thì 429).
- Quyền của mỗi API được công bố qua trường `x-permission` trong `openapi.yaml`.
- Phạm vi dữ liệu (BR-19, chi nhánh) vẫn là điều kiện SQL qua `AccessScope`, không thuộc đánh dấu nào.

## Phương án đã xem xét

- **Hai đánh dấu như ADR-18, endpoint công khai cấu hình riêng trong Spring Security:** ít annotation. Nhưng use case công khai không có dấu vết trong mã; ArchUnit không phân biệt được "quên đánh dấu" với "cố ý công khai".
- **`SYSTEM` là vai trò Casbin có tập quyền riêng:** dùng chung một cơ chế. Nhưng thêm một tập quyền phải giữ đồng bộ; việc nền có thể vô tình gọi use case của người dùng.
- **Một quyền "đã đăng nhập" giả trong Casbin cho mọi vai trò:** không cần đánh dấu thứ ba. Nhưng làm bẩn ma trận quyền và dễ quên gán cho vai trò mới.

## Hệ quả

- Ma trận kiểm thử chính sách chỉ gồm 5 vai trò × 32 quyền. Mọi endpoint có kiểm thử quyền cho cả 5 vai trò.
- Thêm endpoint công khai phải có giới hạn gọi và kiểm thử 429 đi kèm.
- Câu "tập quyền của `SYSTEM` ghi trong `R__`" ở Đ-20 bỏ đi.

## Xem lại khi

- Có người dùng bên ngoài (cổng khách hàng, giai đoạn 3) cần loại truy cập mới, ví dụ đường dẫn có mã gắn với một khách.

## Lịch sử

- 2026-11-26: tạo, ghi lại quyết định ở Đ-25 vốn chỉ có trong file đính chính.
