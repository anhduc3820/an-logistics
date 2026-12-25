# Hướng dẫn cho Kế toán

## Bảng kê đối soát (menu **Đối soát**)
- Mỗi **kỳ** thuộc một khách (hoặc hợp đồng) có các dòng lấy từ đơn đã hoàn thành. Kỳ tính theo quy tắc hợp đồng (tháng, ngày chốt). Dòng chưa đủ chứng từ gốc chờ ở **Chờ chứng từ gốc** và vào kỳ khi đủ.
- Dòng có cờ: nhập bù, thuê ngoài, sai số km, sửa số liệu. Mỗi dòng có đường dẫn ảnh bằng chứng hết hạn sau một thời gian.
- Bảng kê có điểm của khách thu hồi vỏ pallet sẽ có thêm ba cột **Pallet giao**, **Vỏ pallet thu về**, **Chênh lệch vỏ** (chưa theo dõi công nợ vỏ luỹ kế).
- **Xuất bảng kê** Excel hoặc PDF theo mẫu; **Ghi nhận khách xác nhận** với ngày khách duyệt.

## Chứng từ gốc (menu **Chứng từ gốc**)
Đơn của khách yêu cầu chứng từ: **Đã nhận** khi văn phòng nhận từ tài xế, **Đã trả khách** khi gửi lại. Không nhảy bước.

## Sửa số liệu (menu **Sửa số liệu**)
Điều phối đề nghị sửa số liệu sau khi chuyến hoàn thành. Thay đổi vượt ngưỡng cần Kế toán **Duyệt** hoặc **Từ chối**; không tự duyệt lần sửa của chính mình. Kỳ đã chốt thì không duyệt được nữa, chỉ **Từ chối** được. Nếu giá trị đã đổi kể từ lúc đề nghị, hệ thống báo xung đột; tải lại và xem xét.

## Chốt kỳ
Bấm **Chốt kỳ** thì hệ thống liệt kê việc còn dở, ví dụ lần sửa số liệu chờ duyệt, chuyến chưa xong, chứng từ gốc chưa về. Bấm mã đơn để mở và xử lý. Muốn chốt luôn thì đánh dấu từng mục rồi **Xác nhận**; lần xác nhận được ghi nhật ký. Nếu báo còn sự kiện chưa xử lý xong thì chưa chốt được: đợi vài phút, vẫn còn thì báo quản trị.

**Chốt kỳ** tạo một phiên bản bất biến (có dấu vân tay để đối chiếu). Sau khi chốt, đơn và chuyến của kỳ không sửa được. Cần sửa: **Đề nghị mở lại** kèm lý do; Ban giám đốc duyệt, kỳ chốt lại thành phiên bản 2; xem **khác biệt** giữa các phiên bản.

### Thay đổi đến sau khi chốt
Dữ liệu vẫn có thể về sau khi chốt, ví dụ giao lại xong. Kỳ đã chốt không đổi; thay đổi hiện ở thẻ **Sai lệch sau chốt** của menu **Đối soát**, kèm số sai lệch đang mở. Xử lý bằng một trong hai cách:
- **Đưa vào bảng kê:** bấm vào kỳ rồi **Đề nghị mở lại**. Khi Ban giám đốc duyệt, bảng kê được dựng lại và sai lệch thành **Đã xử lý**.
- **Bỏ qua:** nhập lý do rồi bấm **Bỏ qua**. Phiên bản đã chốt giữ nguyên, nhưng thay đổi không mất: nếu sau này kỳ được mở lại vì lý do khác, thay đổi đã bỏ qua cũng vào bảng kê. Xem **khác biệt** giữa hai phiên bản trước khi gửi khách.

Chứng từ gốc về sau khi chốt không tính là sai lệch.

## Báo cáo và nhật ký
Xem **Báo cáo** (chỉ xem). Nhật ký thao tác phần đối soát: menu **Nhật ký thao tác** (chỉ các dòng đối soát).
