# Xử lý sự cố bảo mật

Quy trình ở `docs/07-bao-mat.md` § Xử lý sự cố bảo mật. Trang này là các lệnh và chỗ tìm cụ thể cho từng bước. Người thực hiện: chủ dự án hoặc người vận hành được giao; mọi thao tác trên máy chủ qua Session Manager (xem `restore.md`).

## 1. Phát hiện và ghi sổ

Nguồn tin: cảnh báo CloudWatch (`docs/08-ha-tang-van-hanh.md` § Giám sát), báo cáo của người dùng, thông báo của GitHub (Dependabot, gitleaks), nhật ký đăng nhập. Mở một dòng sổ sự cố (ngày giờ phát hiện theo giờ Việt Nam, người phát hiện, hiện tượng). Chưa sửa gì trước khi ghi.

## 2. Cô lập

| Tình huống | Việc làm |
| --- | --- |
| Tài khoản nghi bị chiếm | Quản trị: `Tài khoản` → chọn người → thu hồi mọi phiên (`POST /users/{id}/revoke-sessions`) và đặt lại mật khẩu (`POST /users/{id}/reset-password`); khoá tài khoản nếu cần |
| Thiết bị tài xế mất | Thu hồi riêng phiên của thiết bị đó (`POST /users/{id}/sessions/{sessionId}/revoke`); huỷ đăng ký push |
| Khoá bí mật lộ (SSM, khoá GitHub, mật khẩu Redis) | Xoay khoá trong SSM Parameter Store, triển khai lại bằng `deploy-prod` để ứng dụng nạp khoá mới; thu hồi khoá cũ ở nơi phát hành |
| Đường dẫn ảnh `/p/{code}` bị chia sẻ rộng | Đường dẫn tự hết hạn; muốn thu hồi ngay: xoá dòng của mã đó trong `settlement.photo_links` (bảng kỹ thuật, `tms_app` được xoá) |
| IP tấn công đăng nhập | Chặn ở Security Group hoặc Caddy; giới hạn 20 lần/phút/IP đã có sẵn (Đ-13) |
| Nghi cả máy chủ bị xâm nhập | Không xoá bằng chứng: chụp snapshot ổ đĩa thủ công (không gắn thẻ `Snapshot=daily` để DLM không tự xoá), rồi dựng lại máy theo `restore.md` § 1 |

## 3. Đánh giá dữ liệu bị ảnh hưởng

- `GET /api/v1/audit-log` (lọc theo người dùng, đối tượng, khoảng thời gian): xem ai đã đọc hoặc sửa gì. Mở lịch sử vị trí, xuất dữ liệu có toạ độ, xem hồ sơ tài xế đều ghi `PERSONAL_DATA_VIEWED` / `PERSONAL_DATA_EXPORTED`.
- Log ứng dụng trên CloudWatch Logs (`requestId` nối được với `audit_log.request_id`); log không chứa dữ liệu cá nhân nên dùng `userId`.
- Liệt kê dữ liệu cá nhân có trong phạm vi: họ tên và số điện thoại người dùng, GPLX, vị trí tài xế (tab 7 § Dữ liệu cá nhân).

## 4. Thông báo

Báo ngay cho đầu mối của khách hàng An Logistics Vina bằng điện thoại rồi văn bản, kèm dữ liệu nào, của bao nhiêu người, đã làm gì. Khách hàng thực hiện nghĩa vụ thông báo với cơ quan chức năng và người bị ảnh hưởng theo thời hạn luật định. Chủ dự án không tự thông báo thay khách.

## 5. Khắc phục và báo cáo

Vá nguyên nhân, kiểm bằng kiểm thử hồi quy (thêm kiểm thử tái hiện lỗi vào repo). Trong 5 ngày làm việc viết báo cáo nguyên nhân (thời điểm phát hiện, phạm vi, nguyên nhân gốc, việc đã làm, việc phòng ngừa) và đưa vào báo cáo vận hành tháng (`docs/08-ha-tang-van-hanh.md` § Báo cáo vận hành hằng tháng).

## Xoá dữ liệu cá nhân theo yêu cầu

Việc dọn 03:00 xoá dữ liệu quá hạn tự động (`docs/03-co-so-du-lieu.md` § Khối lượng, phân vùng và thời hạn lưu, Đ-45). Khi một tài xế yêu cầu bản sao dữ liệu của mình, Quản trị gọi `POST /api/v1/drivers/{id}/data-export` rồi tải file ZIP qua `GET /api/v1/exports/{jobId}` (hồ sơ, giấy tờ, chuyến, vị trí, đồng ý); mỗi lần xuất được ghi `PERSONAL_DATA_EXPORTED`.
