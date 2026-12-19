# Báo cáo Kiểm thử Phân quyền theo Toàn bộ 5 Vai trò (RBAC QA Report)

- **Ngày kiểm thử:** 19/12/2026
- **Môi trường:** Admin Web (`http://localhost:5173`) & Driver PWA (`http://localhost:5174/driver/`)
- **Tài liệu đối chiếu:** [07-bao-mat.md](file:///d:/code/an-logistics/docs/07-bao-mat.md) (§ Quyền — ma trận 5 vai trò × 32 quyền) & [seed.sql](file:///d:/code/an-logistics/ops/seed/seed.sql)
- **Các tài khoản đã kiểm thử:**
  1. `ADMIN` (`+84900000001` — `Demo Quản Trị`)
  2. `DISPATCHER` (`+84900000002` — `Demo Điều Phối`)
  3. `ACCOUNTANT` (`+84900000003` — `Demo Kế Toán`)
  4. `DIRECTOR` (`+84900000004` — `Demo Giám Đốc`)
  5. `DRIVER` (`+84900000005` — `Demo Tài Xế 00`)

---

## Tóm tắt kết quả

- **Độ chính xác phân quyền (RBAC):** Toàn bộ **5/5 vai trò** hiển thị đúng menu, đúng nút thao tác đặc quyền, đúng phạm vi dữ liệu (như `audit.read.settlement` của Kế toán vs `audit.read` toàn hệ thống của Giám đốc/Quản trị), và chặn đúng màn hình `403` khi truy cập trái phép qua URL.
- **Điểm vừa fix trên Driver PWA (`DRV-UX-05`, `DRV-BUG-01`, `DRV-UX-01`, `DRV-UX-02`):** Đã kiểm chứng lại hoàn toàn **PASS** (bên Driver không còn đếm điểm `Đã huỷ` khi Admin gỡ đơn khỏi chuyến `Nháp`).
- **Lỗi mới phát hiện:** **Đã sửa & kiểm chứng lại (`BUG-RBAC-01`)** — truy cập `/device-mappings` bằng `DIRECTOR` không còn phát sinh request `403` và không còn lỗi console.

---

## 1. Lỗi phân quyền phát hiện

| ID | Mức độ | Đường dẫn / Vai trò | Mô tả lỗi | Chi tiết & Đề xuất |
| :--- | :--- | :--- | :--- | :--- |
| **BUG-RBAC-01** | **Đã sửa (PASS)** | `/device-mappings` (`DIRECTOR` `+84900000004`) | **Vẫn phát sinh request `GET /api/v1/tracking/device-mappings` trả về `403 Forbidden` khi không có quyền `fleet.write`** | Đã kiểm chứng lại sau hard reload: khi `DIRECTOR` truy cập trực tiếp `/device-mappings` (cùng `/users`, `/roles`, `/corrections`), màn hình hiện đúng thông báo `403` và **không còn gọi `GET /api/v1/tracking/device-mappings`** (`0` lỗi 403 API, `0` lỗi console). Khi đăng nhập bằng `ADMIN`, `/device-mappings` vẫn tải `200 OK` bình thường. |

---

## 2. Kết quả kiểm thử chi tiết theo từng Vai trò

### 2.1. `ADMIN` (`+84900000001` — `Demo Quản Trị`)
- **Đặc quyền đã kiểm:** Quản lý tài khoản (`/users`), vai trò & bảng quyền (`/roles`), tham số vận hành (`/settings`), danh mục lý do (`/reason-codes`), toàn bộ nhật ký (`/audit-log`), gắn thiết bị GPS (`/device-mappings`), quản lý danh mục, đội xe, hỗ trợ tạo/sửa đơn & điều phối (`order.write`, `trip.dispatch`).
- **Bị ẩn / chặn đúng ma trận:**
  - `/corrections`: Bị chặn `403` (không có `trip.edit_completed` và `edit.approve`).
  - `/dispatch`: Ẩn nút `Nhận việc` / `Đóng việc` (`workitem.handle`) và nút `Nhập bù` (`trip.backfill`).
  - `/settlement` & `/reports`: Ẩn `Chốt kỳ`, `Xuất bảng kê`, `Đề nghị mở lại`, `Duyệt/Từ chối mở lại`, `Xuất Excel` (`report.export`).

### 2.2. `DISPATCHER` (`+84900000002` — `Demo Điều Phối`)
- **Menu & Route bị chặn (`403`):** Ẩn và chặn `403` đúng khi vào `/users`, `/roles`, `/audit-log`, `/device-mappings`.
- **Quyền đọc-only:**
  - `/settings`: Hiện cảnh báo `"Bạn chỉ có quyền xem. Cần quyền quản trị tham số để chỉnh sửa."`, ẩn nút lưu.
  - `/vehicles`: Ẩn `Thêm mới` / `Chỉnh sửa` (`fleet.write`), vẫn cho phép `Đổi trạng thái` (`fleet.status`).
  - `/settlement`, `/paperwork`, `/reports`: Chỉ xem, ẩn toàn bộ nút nghiệp vụ kế toán/xuất báo cáo.
- **Đặc quyền đã kiểm:**
  - `/dispatch`: Hiện đầy đủ `Tạo chuyến`, `Gán xe và tài xế`, `Gửi tài xế`, `Nhận việc`, `Đóng việc` (mở modal thành công), `Trả hàng trên chuyến` / `Giao lại` / `Tự xử lý đơn trả`, và nút **`Nhập bù`** (`BackfillDialog`) trên chuyến `CX-DEMO-0001`.
  - `/corrections`: Chỉ hiện tab `Chuyến đã hoàn thành` (`trip.edit_completed`), mở được `CorrectionDialog` để đề nghị sửa số liệu; ẩn tab `Chờ duyệt`.

### 2.3. `ACCOUNTANT` (`+84900000003` — `Demo Kế Toán`)
- **Menu & Route bị chặn (`403`):** Ẩn và chặn `403` đúng khi vào `/users`, `/roles`, `/device-mappings`.
- **Quyền đọc-only & Ghi đặc thù:**
  - `/contracts`: Hiện nút `Thêm mới` và `Chỉnh sửa` (`contract.write`).
  - `/customers`, `/locations`, `/orders`, `/dispatch`: Chỉ xem, ẩn `Thêm mới` / `Chỉnh sửa` / `Tạo đơn` / `Tạo chuyến` / `Nhận việc` / `Đóng việc`.
  - `/corrections`: Chỉ hiện tab `Chờ duyệt` (`edit.approve`), ẩn tab `Chuyến đã hoàn thành`.
  - `/settlement`: Kỳ đang mở hiện đủ `Chốt kỳ`, `Khách xác nhận`, `Xuất bảng kê`; kỳ đã chốt hiện `Đề nghị mở lại`, `Khách xác nhận`, `Xuất bảng kê`; tab `Đề nghị mở lại` ẩn nút `Duyệt` / `Từ chối`.
  - `/audit-log` (`audit.read.settlement`): Chỉ tải và hiển thị các bản ghi thuộc phân hệ đối soát (`Dòng bảng kê`, `Phiên bản bảng kê`, `Kỳ đối soát`, `Đề nghị mở lại kỳ`).
  - `/reports`: Ẩn nút `Xuất Excel` (`report.export`).

### 2.4. `DIRECTOR` (`+84900000004` — `Demo Giám Đốc`)
- **Menu & Route bị chặn (`403`):** Ẩn và chặn `403` đúng khi vào `/users`, `/roles`, `/corrections`, `/device-mappings` *(ghi nhận `BUG-RBAC-01` ở `/device-mappings`)*.
- **Đặc quyền & Quyền đọc-only:**
  - `/reports`: Hiện nút **`Xuất Excel`** (`report.export`).
  - `/settlement`: Trong drawer kỳ bảng kê chỉ hiện **`Xuất bảng kê`** (`statement.export`), ẩn `Chốt kỳ` / `Khách xác nhận` / `Đề nghị mở lại`. *(Tab `Đề nghị mở lại` hiện có 3 yêu cầu đều đã duyệt nên không có dòng chờ duyệt để hiển thị nút `Duyệt`/`Từ chối`.)*
  - `/audit-log` (`audit.read`): Tải toàn bộ nhật ký hệ thống (25 trang).
  - `/orders`, `/contracts`, `/customers`, `/vehicles`: Chỉ xem, không có nút tạo/sửa.

### 2.5. `DRIVER` (`+84900000005` — `Demo Tài Xế 00`)
- **Trên Driver PWA (`http://localhost:5174/driver/`):**
  - Đã kiểm chứng lại `DRV-UX-05` (`CX-2612-00063` sau khi thêm rồi gỡ `DH-2612-00074` trên Admin): Driver PWA hiển thị `0/2 điểm đã xong` và ẩn hoàn toàn điểm `Đã huỷ`.
  - Thao tác `Từ chối` chuyển về `TripList` kèm thông báo `"Đã từ chối chuyến."`.
- **Khi đăng nhập nhầm vào Admin Web (`http://localhost:5173/`):**
  - Không phát sinh lỗi JS/API; menu trái chỉ hiện `Trang chủ`, `Tham số vận hành`, `Danh mục lý do`, và trang chủ hiển thị lời chào hướng dẫn an toàn.
