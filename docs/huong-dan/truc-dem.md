# Hướng dẫn người trực đêm (SOS)

Dành cho người được Quản trị đưa vào danh sách trực (`sos.oncall_user_ids`). Ca đêm chạy 17:00–02:00, điều phối viên không có mặt cả đêm, nên người trực là người nhận SOS khi không ai ở màn điều phối.

## Chuẩn bị (một lần)
1. Mở web quản trị trên điện thoại, đăng nhập, **bật thông báo** khi trình duyệt hỏi (iPhone: thêm vào màn hình chính trước).
2. Kiểm tra bằng cách nhờ Quản trị gửi thử một thông báo.
3. Lưu số đường dây nóng SOS vào máy (số do Quản trị đặt ở **Tham số vận hành → `sos.hotline`**).

## Khi có SOS
1. Thông báo "SOS" hiện trên điện thoại. Thông báo không ghi tên tài xế.
2. Mở **Trang chủ** hoặc **Điều phối** → **Việc cần xử lý**: dòng SOS có giờ bấm, tên tài xế và số điện thoại, bấm vào số để gọi. Ở **Điều phối**, bấm **Nhận việc** ngay để người khác biết đã có người lo. Chưa ai nhận sau `sos.escalate_after_min` phút (mặc định 5) thì hệ thống báo thêm cho Ban giám đốc (người có quyền `sos.escalation`).
3. Gọi tài xế. Dòng ghi "Không rõ tài xế nào bấm" thì xem các chuyến đang chạy ở **Điều phối** và gọi lần lượt từng tài xế. Không gọi được thì gọi đường dây nóng hoặc số khẩn cấp theo quy định của công ty.
4. Xử lý xong, bấm **Đóng** kèm ghi chú.

Dòng "hệ thống không có ca đang mở" nghĩa là tài xế bấm khi máy chủ chưa ghi nhận ca. Tài xế vẫn có thể đang chạy xe (bắt đầu chuyến lúc mất sóng), nên xử lý như mọi SOS khác. SOS này thường không có chuyến và không có vị trí: phải hỏi tài xế đang ở đâu.

## Khi không ai trực
Nút gọi đường dây nóng trong ứng dụng tài xế là đường chính; nút chỉ hiện khi `sos.hotline` có giá trị. Việc này là rủi ro cần ghi vào biên bản với khách.

## Chưa kiểm
Thử SOS lúc 23:00 trên `staging` với người trực thật (nhận thông báo, leo thang đúng hạn) chưa làm: chờ môi trường `staging` (P03) và tên người trực.
