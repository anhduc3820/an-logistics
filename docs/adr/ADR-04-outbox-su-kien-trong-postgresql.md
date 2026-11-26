# ADR-04: Sự kiện nghiệp vụ qua outbox trong PostgreSQL, không dùng message broker

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27). Thay thế một phần bởi **ADR-24** (vị trí của record sự kiện)
- **Thay thế:** –
- **Liên quan:** ADR-01, ADR-03, ADR-20 (Redis pub/sub chỉ cho tin gợi ý), ADR-22 · Đ-07, Đ-08, Đ-24 · tab 1, tab 4

## Bối cảnh

- Các phân hệ giao tiếp chủ yếu bằng sự kiện (ADR-01). Nhiều sự kiện quyết định tiền: `OrderCompleted`, `StopTaskCompleted`, `TripCompleted`, `BillableFactsRecorded` dựng dòng bảng kê. Mất một sự kiện là sai bảng kê.
- Nếu ghi dữ liệu xong mới gửi sự kiện thì có thể ghi thành công mà không gửi được, hoặc gửi mà giao dịch rollback.
- Thêm Kafka hoặc RabbitMQ là thêm một hệ thống phải chạy, sao lưu, giám sát, trong khi lưu lượng chỉ vài nghìn sự kiện mỗi ngày.

## Quyết định

- Dùng **event publication registry của Spring Modulith** (bảng `shared.event_publication`):
  - sự kiện được ghi **cùng giao dịch** với thay đổi dữ liệu;
  - sau khi commit thì phát cho nơi nhận;
  - nơi nhận xử lý xong thì đánh dấu hoàn tất.
- Nơi nhận dùng `@ApplicationModuleListener` (bất đồng bộ, giao dịch riêng) và phải **idempotent**: phát lại cùng sự kiện không tạo dữ liệu trùng.
- Việc nền 1 phút phát lại sự kiện thất bại hoặc bị treo. Bản ghi hoàn tất xoá sau 30 ngày.
- Sự kiện là `record` bất biến trong `events/` của phân hệ phát, tên ở thì quá khứ. Mặc định mang ít dữ liệu; ngoại lệ có chủ đích theo ADR-22.

  > Thay bởi ADR-24: sự kiện giữa phân hệ nằm trong `shared.events.<phân hệ phát>`, để chiều nghe không tạo vòng phụ thuộc.
- **Redis pub/sub (ADR-20) không thay outbox.** Nó chỉ chở tin gợi ý (làm mới SSE, nạp lại chính sách Casbin), mất tin cũng không sai dữ liệu. Sự kiện nghiệp vụ luôn đi qua outbox.

## Phương án đã xem xét

- **Kafka, RabbitMQ ngay từ đầu:** mạnh, phát được ra ngoài. Nhưng thêm hệ thống phải vận hành; vẫn cần outbox để không mất sự kiện khi ghi.
- **Amazon SQS ngay từ đầu:** không phải tự vận hành. Nhưng vẫn cần outbox; thêm độ trễ và chi phí; khó kiểm thử cục bộ hơn.
- **Gọi trực tiếp đồng bộ giữa phân hệ:** đơn giản. Nhưng làm phân hệ dính chặt nhau, và lỗi ở nơi nhận làm hỏng giao dịch của nơi phát.
- **`@TransactionalEventListener` không có registry:** ít bảng. Nhưng máy chủ dừng giữa chừng là mất sự kiện.

## Hệ quả

- Cảnh báo khi có bản ghi `FAILED` quá 10 phút (tab 8).
- Mỗi nơi nhận có kiểm thử phát lại hai lần (idempotent) và kiểm thử Modulith `Scenario`.
- Đổi cấu trúc sự kiện mang dữ liệu (ADR-22) phải tăng `schemaVersion` và giữ nơi nhận đọc được bản cũ cho tới khi hàng chờ hết.
- Sự kiện chỉ đi trong một tiến trình; nhiều máy chủ (mức C) thì máy nào ghi thì máy đó phát.

## Xem lại khi

- Cần gửi sự kiện ra ngoài hệ thống (SMS, webhook, dịch vụ tách riêng): bật externalization của Modulith sang Amazon SQS (`@Externalized`), vẫn giữ outbox.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: thêm sự kiện mang đủ dữ liệu cho `settlement` và các sự kiện mới giữa phân hệ (Đ-07, Đ-08, Đ-24, ADR-22); làm rõ vai trò của Redis pub/sub (ADR-20).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
- 2026-11-27: sự kiện giữa phân hệ chuyển vào `shared.events.<phân hệ phát>` (ADR-24).
