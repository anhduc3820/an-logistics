# ADR-28: Thông báo cho khách qua email (Amazon SES), Zalo ZNS sau cùng một interface; không tích hợp WeChat

- **Ngày:** 2026-12-14
- **Trạng thái:** Đã chốt (quyết tạm theo ủy quyền của chủ dự án; khách chưa xác nhận bằng văn bản)
- **Thay thế:** – (bổ sung bảng phụ thuộc ở tab 1)
- **Liên quan:** ADR-10, ADR-16, ADR-22, ADR-24 · Đ-47 · TRK-04, PLT-07 · tab 1, 6, 7

## Bối cảnh
Khách muốn thông báo tự động qua Zalo, email, WeChat (câu 55) và khách hàng của họ tự theo dõi đơn (câu 54). Hiện chỉ có Web Push nội bộ.

## Quyết định
- `notification` gửi ra ngoài qua interface `OutboundMessageSender`, có bản giả lập.
- **Email:** Amazon SES cùng vùng với máy chủ; tên miền có DKIM, SPF, DMARC trên Route 53.
- **Zalo ZNS:** adapter thứ hai, chỉ bật khi khách có Official Account đã xác thực và mẫu tin được duyệt.
- **WeChat:** không tích hợp; điều phối sao chép đường dẫn theo dõi.
- **Chiều gọi mới:** `notification` → `tracking` (chỉ đọc vị trí mới nhất của xe cho trang theo dõi). Không tạo vòng: `tracking` chỉ gọi `fleet`, `settings`.

## Phương án đã xem xét
- **SMTP của hộp thư công ty:** không phải thêm dịch vụ, nhưng khó biết thư bị trả về và dễ bị chặn.
- **WeChat Official Account:** thủ tục đăng ký khó cho doanh nghiệp Việt Nam, chỉ 3 khách.
- **Gửi vị trí xe qua sự kiện:** vị trí thiết bị không đi qua outbox (tab 4), đưa vào sẽ làm phình bảng sự kiện.

## Hệ quả
Thư bị trả về do danh sách chặn của SES xử lý; ứng dụng chưa nhận phản hồi trả về (cần thì thêm hàng đợi ở ADR sau).
Hạ tầng mới (SES, bản ghi DNS) do Terraform quản lý; phải xin ra khỏi sandbox. Email và số điện thoại người liên hệ được gửi cho bên thứ ba (tab 7). Kiểm thử: gửi lại cùng sự kiện không gửi hai lần; trang theo dõi không lộ dữ liệu khách khác.

## Xem lại khi
Khách cần gửi người nhận hàng hoặc WeChat tự động; tỷ lệ thư bị trả về làm SES cảnh báo.

## Lịch sử
- 2026-12-14: tạo, trạng thái Đã chốt.
