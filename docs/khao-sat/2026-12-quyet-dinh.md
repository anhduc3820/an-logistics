# Quyết định tạm cho các câu hỏi khảo sát lần 2

Ngày: 2026-12-14. Chủ dự án giao agent tự phân tích ý khách và quyết theo hướng tốt nhất.

**Đây không phải biên bản khách xác nhận.** Số câu là số trong [bộ câu hỏi lần 2](2026-12-cau-hoi-lan-2.md). Nguyên tắc chọn: đúng ý khách đã nói, rẻ và ít mã trước, đổi lại được, không tự đặt ra sự thật mà chỉ khách biết.

## Quyết định

| # | Vấn đề | Quyết định | Lý do (ý khách đọc được) | Phase |
| --- | --- | --- | --- | --- |
| 1 | Ứng dụng trên kho | Phát hành đầu bằng PWA; đưa lên kho ở đợt sau (Android trước) | Khách muốn tài xế cài dễ như ứng dụng thường. Không đáng lùi ngày dùng vì việc đó | P23 sau phát hành |
| 2a | Thông báo gì, cho ai | Khách hàng: đã lấy, đã giao, giao không được, bảng kê sẵn sàng. Chưa gửi người nhận hàng; chưa có "xe sắp đến". Nội bộ giữ Web Push | "Sắp đến" cần vị trí và dự báo giờ đáng tin. Gửi người nhận là thêm dữ liệu cá nhân mà khách chưa yêu cầu | P22 |
| 2b | Kênh | Email và nút sao chép đường dẫn. Zalo ZNS bật khi có Official Account đã xác thực. Không tích hợp WeChat | Khách cần người của họ nhận được tin; dán vào Zalo, WeChat là đủ cho 3 khách | P22 |
| 3 | Người → vai trò | Điều phối viên: vai trò Điều phối, cấp thêm quyền `statement.export`. Một người khác (HCNS hoặc kế toán) giữ vai trò Kế toán. BGĐ giữ vai trò Ban giám đốc | Điều phối đang làm bảng kê (câu 41), nhưng người sửa số liệu không được tự duyệt (BR-22) | P24-T01 |
| 4 | Ai không xem gì | Giới hạn theo công việc bằng vai trò; không làm phạm vi theo khách; hoãn giới hạn chi nhánh | 1 bãi, 1 điều phối, 3 khách: chia theo khách chưa có người để chia | Bỏ P24-T03; P24-T02 hoãn |
| 5a | Ngày của chuyến đêm | Ngày bắt đầu ca, giờ cắt ngày 04:00 (tham số) | Khách nói không có chuyến qua đêm (câu 24) | P19-T05 |
| 5b | SOS ban đêm | Một người trực luân phiên, quá hạn chưa nhận thì báo BGĐ; có số đường dây nóng | Điều phối viên duy nhất không trực được cả ngày lẫn đêm | P26-T02 |
| 6 | Vỏ pallet | Ghi số giao và số thu ở từng điểm, có cột trên bảng kê; chưa theo dõi công nợ vỏ. Trong khi chờ: ảnh và ghi chú | Khách cần số liệu để đối chiếu; công nợ luỹ kế chưa ai yêu cầu | P25-T01 |
| 7 | Ngày tính kỳ | Mặc định ngày giao xong; đổi theo hợp đồng từng khách | Đúng BR-23 hiện tại, đổi không cần mã | Cấu hình |
| 8a | Nơi đặt dữ liệu | Thiết kế tiếp theo AWS Singapore. **Không đưa dữ liệu thật lên khi khách chưa đồng ý bằng văn bản** | Khách trả lời "hỏi lại"; việc chuyển dữ liệu cá nhân ra nước ngoài cần pháp chế của khách xem | P03, P26-T04 |
| 8b | Hạn lưu | Ảnh 24 tháng, vị trí 12 tháng. Khách hàng có hạn riêng thì chép hạn vào việc tại điểm lúc gửi chuyến để việc dọn ảnh đọc được | Giữ thiết kế; cách chép theo Đ-22, gỡ điểm còn mở của Đ-45 | P26-T04 |
| 9 | Tuyến cố định | "Tạo đơn tương tự" trước phát hành; đơn tự tạo theo lịch ngay sau phát hành | 60% chuyến và chỉ một người nhập | P19-T03, P21 |
| 10 | Giờ ca | Làm báo cáo giờ ca, không tính lương | Khách đang trả tăng ca nên cần số giờ | P26-T01, sau phát hành |
| 11 | Ưu tiên sau đợt đầu | 1. Đơn định kỳ; 2. đường dẫn theo dõi và thông báo; 3. khiếu nại sau giao | Khớp câu 14, 54, 55, 42 | P21, P22; khiếu nại chưa lập phase |
| 12 | Phạm vi đợt đầu | Giữ, cộng các sửa nhỏ. Tính cước vẫn gác | Quyết định của chủ dự án ngày 2026-12-14 | P19 |
| 14 | Bảo trì sau bảo hành | Đề xuất gói cố định hằng tháng | Một máy chủ cần vá, kiểm sao lưu đều; khách không có người kỹ thuật được nhắc tới | Hợp đồng |

Phần C (đọc chữ viết tay) và số liệu quy mô: dùng làm giả định làm việc.

## Thứ tự làm

Trước phát hành: P19, P20, P24-T01, P26-T02…T04. Sau phát hành: P21, P22, P25, P26-T01, rồi P23. Nếu khách cho biết Gaoqi là khách chiếm 70% thì P25-T01 lên trước phát hành.

## Vẫn phải lấy từ khách (không quyết thay được)

- Tên người giữ từng vai trò, người trực đêm, số đường dây nóng, đầu mối và nhóm nghiệm thu (câu 3, 5b, 13).
- Gaoqi có phải khách chiếm 70% không (câu 6).
- Danh sách tuyến cố định và lịch chạy (câu 9).
- Đồng ý nơi đặt dữ liệu (câu 8a).
- File mẫu nhập liệu Misa AMIS; Zalo Official Account.

## Khách chưa quyết: việc bị chặn

| Câu | Chặn |
| --- | --- |
| Người giữ vai trò (3) | P24-T01, tạo tài khoản `prod` |
| Người trực đêm, hotline (5b) | P26-T02, chạy ca đêm thật |
| Đồng ý nơi đặt dữ liệu (8a) | Đưa dữ liệu thật lên (P03) |
| Danh sách tuyến cố định (9) | Nghiệm thu P21 (không chặn viết mã) |
| Gaoqi có phải khách 70% (6) | Thứ tự P25 |
| File mẫu Misa AMIS | P25-T02 |
| Zalo Official Account | P22-T04 |
| Đầu mối, nhóm nghiệm thu (13) | Nghiệm thu và phát hành |

## Rủi ro cần nói với khách

- **Tính cước:** khách trả lời muốn có "từ đầu" (câu 60 lần 1); dự án đang gác. Chưa nói ra thì khách sẽ hiểu là có.
- **Ứng dụng trên kho:** khách đã nói muốn (câu 56); quyết định 1 làm khác thứ tự họ mong.
