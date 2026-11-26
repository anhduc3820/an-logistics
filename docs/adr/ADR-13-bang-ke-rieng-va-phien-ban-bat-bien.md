# ADR-13: Phân hệ đối soát giữ dòng bảng kê riêng và ảnh chụp bất biến mỗi lần chốt

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-01, ADR-04, ADR-22 · Đ-07, Đ-08 · BR-22, BR-23, BR-24, BR-25 · tab 1, tab 2, tab 3

## Bối cảnh

- Bảng kê là căn cứ thu tiền. Bảng kê đã gửi khách thì không được đổi chỉ vì sau đó có người sửa đơn, sửa chuyến hoặc danh mục.
- Dữ liệu vận hành vẫn thay đổi sau khi chuyến xong: sửa số liệu (BR-22), đơn vào muộn (BR-23), đơn trả hàng.
- Khi khách thắc mắc, phải so được bảng kê lần 1 với lần 2 và biết dòng nào đổi, vì sao.
- `settlement` không được gọi `order`, `dispatch`, `execution` (bảng phụ thuộc ở tab 1).

## Quyết định

- `settlement` **tự giữ dòng bảng kê** của mình (`settlement.statement_lines`), dựng từ sự kiện:
  - `OrderCompleted`, `StopTaskCompleted`, `TripCompleted`: mang đủ dữ liệu để dựng dòng (Đ-07, ADR-22);
  - `BillableFactsRecorded`: dữ kiện phát sinh của chuyến, kèm `revision`; bản cũ hơn bị bỏ qua (Đ-08);
  - `CorrectionApplied`: gắn cờ `edited` (Đ-08).
- Xếp đơn vào kỳ theo quy tắc hợp đồng; kỳ đã chốt thì vào kỳ kế tiếp, cờ `late_entry` (BR-23).
- **Chốt kỳ** sao chép toàn bộ dòng thành phiên bản N bất biến trong `settlement.statement_versions` (JSONB). Sau khi chốt thì chặn mọi thay đổi thuộc kỳ (`PERIOD_CLOSED`, BR-24).
- **Mở lại kỳ** cần Kế toán đề nghị, Ban giám đốc duyệt (người đề nghị không tự duyệt). Chốt lại tạo phiên bản N+1, phiên bản cũ giữ nguyên (BR-25).
- Không bao giờ `UPDATE` hay `DELETE` `statement_versions`.
- File Excel/PDF xuất từ phiên bản đã chốt, không từ dữ liệu sống.

## Phương án đã xem xét

- **Tính bảng kê trực tiếp từ đơn mỗi lần xem:** không lặp dữ liệu. Nhưng bảng kê đã gửi tự đổi khi dữ liệu vận hành đổi; không so được phiên bản; `settlement` phải gọi hoặc JOIN sang phân hệ khác.
- **View cơ sở dữ liệu đọc bảng vận hành:** nhanh để làm. Nhưng vi phạm ranh giới phân hệ, và vẫn không bất biến.
- **Chỉ lưu file PDF đã gửi:** bất biến. Nhưng không truy vấn, không so sánh, không tính lại được.

## Hệ quả

- Dữ liệu bị lặp có chủ đích giữa phân hệ vận hành và `settlement`; sự kiện phải mang đủ dữ liệu, có `schemaVersion` (ADR-22).
- Nơi nhận ở `settlement` phải idempotent và chịu được thứ tự đến khác nhau (dùng `revision`).
- Kiểm thử: sửa đơn sau khi chốt thì phiên bản N không đổi; mở lại và chốt lại tạo N+1; so N với N+1 ra đúng dòng đổi.
- Đường dẫn ảnh trong bảng kê là `/p/{code}` có hạn, không phải URL S3 trực tiếp (Đ-25).

## Xem lại khi

- Có cổng khách hàng xem bảng kê trực tiếp (giai đoạn 3): xem lại cách công bố phiên bản cho khách.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: các sự kiện cho `settlement` mang đủ dữ liệu (Đ-07); đổi tên `StopCompleted` → `StopTaskCompleted`, thêm `BillableFactsRecorded`, `CorrectionApplied` (Đ-08).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
