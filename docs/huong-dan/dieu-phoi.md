# Hướng dẫn cho Điều phối

## Đơn hàng (menu **Đơn hàng**)
- **Tạo đơn:** chọn khách, loại đơn, nhập điểm lấy và điểm giao (chọn địa điểm trong danh mục hoặc nhập địa chỉ), hàng, khung giờ. Điểm lấy phải trước điểm giao.
- **Tách đơn:** chia đơn thành các đơn con, tổng không vượt đơn gốc.
- **Sửa, huỷ, hẹn lại:** huỷ cần chọn lý do; nếu hàng đã lấy, hệ thống đề nghị tạo đơn trả hàng. Điểm giao thất bại có thể hẹn lại thành lượt giao mới.
- **Tìm và xuất Excel:** lọc theo trạng thái, khách, mã, ngày; xuất theo bộ lọc.

## Lập chuyến và gán xe (menu **Điều phối**)
1. Chọn các đơn chờ → **Lập chuyến** (điểm được gộp và sắp xếp tự động; chỉnh thứ tự nếu cần).
2. **Gán xe và tài xế:** danh sách chỉ hiện xe/tài xế đủ điều kiện, mục không đủ có kèm lý do (quá tải, hết hạn đăng kiểm hoặc GPLX, không đúng hạng GPLX, thiếu thông tin tải trọng). Cảnh báo (trùng lịch, khách "không ghép chung", hàng pallet) cần bấm xác nhận.
3. **Gửi** cho tài xế. **Thu hồi** để đưa về nháp; **Huỷ** cần lý do. In **giấy vận tải PDF** từ chuyến.
4. Màn hình điều phối cập nhật trực tiếp (SSE): trạng thái chuyến, việc cần xử lý, vị trí xe.

## Việc cần xử lý
Danh sách việc phát sinh: tài xế từ chối chuyến, chưa xem chuyến quá hạn, giao thiếu/thất bại, xung đột đồng bộ (tài xế gửi dữ liệu sau khi chuyến đã đổi), SOS. **Nhận việc** rồi **Đóng** kèm ghi chú. Với hàng còn trên xe: gắn vào chuyến đang chạy, giao lại, hoặc xử lý thủ công.

Dòng **SOS** có tên tài xế và số điện thoại để gọi ngay, kể cả khi tài xế bấm ngoài ca; khi đó không có vị trí và thường không có chuyến. Cách xử lý: [truc-dem.md](truc-dem.md).

## Xe hỏng giữa đường
Chọn chuyến đang chạy → **Chuyển chuyến** (chọn lý do nhóm sự cố): các điểm chưa làm sang chuyến nháp mới, chuyến cũ thành "Đã chuyển". Gán xe/tài xế khác và gửi.

## Xe thuê ngoài và nhập bù
Chuyến thuê ngoài chọn nhà xe, biển số, tên tài xế; sau khi xe chạy, **Nhập bù** các mốc giờ kèm ảnh chứng từ (bắt buộc lý do và ảnh). Chuyến có nhập bù bị gắn cờ trên bảng kê. Với việc giao của khách thu hồi vỏ pallet, nhập thêm **Số pallet giao** và **Số vỏ pallet thu về** (0 nếu không thu được); thiếu thì hệ thống từ chối (BR-33).

## Giấy tờ sắp hết hạn
Menu **Giấy tờ sắp hết hạn** liệt kê giấy tờ đã và sắp hết hạn; xe quá hạn đăng kiểm tự động biến khỏi danh sách đủ điều kiện và bạn nhận thông báo.

## Bản đồ đội xe
Vị trí mới nhất của mọi xe (thiết bị hành trình hoặc điện thoại tài xế). Vị trí không cập nhật quá 15 phút được cảnh báo.
