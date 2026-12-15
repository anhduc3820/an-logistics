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

## Giờ ca theo tài xế (menu **Giờ ca tài xế**)

Dành cho HCNS đối chiếu chấm công; không tính lương. Chọn khoảng ngày (để trống thì lấy từ đầu tháng đến hôm nay), mở từng tài xế để xem từng ca: ngày nghiệp vụ, kiểu ca, giờ mở và đóng, cách đóng, giờ làm, giờ vượt chuẩn. Kiểu ca (giờ bắt đầu, giờ kết thúc, giờ nghỉ) sửa ở **Tham số vận hành** khoá `shift.types`, dạng danh sách JSON, tối đa 6 kiểu. Ca đang mở chưa có giờ đóng nên chỉ được đếm ở cột "Ca đang mở"; ca hệ thống tự đóng do im lặng vẫn tính giờ đến lúc đóng.

## Danh mục và đội xe
**Khách hàng** (yêu cầu ảnh, chữ ký, chứng từ gốc, hạn lưu ảnh riêng), **Hợp đồng**, **Địa điểm**, **Loại xe**, **Nhà xe thuê ngoài**, **Đội xe & Giấy tờ**, **Tài xế & GPLX**, **Thiết bị hành trình** (gắn mã thiết bị với xe). Danh mục lưu trữ chứ không xoá.

## Nhật ký thao tác
Menu **Nhật ký thao tác**: tìm theo người, đối tượng, khoảng thời gian; xem giá trị trước và sau.

## Dữ liệu cá nhân của tài xế
- Khi một tài xế yêu cầu bản sao dữ liệu của mình, Quản trị tạo file xuất ZIP (hồ sơ, giấy tờ, chuyến, vị trí, đồng ý): `POST /api/v1/drivers/{id}/data-export`, tải bằng `GET /api/v1/exports/{id}`. Lần xuất được ghi nhật ký. Giao diện cho thao tác này chưa có; dùng API.
- Dữ liệu vị trí và ảnh quá hạn được xoá tự động mỗi đêm; không cần làm gì.

## Khi có sự cố
Xem `docs/runbooks/su-co-bao-mat.md` và `docs/runbooks/restore.md`.
