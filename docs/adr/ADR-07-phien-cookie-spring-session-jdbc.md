# ADR-07: Phiên đăng nhập bằng cookie HttpOnly (Spring Session JDBC), không dùng JWT trong trình duyệt

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-05, ADR-18, ADR-20 (phiên không đặt trong Redis) · Đ-13 · tab 7

## Bối cảnh

- Cả hai giao diện là SPA cùng tên miền với API (Caddy chuyển `/api/*`, ADR-19). Không có client bên thứ ba ở giai đoạn 1.
- Tài xế dùng điện thoại cá nhân, có thể mất máy. Quản trị phải đăng xuất từ xa ngay lập tức.
- Khoá tài khoản (nghỉ việc, lộ mật khẩu) phải có hiệu lực tức thì trên mọi máy chủ.
- Token đặt trong `localStorage` thì bất kỳ lỗi XSS nào cũng lấy được.

## Quyết định

- **Spring Session JDBC:** phiên lưu trong PostgreSQL.
  - Cookie `SESSION` với `HttpOnly; Secure; SameSite=Lax; Path=/`.
  - Đổi mã phiên sau khi đăng nhập.
- **Thời hạn:** web hết hạn sau 8 giờ không hoạt động; tài xế 30 ngày, gia hạn khi dùng.
- **CSRF:** `CookieCsrfTokenRepository`; mọi yêu cầu ghi gửi header `X-XSRF-TOKEN`.
- **Gắn thiết bị:** bảng `identity.user_sessions` lưu `deviceId`, tên thiết bị, IP, lần dùng cuối, khoá theo `PRIMARY_ID` của Spring Session (Đ-13). Quản trị xem và thu hồi từng phiên hoặc tất cả.
- Mật khẩu băm bằng Argon2 (`Argon2PasswordEncoder`); khoá tạm sau nhiều lần sai; giới hạn gọi `/auth/login` (Bucket4j, bộ đếm trong PostgreSQL).
- Spring Security **chỉ lo xác thực**; phân quyền do jCasbin (ADR-18).

## Phương án đã xem xét

- **JWT trong `localStorage`:** không cần lưu phiên. Nhưng XSS lấy được token; không thu hồi tức thì được nếu không thêm danh sách chặn (lại thành lưu phiên).
- **JWT trong cookie HttpOnly kèm refresh token:** tránh được XSS. Nhưng vẫn cần lưu refresh token để thu hồi; phức tạp hơn mà không có lợi ích gì khi chỉ có client cùng tên miền.
- **Phiên trong Redis:** nhanh hơn. Nhưng Redis không lưu xuống đĩa (ADR-20), mất Redis là đăng xuất toàn bộ tài xế đang ở nơi mất sóng; đã loại ở ADR-20.

## Hệ quả

- Ứng dụng không giữ phiên trong bộ nhớ, nên chạy nhiều máy chủ (mức C) không cần sticky session.
- Mỗi request đọc phiên từ PostgreSQL. Ở quy mô ≤ 75 người dùng thì không đáng kể; việc nền hằng giờ xoá phiên hết hạn.
- PWA trên iPhone phải cài vào màn hình chính để cookie và IndexedDB không bị Safari xoá (ADR-05).
- Kiểm thử: thu hồi phiên ở máy A thì máy B từ chối ngay; CSRF thiếu header thì 403.

## Xem lại khi

- Làm ứng dụng Android/iOS cài đặt hoặc mở API cho đối tác: thêm kiểu xác thực bằng token cho client đó, giữ cookie cho trình duyệt.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: thêm DDL `user_sessions` và giới hạn gọi lưu trong PostgreSQL (Đ-13); ADR-20 xác nhận phiên không chuyển sang Redis.
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
