# ADR-06: Thao tác tài xế là sự kiện chỉ ghi thêm, mã UUIDv7 do máy tạo, xử lý idempotent

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-05, ADR-14 · Đ-02, Đ-03 · BR-15, BR-16, BR-17 · tab 2, tab 5

## Bối cảnh

- Ứng dụng tài xế gửi lại nhiều lần khi mạng chập chờn (ADR-05). Máy chủ phải nhận một lần duy nhất.
- Trong lúc tài xế mất sóng, điều phối có thể đổi chuyến (thêm điểm, huỷ, đổi thứ tự). Khi sóng trở lại, việc tài xế đã làm ngoài thực tế vẫn phải được ghi nhận, không bị từ chối vì "trạng thái đã đổi".
- Đối soát và tranh chấp với khách cần lịch sử đầy đủ: ai làm gì, lúc nào, ở đâu, giờ trên máy và giờ máy chủ nhận.

## Quyết định

- Mỗi thao tác của tài xế là một **`DriverEvent` bất biến**:
  - `eventId` là **UUIDv7 do điện thoại sinh**, đồng thời là khoá chính của `execution.driver_events`;
  - kèm `deviceTime`, vị trí (nếu có đồng ý) và nội dung theo loại sự kiện.
- **Chỉ ghi thêm:** không bao giờ `UPDATE` hay `DELETE` bảng `driver_events`. Trạng thái điểm dừng và chuyến được **tính từ** các sự kiện.
- **Idempotent theo `eventId`** (BR-15): gửi lại cùng mã thì trả kết quả cũ, không ghi lần hai.
- Lô ≤ 50 sự kiện, đúng thứ tự `deviceTime`. Mỗi sự kiện xử lý trong giao dịch riêng và có kết quả riêng.
- **Năm kết quả:** `APPLIED`, `APPLIED_WITH_FLAGS`, `DUPLICATE`, `CONFLICT`, `REJECTED`.
  - Chỉ `APPLIED`, `APPLIED_WITH_FLAGS`, `CONFLICT` được lưu trong `driver_events`.
  - `DUPLICATE` và `REJECTED` chỉ có trong phản hồi. Nhờ vậy sự kiện bị từ chối vì lỗi ứng dụng gửi lại sau khi sửa vẫn được xử lý (Đ-02).
- **Xung đột không ghi đè** (BR-16): sự kiện hợp lệ luôn được ghi; nếu vênh với thay đổi của điều phối thì tạo `WorkItem` để người xử lý.
- Giờ máy lệch nhiều so với giờ máy chủ thì gắn cờ `clock_skew`, không từ chối (BR-17).

## Phương án đã xem xét

- **Ứng dụng cập nhật trạng thái trực tiếp** (`PATCH /stops/{id}`): đơn giản. Nhưng gửi lại dễ ghi trùng hoặc ghi đè; mất lịch sử; thay đổi của điều phối và tài xế đè lên nhau.
- **Khoá chống gửi trùng theo header `Idempotency-Key` cho từng request:** dùng được cho API thường. Nhưng một lô có nhiều thao tác; khoá theo request không cho biết từng thao tác đã nhận hay chưa.
- **"Lần ghi sau thắng" (last write wins):** dễ làm. Nhưng làm mất việc tài xế đã làm khi điều phối sửa trong lúc mất sóng.

## Hệ quả

- Máy trạng thái của điểm dừng và chuyến phải tính lại được từ chuỗi sự kiện. Kiểm thử bằng jqwik: sinh ngẫu nhiên thứ tự, trùng lặp, mất sóng; kết quả phải giống nhau.
- Bảng `driver_events` tăng liên tục; quy định thời hạn lưu ở tab 7. Toạ độ tại thao tác không nằm trong `driver_events` mà ở `execution.event_locations` (phân vùng tháng, giữ 24 tháng), để xoá được theo hạn mà không sửa bảng bất biến (Đ-29).
- Nhập bù của điều phối (`/trips/{id}/backfill-events`) dùng cùng định dạng sự kiện, thuộc phân hệ `execution` (Đ-24).
- Theo dõi tỷ lệ `REJECTED` bằng Micrometer (không có trong cơ sở dữ liệu), cảnh báo khi > 1% trong 1 giờ.

## Xem lại khi

- Không có dấu hiệu cần xem lại trong giai đoạn 1–3.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: `DUPLICATE` và `REJECTED` không lưu vào `driver_events`; OpenAPI tách `DriverEventStoredResult` và `DriverEventBatchResult` (Đ-02).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
- 2026-11-27: toạ độ tách sang `execution.event_locations`, giữ 24 tháng cùng ảnh (Đ-29, chủ dự án chọn); thêm `driver_user_id` (Đ-27, Đ-29).
