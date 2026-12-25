# Hướng dẫn cho Quản trị

## Đăng nhập
Nhập số điện thoại và mật khẩu. Đăng nhập sai nhiều lần sẽ bị khoá tạm; tài khoản mới phải đổi mật khẩu ở lần đầu. Mỗi khi một người đổi mật khẩu của mình, các thiết bị và trình duyệt khác của người đó bị đăng xuất; hãy lưu việc đang làm ở đó trước.

## Tài khoản và quyền (menu **Tài khoản**, **Vai trò & Quyền**)
- Tạo tài khoản: nhập họ tên, số điện thoại, vai trò. Mỗi người có thể giữ nhiều vai trò.
- Đặt lại mật khẩu, thu hồi phiên: mở người dùng, chọn một thiết bị hoặc "thu hồi mọi thiết bị". Dùng khi mất điện thoại hoặc nghi lộ mật khẩu.
- Khoá tài khoản khi nhân viên nghỉ việc. Hệ thống không cho khoá hoặc gỡ quyền người quản trị cuối cùng.
- Vai trò mặc định không xoá được; có thể tạo vai trò mới và chọn tập quyền. Mọi thay đổi quyền được ghi nhật ký.

## Tham số và danh mục lý do (menu **Tham số vận hành**, **Danh mục lý do**)
Bán kính vùng địa lý, ngưỡng sai số km, số ngày nhắc giấy tờ, thời hạn lưu ảnh và vị trí… Đổi giá trị có hiệu lực ngay và có nhật ký. Lý do (huỷ, thất bại, sự cố…) lưu theo nhóm, không xoá mà lưu trữ.

## Giờ ca theo tài xế (menu **Giờ ca tài xế**)

Dành cho HCNS đối chiếu chấm công; không tính lương. Chọn khoảng ngày (để trống thì lấy từ đầu tháng đến hôm nay), mở từng tài xế để xem từng ca: ngày nghiệp vụ, kiểu ca, giờ mở và đóng, cách đóng, giờ làm, giờ vượt chuẩn. Kiểu ca (giờ bắt đầu, giờ kết thúc, giờ nghỉ) sửa ở **Tham số vận hành** khoá `shift.types`, dạng danh sách JSON, tối đa 6 kiểu. Ca đang mở chưa có giờ đóng nên chỉ được đếm ở cột "Ca đang mở"; ca hệ thống tự đóng do im lặng vẫn tính giờ đến lúc đóng.

## Danh mục và đội xe
**Khách hàng** (yêu cầu ảnh, chữ ký, chứng từ gốc, thu hồi vỏ pallet, hạn lưu ảnh riêng), **Hợp đồng**, **Địa điểm**, **Loại xe**, **Nhà xe thuê ngoài**, **Đội xe & Giấy tờ**, **Tài xế & GPLX**, **Thiết bị hành trình** (gắn mã thiết bị với xe). Danh mục lưu trữ chứ không xoá.

## Nhật ký thao tác
Menu **Nhật ký thao tác**: tìm theo người, đối tượng, khoảng thời gian; xem giá trị trước và sau.

## Dữ liệu cá nhân của tài xế
- Khi một tài xế yêu cầu bản sao dữ liệu của mình, Quản trị tạo file xuất ZIP (hồ sơ, giấy tờ, chuyến, vị trí, đồng ý): `POST /api/v1/drivers/{id}/data-export`, tải bằng `GET /api/v1/exports/{id}`. Lần xuất được ghi nhật ký. Giao diện cho thao tác này chưa có; dùng API.
- Dữ liệu vị trí và ảnh quá hạn được xoá tự động mỗi đêm; không cần làm gì.

## Trực đêm và SOS
- Menu **Tham số vận hành**: `sos.oncall_user_ids` (người trực, đổi khi luân phiên), `sos.hotline` (số do khách cấp, để trống thì ứng dụng tài xế ẩn nút gọi), `sos.escalate_after_min` (mặc định 5). Mọi thay đổi ghi nhật ký.
- Người có quyền `sos.escalation` (mặc định Ban giám đốc) nhận thông báo khi SOS quá hạn chưa ai nhận. Hướng dẫn cho người trực: [truc-dem.md](truc-dem.md).
- Khung triển khai và bảo trì 03:00–06:00; sao lưu đầy đủ lúc 03:30 (Đ-56).

## Khi có sự cố
Xem `docs/runbooks/su-co-bao-mat.md` và `docs/runbooks/restore.md`.

## Cấp thêm quyền cho điều phối viên lập bảng kê (P24-T01, Đ-46)
Menu **Vai trò & Quyền** → `Điều phối` → bật `Xuất bảng kê` (`statement.export`) → lưu. Có hiệu lực cho mọi người giữ vai trò này ngay sau khi lưu (chính sách được nạp lại sau khi ghi) và được ghi nhật ký. Nếu có từ hai điều phối mà chỉ một người được xuất, tạo vai trò mới (ví dụ "Điều phối kiêm bảng kê") với quyền điều phối cộng `statement.export` rồi gán vai trò đó cho người này. Danh sách người giữ vai trò: `docs/huong-dan/nguoi-vai-tro.md`.
