# Báo cáo Kiểm thử Chức năng & Trải nghiệm Người dùng — Admin Web (Đợt 2)

- **Ngày kiểm thử:** 19/12/2026
- **Môi trường:** `http://localhost:5173` (Admin Web) kết nối Backend local (`http://localhost:8080`)
- **Tài khoản kiểm thử:** `+84900000001` (`Demo Quản Trị`, vai trò `ADMIN`)
- **Phạm vi:** Toàn bộ các màn hình thuộc phần Admin trong `frontend/apps/admin/src/router.tsx` (26+ tuyến đường và các modal/drawer thao tác).

---

## Tóm tắt kết quả

- **Độ ổn định API & Console:** Toàn bộ các luồng kiểm thử đều trả về `200 OK`, **không có lỗi HTTP 4xx/5xx**, **không có lỗi JS crash**, **không còn lỗi 404 `/favicon.ico`** và **không còn cảnh báo deprecated `antd: List`**.
- **Xác nhận các bản sửa trước (`BUG-01`…`BUG-07` & `UX-01`…`UX-21`):** Tất cả các mục đã sửa ở [admin-qa-report-2026-12-17.md](file:///d:/code/an-logistics/docs/qa/admin-qa-report-2026-12-17.md) đều đã được kiểm chứng hoạt động đúng trên giao diện thực tế.
- **Lỗi mới / còn sót ghi nhận:**
  - **Đã sửa & kiểm chứng lại:** `BUG-R2-02` (lỗi nhấp nháy nút ba chấm `...` & menu Header `Demo Quản Trị`) và `BUG-R2-01` (mã thô `TASK_COMPLETED` trên `/audit-log`) đều đã được bạn sửa và xác nhận **PASS** hoàn toàn sau khi tải lại trang.
  - **2 điểm cải thiện nhỏ còn lại (tùy chọn):** Cảnh báo A11y (`label`/`id`/`autocomplete`) trong Chrome DevTools Issues (`UX-R2-01`) và nhãn `Điều phối (DISPATCHER)` trong dropdown chọn vai trò ở `/users` (`UX-R2-02`).

---

## 1. Lỗi & Vấn đề UX còn sót / mới phát hiện (Cần fix)

| ID | Mức độ | Màn hình / Đường dẫn | Mô tả vấn đề | Cách tái hiện & Đề xuất |
| :--- | :--- | :--- | :--- | :--- |
| **BUG-R2-02** | **Đã sửa (PASS)** | `/users`, `/customers`, `/vehicles`, `/drivers` (nút ba chấm `...` `Thêm thao tác`) & Thanh Header (`Demo Quản Trị`) | **Bấm nút ba chấm `...` (`Dropdown`) gây nhấp nháy màn hình liên tục; menu Header bị đẩy ra ngoài màn hình** | Đã kiểm chứng lại sau khi sửa (hard reload):<br>- Nút ba chấm `...` ở `/users`, `/customers`, `/vehicles`, `/drivers` mở menu đúng vị trí ngay dưới nút (`0` DOM mutation dao động, không nhảy thanh cuộn), bấm các mục bên trong (`Phiên đăng nhập`, `Bên gửi / nhận`, `Giấy tờ`, `Ngày nghỉ`) đều mở modal/drawer ổn định.<br>- Menu `Demo Quản Trị` trên Header hiện đúng tại `(1611, 49)` ngay dưới nút. |
| **BUG-R2-01** | **Đã sửa (PASS)** | Nhật ký thao tác (`/audit-log?page=0`) | **Cột `Hành động` hiển thị mã thô `TASK_COMPLETED`** | Đã kiểm chứng lại: hiển thị đúng **`Hoàn thành việc tại điểm`**. |
| **UX-R2-01** | **Thấp (A11y)** | Nhiều biểu mẫu (`/login`, `/change-password`, các modal) | **Cảnh báo Chrome DevTools Issues về `label` / `id` / `autocomplete`** | Chrome DevTools Issues ghi nhận một số ô nhập liệu thiếu liên kết `htmlFor`/`id` hoặc `autocomplete` trên trường mật khẩu.<br>**Đề xuất:** Bổ sung `htmlFor`/`id` đồng bộ cho các `Form.Item` và `autoComplete` phù hợp. |
| **UX-R2-02** | **Thấp (Micro-UX)** | Quản lý tài khoản (`/users` → Modal `Tạo tài khoản mới`) | **Dropdown `Vai trò` hiển thị kèm mã tiếng Anh** | Dropdown chọn vai trò hiển thị `Điều phối (DISPATCHER)`, trong khi bảng danh sách đã bỏ mã tiếng Anh chỉ hiện `Điều phối`. Cân nhắc giữ nhất quán nếu muốn ẩn hoàn toàn mã kỹ thuật cho người dùng cuối. |

---

## 1B. Lỗi & Vấn đề UX phát hiện khi kiểm thử chuyên sâu Điều phối & Tạo chuyến (`/dispatch`)

*Kiểm thử end-to-end toàn bộ vòng đời chuyến trên `/dispatch` (ngày `19/12/2026`, dùng đơn chờ `DH-2612-00072` và `DH-2612-00073`, sau đó huỷ chuyến test để trả nguyên trạng bảng điều phối).*

| ID | Mức độ | Vị trí | Mô tả vấn đề | Tác động & Đề xuất |
| :--- | :--- | :--- | :--- | :--- |
| **BUG-DSP-01** | **Cao (Chức năng / UX)** | Tạo chuyến (`DispatchBoardPage`) → `Gán xe và tài xế` (`AssignDialog`) | **Tạo chuyến không cần giờ dự kiến thành công (`201`), nhưng bấm `Gán xe và tài xế` bị lỗi `422 TRIP_TIME_REQUIRED`** | **Tái hiện:** Chọn đơn chờ, để trống `Giờ đi dự kiến` và `Giờ về dự kiến`, bấm `Tạo chuyến` → tạo thành công chuyến `Nháp` và mở `TripDrawer`. Bấm `Gán xe và tài xế` → cả `eligible-vehicles` và `eligible-drivers` đều trả về **HTTP 422** (`"Chuyến chưa có giờ dự kiến bắt đầu và kết thúc"`), modal mở ra với khung báo lỗi và dropdown rỗng.<br>**Đề xuất:** Bắt buộc nhập (hoặc đặt giá trị mặc định hợp lệ) cho `Giờ đi dự kiến` / `Giờ về dự kiến` khi tạo chuyến, hoặc khoá nút `Gán xe và tài xế` kèm nhắc nhập giờ trước khi mở modal. |
| **BUG-DSP-02** | **Trung bình (Chức năng / UX)** | `TripDrawer` → `Các điểm dừng` | **Điểm dừng của đơn đã gỡ khỏi chuyến vẫn hiện `Đã huỷ` và vẫn bật nút `Lên`/`Xuống`** | **Tái hiện:** Trên chuyến `Nháp`, thêm đơn thứ 2 rồi lưu, sau đó bỏ đơn thứ 2 khỏi `Đơn hàng trong chuyến` và lưu lại.<br>**Thực tế:** Đơn thứ 2 đã quay về `Đơn chờ xếp chuyến`, nhưng các điểm dừng của nó vẫn hiện trong `Các điểm dừng` với nhãn `Đã huỷ` và nút `Lên`/`Xuống` vẫn bấm được.<br>**Đề xuất:** Ẩn (hoặc tách riêng/vô hiệu hoá nút `Lên`/`Xuống` theo đúng `isFixedStop` hoặc lọc bỏ) các điểm dừng `CANCELLED` khi hiển thị danh sách sắp xếp. |
| **UX-DSP-03** | **Trung bình (UX)** | `TripDrawer` (chuyến `Xe công ty`) | **Không hiển thị xe và tài xế đang được gán bên trong `TripDrawer`** | Sau khi gán xe (`51C-900.01`) và tài xế (`Tài xế giả lập 03`), thẻ chuyến bên ngoài và `Lịch xe trong ngày` cập nhật ngay, nhưng trong `TripDrawer` không hiện thông tin xe/tài xế đang gán (trong khi chuyến `Xe thuê ngoài` lại có hiển thị).<br>**Đề xuất:** Hiển thị rõ biển số xe, rơ-moóc (nếu có) và tên tài xế đang gán ngay trong `TripDrawer`. |
| **UX-DSP-04** | **Thấp (UX)** | `TripDrawer` (chuyến `Nháp`) | **Nút `Gửi tài xế` vẫn bật khi chuyến chưa gán xe và tài xế** | Bấm `Gửi tài xế` trước khi gán xe/tài xế gọi API và trả `422` (`"Chuyến chưa gán xe và tài xế"`).<br>**Đề xuất:** Vô hiệu hoá nút `Gửi tài xế` (kèm tooltip hướng dẫn gán xe & tài xế trước) khi chuyến `OWN` chưa có `vehicleId`/`driverId`. |

*(Ghi chú: Nút `Nhập bù` không hiện trong `TripDrawer` khi đăng nhập bằng tài khoản `ADMIN` là **đúng đặc tả** vì quyền `trip.backfill` chỉ gán cho `DISPATCHER` theo `docs/07-bao-mat.md`.)*

---

## 2. Kết quả kiểm thử chi tiết từng phân hệ (Đều ĐẠT)

| Đợt | Phân hệ & Đường dẫn | Kết quả kiểm tra thực tế |
| :--- | :--- | :--- |
| **Đợt 1** | Đăng nhập (`/login`), Trang chủ (`/`), Đổi mật khẩu (`/change-password`), Quản trị hệ thống (`/users`, `/roles`, `/settings`, `/reason-codes`, `/audit-log`) | - `/login`: Không còn 404 favicon; kiểm tra SĐT hợp lệ phía client (`"abc"` bị chặn ngay).<br>- `/`: Hiển thị đúng 6 thẻ KPI, tiêu đề việc cần xử lý tiếng Việt, dòng `Đang hiển thị 8 / 32 việc cần xử lý mới nhất` và link `Xem toàn bộ (32)`.<br>- `/change-password`: Tách riêng thông báo khi bỏ trống mật khẩu mới (`"Vui lòng nhập mật khẩu mới"`).<br>- `/users`: Tên vai trò tiếng Việt, lọc/tìm kiếm/phân trang/modal tạo, sửa, đặt lại mật khẩu, xem phiên hoạt động tốt.<br>- `/roles`: Nhãn quyền tiếng Việt đầy đủ, không còn cảnh báo `antd: List`.<br>- `/settings`: Đủ mô tả + đơn vị tính, `shift.types` dùng bộ sửa dòng trực quan, cột `Mặc định` sạch đẹp.<br>- `/reason-codes`: Lọc nhóm, phân trang, tạo/sửa hoạt động chuẩn.<br>- `/audit-log`: Đủ bộ lọc (đối tượng, hành động, người thực hiện, khoảng ngày, UUID), có cột `Người thực hiện`, drawer hiện `Không có dữ liệu` khi `before` rỗng (còn sót `TASK_COMPLETED` ở mục 1). |
| **Đợt 2** | Danh mục (`/vehicle-types`, `/customers`, `/contracts`, `/locations`, `/carriers`) | - Nút xác nhận tạo mới trên cả 5 trang hiển thị đúng `"Thêm mới"`.<br>- `/customers` có thao tác `Hợp đồng` dẫn thẳng tới `/contracts?customerId=...`; drawer `Bên gửi / nhận` Việt hoá loại địa điểm.<br>- `/contracts` hiển thị cột `Khách hàng` và xem trước 3 kỳ bảng kê.<br>- `/locations` bản đồ chọn vị trí + geocode hoạt động tốt, không lặp dòng bản quyền OSM.<br>- `/carriers` drawer `Xe & Tài xế` hoạt động chuẩn. |
| **Đợt 3** | Đội xe & Tài xế (`/vehicles`, `/drivers`, `/expiring-documents`, `/device-mappings`) | - `/vehicles`: Tìm kiếm `900.01` cho URL sạch `?q=900.01&page=0` (không bọc `%22`); cột `Nhóm xe` và `Loại xe` tiếng Việt; drawer `Giấy tờ` và `Loại giấy tờ` Việt hoá đầy đủ.<br>- `/drivers`: Ô tìm kiếm `q`, lọc trạng thái, phân trang, GPLX & ngày nghỉ hoạt động chuẩn.<br>- `/expiring-documents`: Đủ bộ lọc (tìm kiếm, đối tượng, loại giấy tờ, mức hạn) và nút `Mở hồ sơ` điều hướng đúng.<br>- `/device-mappings`: Có ô lọc theo mã thiết bị / biển số. |
| **Đợt 4** | Đơn hàng & Đơn định kỳ (`/orders`, `/orders/new`, `/orders/$orderId`, `/orders/$orderId/edit`, `/recurring-orders`) | - `/orders`: Tìm kiếm, lọc, phân trang, xuất Excel, tạo đơn tương tự hoạt động chuẩn.<br>- `/orders/new`: Thanh nút lưu sticky ở đáy, kiểm tra hợp lệ các trường bắt buộc.<br>- `/orders/$orderId` (`DH-DEMO-0001`): Có nút `Nhật ký thay đổi`, cột `Mã chuyến` (`CX-DEMO-0001`) và bảng `Chuyến vận chuyển liên quan` kèm `In giấy vận tải` & link điều phối.<br>- `/orders/$orderId/edit`: Pre-fill đầy đủ, bắt buộc chọn `* Lý do`.<br>- `/recurring-orders`: Xem trước 14 ngày (`Các ngày sắp sinh đơn`) kèm link `Xem đơn` hoạt động chuẩn. |
| **Đợt 5** | Điều phối (`/dispatch`) & Bản đồ đội xe (`/fleet-map`) | - `/dispatch`: Không còn cảnh báo `antd: List`; `TripDrawer` hiển thị mã đơn thật (`DH-2612-00012`, `DH-DEMO-0001`) thay vì hex UUID; các điểm `Hoàn tất` khoá nút `Lên`/`Xuống`; `AssignDialog` hoạt động chuẩn; `WorkItemsPanel` hiển thị tiếng Việt hoàn chỉnh.<br>- `/fleet-map`: Hiển thị lưới toạ độ nội bộ + nhãn biển số + thông báo chế độ cục bộ; bộ lọc & nút `Xem trên bản đồ` bay tới đúng xe và mở popup. |
| **Đợt 6** | Chứng từ (`/paperwork`), Đối soát (`/settlement`), Sửa số liệu (`/corrections`), Báo cáo (`/reports`, `/reports/shift-hours`) | - `/paperwork`: Đủ ô tìm mã đơn, lọc trạng thái/khách hàng/tài xế/ngày.<br>- `/settlement`: `DH-DEMO-0001` ở kỳ đang mở hiện thẻ `Chuyến đang chạy`; kỳ đã chốt hiện đầy đủ lịch sử phiên bản & so sánh.<br>- `/corrections`: Hiện màn hình `403` giải thích rõ ràng kèm nút `Về trang chủ` đúng ma trận phân quyền của `ADMIN`.<br>- `/reports`: Biểu đồ ECharts, bảng tổng hợp và 13 thẻ KPI hiển thị chính xác.<br>- `/reports/shift-hours`: Dòng chi tiết ca hiển thị `Ca đêm` thay vì `NIGHT`. |
