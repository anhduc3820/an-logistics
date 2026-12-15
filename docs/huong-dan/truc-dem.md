# Hướng dẫn người trực đêm (SOS)

Dành cho người được Quản trị đưa vào danh sách trực (`sos.oncall_user_ids`). Ca đêm chạy 17:00–02:00, điều phối viên không có mặt cả đêm, nên người trực là người nhận SOS khi không ai ở màn điều phối.

## Chuẩn bị (một lần)
1. Mở web quản trị trên điện thoại, đăng nhập, **bật thông báo** khi trình duyệt hỏi (iPhone: thêm vào màn hình chính trước).
2. Kiểm tra bằng cách nhờ Quản trị gửi thử một thông báo.
3. Lưu số đường dây nóng SOS vào máy (số do Quản trị đặt ở **Tham số vận hành → `sos.hotline`**).

## Khi có SOS
1. Thông báo "SOS" hiện trên điện thoại: mở lên, xem tài xế, chuyến, vị trí cuối.
2. Vào danh sách việc phát sinh (SOS nằm ở đó), bấm **Nhận việc** ngay để người khác biết đã có người lo. Chưa ai nhận sau `sos.escalate_after_min` phút (mặc định 5) thì hệ thống báo thêm cho Ban giám đốc (người có quyền `sos.escalation`).
3. Gọi tài xế. Không gọi được thì gọi đường dây nóng hoặc số khẩn cấp theo quy định của công ty.
4. Xử lý xong, bấm **Đóng** kèm ghi chú.

## Khi không ai trực
Nút gọi đường dây nóng trong ứng dụng tài xế là đường chính; nút chỉ hiện khi `sos.hotline` có giá trị. Việc này là rủi ro cần ghi vào biên bản với khách.

## Chưa kiểm
Thử SOS lúc 23:00 trên `staging` với người trực thật (nhận thông báo, leo thang đúng hạn) chưa làm: chờ môi trường `staging` (P03) và tên người trực.
