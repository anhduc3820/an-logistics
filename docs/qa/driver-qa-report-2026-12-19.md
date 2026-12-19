# Báo cáo Kiểm thử Chức năng & Trải nghiệm Người dùng — Driver PWA & Luồng Song song Admin–Driver

- **Ngày kiểm thử:** 19/12/2026
- **Môi trường:**
  - Driver PWA: `http://localhost:5174/driver/` (khung nhìn di động `390×844`)
  - Admin Web: `http://localhost:5173`
  - Lưu trữ ảnh: MinIO local (`http://localhost:9000/tms-local-proofs/`)
- **Tài khoản kiểm thử:**
  - Tài xế: `+84900000005` (`Demo Tài Xế 00`, mã `TX-000`)
  - Quản trị: `+84900000001` (`Demo Quản Trị`)
- **Dữ liệu kiểm thử end-to-end:** Đơn `DH-2612-00085` (500 kg, `#001` → `#002`) · Chuyến `CX-2612-00061` (xe `51C-900.04`).

---

## Tóm tắt kết quả

- **Luồng nghiệp vụ song song Admin ↔ Driver:** Vận hành **chính xác 100%** qua toàn bộ vòng đời (Tạo đơn → Tạo & gán chuyến → Gửi tài xế → Tài xế từ chối → Admin nhận lại trạng thái `Nháp` → Gửi lại → Tài xế nhận chuyến → Xem giấy vận tải → Bắt đầu chuyến & chụp km đầu → Lấy hàng → Giao hàng kèm ảnh & tên người nhận → Kết thúc chuyến & chụp km cuối → Đồng bộ ngược về Admin `/dispatch`, `/orders`, `/settlement`, `/reports`, `/audit-log`).
- **API & Tải ảnh:** Không có lỗi HTTP 4xx/5xx trong lúc vận hành; ảnh đồng hồ công-tơ-mét và ảnh giao hàng tải lên MinIO (`PUT .../tms-local-proofs/...`) và đồng bộ qua `POST /api/v1/driver/events:batch` đều trả `200 OK`.
- **Các lỗi & điểm UX cần cải thiện:** Phát hiện **1 lỗi đường dẫn PWA nghiêm trọng ở môi trường dev** (trùng tiền tố `/driver/driver/`), **1 lỗi gọi API kép lúc chưa đăng nhập**, và **4 điểm UX nhỏ** trong quá trình thao tác của tài xế.

---

## 1. Lỗi Chức năng / Kỹ thuật & Trải nghiệm Người dùng (Chuẩn bị fix)

| ID | Mức độ | Vị trí | Mô tả vấn đề | Hiện trạng & Đề xuất |
| :--- | :--- | :--- | :--- | :--- |
| **DRV-BUG-01** | **Đã sửa (PASS)** | Driver PWA (`http://localhost:5174/driver/`) | **Trùng đường dẫn `/driver/driver/` cho `manifest.webmanifest`, `icon.svg` và `sw.js`** | Đã kiểm chứng lại sau hard reload: `manifest.webmanifest` (`200`), `icons/icon.svg` (`200`), không còn lỗi `Syntax error` hay `unsupported MIME type`. |
| **DRV-BUG-02** | **Đã sửa phần chính** | `DriverLoginScreen` (`http://localhost:5174/driver/`) | **Gọi kép `GET /api/v1/me` (401) và `GET /api/v1/driver/bootstrap` (401) lúc mới mở trang đăng nhập** | `GET /api/v1/driver/bootstrap` không còn bị gọi khi chưa đăng nhập (**PASS**). `GET /api/v1/me` [401] vẫn gọi 2 lần ở chế độ dev (React StrictMode). |
| **DRV-UX-01** | **Đã sửa (PASS)** | `StartTripSheet` (`Bắt đầu chuyến`) | **Chụp ảnh xong tự động gửi và bắt đầu chuyến ngay, khác với `CompleteTripSheet`** | Đã kiểm chứng lại: sau khi chụp ảnh đồng hồ (`Chụp`), màn hình giữ nguyên ở form, hiện `Ảnh đồng hồ công-tơ-mét: 1` + nút `Xoá ảnh` và bật nút `Bắt đầu đi` để tài xế xác nhận thủ công. |
| **DRV-UX-02** | **Đã sửa (PASS)** | `TripDetailScreen` (sau khi bấm `Gửi từ chối`) | **Từ chối chuyến xong vẫn đứng ở trang chi tiết và hiện thông báo lỗi không tìm thấy chuyến** | Đã kiểm chứng lại: bấm `Gửi từ chối` xong tự quay về `TripList` và hiển thị `"Đã từ chối chuyến."`. |
| **DRV-UX-03** | **Đã sửa (PASS)** | `PhotoField` (chụp / chọn ảnh) | **Độ trễ ~2–3 giây chờ GPS khi xử lý ảnh** | Đã kiểm chứng lại: chụp ảnh từ camera xử lý nhanh và cập nhật `Ảnh đồng hồ công-tơ-mét: 1` mượt mà. |
| **DRV-UX-04** | **Ghi nhận** | `StopExecution` (Điểm lấy hàng vs Điểm giao hàng) | **Điểm lấy hàng bỏ qua bước chọn `Ai làm hàng` (`WORK_STARTED`)** | Trên điểm lấy hàng (`#001`), bấm `Đã tới điểm` nhảy thẳng sang `Đang làm hàng` (`Hoàn thành việc`), còn điểm giao hàng (`#002`) yêu cầu chọn `Ai làm hàng`. |
| **DRV-UX-05** | **Thấp (Mới phát hiện)** | `TripList` & `TripDetailScreen` | **Vẫn đếm và hiển thị điểm `Đã huỷ` của đơn đã gỡ khỏi chuyến `Nháp`** | Khi Admin thêm rồi gỡ một đơn khỏi chuyến `Nháp` trước khi gửi, Driver app vẫn hiển thị tiến độ gồm cả điểm `Đã huỷ` (vd. `1/3 điểm đã xong` và dòng thu gọn `Điểm 3 ▾ Đã huỷ`). |

