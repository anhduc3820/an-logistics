# Hướng dẫn cho Quản trị

## Đăng nhập
Nhập số điện thoại và mật khẩu. Đăng nhập sai nhiều lần sẽ bị khoá tạm; tài khoản mới phải đổi mật khẩu ở lần đầu.

## Tài khoản và quyền (menu **Tài khoản**, **Vai trò & Quyền**)
- Tạo tài khoản: nhập họ tên, số điện thoại, vai trò. Mỗi người có thể giữ nhiều vai trò.
- Đặt lại mật khẩu, thu hồi phiên: mở người dùng, chọn một thiết bị hoặc "thu hồi mọi thiết bị". Dùng khi mất điện thoại hoặc nghi lộ mật khẩu.
- Khoá tài khoản khi nhân viên nghỉ việc. Hệ thống không cho khoá hoặc gỡ quyền người quản trị cuối cùng.
- Vai trò mặc định không xoá được; có thể tạo vai trò mới và chọn tập quyền. Mọi thay đổi quyền được ghi nhật ký.

## Tham số và danh mục lý do (menu **Tham số vận hành**, **Danh mục lý do**)
Bán kính vùng địa lý, ngưỡng sai số km, số ngày nhắc giấy tờ, thời hạn lưu ảnh và vị trí… Đổi giá trị có hiệu lực ngay và có nhật ký. Lý do (huỷ, thất bại, sự cố…) lưu theo nhóm, không xoá mà lưu trữ.

## Danh mục và đội xe
**Khách hàng** (yêu cầu ảnh, chữ ký, chứng từ gốc, hạn lưu ảnh riêng), **Hợp đồng**, **Địa điểm**, **Loại xe**, **Nhà xe thuê ngoài**, **Đội xe & Giấy tờ**, **Tài xế & GPLX**, **Thiết bị hành trình** (gắn mã thiết bị với xe). Danh mục lưu trữ chứ không xoá.

## Nhật ký thao tác
Menu **Nhật ký thao tác**: tìm theo người, đối tượng, khoảng thời gian; xem giá trị trước và sau.

## Dữ liệu cá nhân của tài xế
- Khi một tài xế yêu cầu bản sao dữ liệu của mình, Quản trị tạo file xuất ZIP (hồ sơ, giấy tờ, chuyến, vị trí, đồng ý): `POST /api/v1/drivers/{id}/data-export`, tải bằng `GET /api/v1/exports/{id}`. Lần xuất được ghi nhật ký. Giao diện cho thao tác này chưa có; dùng API.
- Dữ liệu vị trí và ảnh quá hạn được xoá tự động mỗi đêm; không cần làm gì.

## Khi có sự cố
Xem `docs/runbooks/su-co-bao-mat.md` và `docs/runbooks/restore.md`.

## Cấp thêm quyền cho điều phối viên lập bảng kê (P24-T01, Đ-46)
Menu **Vai trò & Quyền** → `Điều phối` → bật `Xuất bảng kê` (`statement.export`) → lưu. Có hiệu lực cho mọi người giữ vai trò này sau lần đăng nhập kế tiếp hoặc khi chính sách được làm mới, và được ghi nhật ký. Nếu có từ hai điều phối mà chỉ một người được xuất, tạo vai trò mới (ví dụ "Điều phối kiêm bảng kê") với quyền điều phối cộng `statement.export` rồi gán vai trò đó cho người này. Danh sách người giữ vai trò: `docs/huong-dan/nguoi-vai-tro.md`.
