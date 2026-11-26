# ADR-14: Khoá chính UUIDv7 sinh ở ứng dụng, mã hiển thị riêng

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-03, ADR-06 · tab 3

## Bối cảnh

- Ứng dụng tài xế tạo dữ liệu khi mất sóng: sự kiện, ảnh, chữ ký. Các bản ghi này cần mã ngay trên máy để tham chiếu lẫn nhau (sự kiện trỏ tới ảnh chưa tải).
- Số tự tăng lộ số lượng đơn, chuyến cho người ngoài; và không tạo được ở máy khách.
- UUIDv4 ngẫu nhiên hoàn toàn làm chỉ mục B-tree phân mảnh khi bảng lớn (vị trí, sự kiện).
- Người dùng cần mã dễ đọc, dễ đọc qua điện thoại: "chuyến CX-2611-00045".

## Quyết định

- **Khoá chính** mọi bảng là `id uuid`, **UUIDv7** sinh ở ứng dụng (có thứ tự thời gian).
  - Chèn tay (migration, script) thì dùng mặc định `uuidv7()` của PostgreSQL 18.
  - Riêng `driver_events.id` là mã do điện thoại sinh (ADR-06). Khoá S3 của ảnh cũng chứa UUIDv7 sinh trên máy.
- **Mã hiển thị** là cột `code` riêng: `DH-yyMM-nnnnn` (đơn), `CX-yyMM-nnnnn` (chuyến).
  - Duy nhất theo `company_id`, đếm lại theo tháng bằng bảng `shared.code_counters`, vì sequence của PostgreSQL không tự đếm lại theo tháng.
- API, URL, sự kiện dùng `id`; giao diện hiển thị `code`. Tìm kiếm nhận cả hai.

## Phương án đã xem xét

- **Số tự tăng (`bigserial`):** gọn, dễ đọc. Nhưng lộ số lượng; không sinh được khi mất sóng; khó gộp dữ liệu nhiều công ty.
- **UUIDv4:** sinh ở đâu cũng được. Nhưng chỉ mục phân mảnh, không có thứ tự thời gian.
- **ULID hoặc Snowflake:** có thứ tự. Nhưng không phải chuẩn của PostgreSQL; UUIDv7 đã được chuẩn hoá (RFC 9562) và PostgreSQL 18 có sẵn hàm.

## Hệ quả

- Thư viện sinh UUIDv7 ở Java và TypeScript phải theo RFC 9562; kiểm thử thứ tự tăng dần.
- Thời điểm nằm trong UUIDv7; không dùng nó thay cho cột thời gian nghiệp vụ.
- Đếm mã hiển thị cần khoá dòng trong `code_counters`, tránh hai đơn cùng mã khi tạo đồng thời.

## Xem lại khi

- Không có dấu hiệu cần xem lại trong giai đoạn 1–3.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