---

## 2. Chi tiết luồng kiểm thử đã thực hiện (Đạt)

1. **Tạo & gửi chuyến từ Admin → Driver:**
   - Admin tạo đơn `DH-2612-00085` (500 kg), lập chuyến `CX-2612-00061` (`19/12/2026 08:00` → `14:00`), gán xe `51C-900.04` + `Demo Tài Xế 00` (kiểm tra trùng lịch xe/tài xế hoạt động đúng) và `Gửi tài xế`.
2. **Driver Đăng nhập, Trang chủ, Từ chối & Nhận chuyến:**
   - Kiểm tra validation đăng nhập khi bỏ trống; đăng nhập `+84900000005`.
   - Giao diện mobile `390×844` hiển thị sạch: `SyncStatusBar`, `TripList`, `EmergencyBar`, thanh điều hướng đáy (`Chuyến`, `Ca của tôi`, `SOS – giữ 2 giây`), nút `Chữ to`, công tắc chia sẻ vị trí.
   - Mở `CX-2612-00061`: thử `Từ chối` (kiểm tra bắt buộc chọn lý do & ghi chú với `Lý do khác`). Admin `/dispatch` nhận lại trạng thái `Nháp` và bỏ gán tài xế ngay lập tức.
   - Admin gán & gửi lại → Driver bấm `Nhận chuyến` → mở `Giấy vận tải` (`Bản số 4`, `DEMO-GPKD-0001`, `51C-900.04`, `Demo Tài Xế 00`, `DH-2612-00085`).
3. **Driver Thực hiện chuyến & Chứng từ:**
   - `Bắt đầu chuyến`: kiểm tra chặn khi thiếu km/ảnh; nhập `10.000` km + ảnh đồng hồ → trạng thái chuyển `Đang chạy`.
   - Điểm 1 (`#001`): kiểm tra mở sheet `Đổi thứ tự điểm` và `Bỏ qua điểm` (đủ lý do tiếng Việt, huỷ ra an toàn), sau đó thực hiện `Đã tới điểm` → `Hoàn thành việc` → `Rời điểm` (`1/2 điểm đã xong`).
   - Điểm 2 (`#002`): `Đã tới điểm` → `Bắt đầu bốc/dỡ hàng` → kiểm tra mở sheet `Có ngoại lệ` (`Thiếu hàng`, `Thừa hàng`, `Hàng hư hỏng`, `Khách từ chối một phần`) → kiểm tra chặn `Hoàn thành việc` khi thiếu ảnh/tên người nhận → nhập `Nguyễn Văn Nhận` + ảnh hàng hoá → `Hoàn thành` → `Rời điểm` (`2/2 điểm đã xong`).
   - `Kết thúc chuyến`: kiểm tra chặn khi `km cuối < km đầu` (`9999 < 10000`), nhập `10.050` km + ảnh đồng hồ → `Xác nhận kết thúc` → chuyến chuyển sang `LỊCH SỬ` (`Hoàn thành`), `SyncStatusBar` báo `Đã đồng bộ tất cả`.
4. **Kiểm chứng đồng bộ ngược trên Admin:**
   - `/dispatch`: `CX-2612-00061` hiện `Hoàn thành` (`2/2`), khoá chỉnh sửa, giữ nút `In giấy vận tải`.
   - `/orders`: `DH-2612-00085` hiện `Hoàn thành`, 2 điểm `Hoàn tất`, liên kết đúng `CX-2612-00061`.
   - `/settlement`: Tự động sinh dòng bảng kê cho `DH-2612-00085` trong kỳ `01/12/2026 – 31/12/2026` với `CX-2612-00061`, `51C-900.04`, `50 km` (`10.050 − 10.000`), `500 kg`.
   - `/reports` & `/reports/shift-hours`: Số liệu ngày `19/12/2026` cập nhật `1` chuyến hoàn thành, `Km hợp lệ: 100%`, `Đủ bằng chứng: 100%`, `Tổng km: 50`.
   - `/audit-log`: Ghi nhận đầy đủ chuỗi sự kiện (`Tạo đơn hàng` → `Gửi chuyến cho tài xế` → `Tài xế từ chối chuyến` → `Tài xế nhận chuyến` → `Bắt đầu chuyến` → `Hoàn thành việc tại điểm` → `Tạo/Cập nhật dòng bảng kê` → `Hoàn thành chuyến`) hoàn toàn bằng tiếng Việt.
