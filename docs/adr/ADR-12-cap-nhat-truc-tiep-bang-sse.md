# ADR-12: Cập nhật trực tiếp cho web điều phối bằng Server-Sent Events

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27). Thay thế một phần bởi **ADR-20**: cách chia sẻ tin giữa các máy chủ (Redis pub/sub thay cho `LISTEN/NOTIFY`)
- **Thay thế:** –
- **Liên quan:** ADR-04, ADR-08, ADR-20, ADR-23 (`anyOf`) · Đ-22, Đ-25 · tab 4

## Bối cảnh

- Màn hình điều phối và bản đồ đội xe cần thấy ngay: vị trí xe mới, chuyến đổi trạng thái, việc cần xử lý mới, SOS.
- Luồng chỉ đi một chiều, từ máy chủ tới trình duyệt. Thao tác của người dùng vẫn đi qua REST.
- Có ≤ 15 người dùng web cùng lúc; kết nối phải đi qua Caddy và (ở mức C) ALB mà không cần cấu hình đặc biệt.

## Quyết định

- Một kết nối `GET /api/v1/stream` (`text/event-stream`) khi mở màn hình bản đồ hoặc điều phối.
  - Quyền: `@RequiresPermission(anyOf = {MAP_VIEW, TRIP_READ})` (ADR-23).
  - Gửi `heartbeat` mỗi 25 giây.
  - Caddy đặt `flush_interval -1` cho `/api/*` để không đệm.
- **Tin chỉ là gợi ý làm mới:** giao diện nhận tin rồi tải lại dữ liệu qua API thường (TanStack Query `invalidateQueries`). Mất tin không làm sai dữ liệu, nên không cần `Last-Event-ID` hay lưu tin.
- Trình duyệt tự kết nối lại khi rớt (`EventSource`).
- **Giữa các máy chủ** *(thay bởi ADR-20)*: tin được phát qua Redis pub/sub kênh `tms:{env}:sse`, dùng ngay từ mức A, để máy nào đang giữ kết nối của người dùng cũng gửi được. Bản gốc dự định dùng `LISTEN/NOTIFY` của PostgreSQL khi lên mức C.

## Phương án đã xem xét

- **WebSocket:** hai chiều. Nhưng không cần chiều ngược lại; cần thêm giao thức trên WebSocket và cấu hình proxy; tự viết kết nối lại.
- **Hỏi lại định kỳ (polling) 5–10 giây:** đơn giản nhất. Nhưng trễ, tốn truy vấn, SOS tới chậm.
- **`LISTEN/NOTIFY` để chia sẻ tin giữa máy chủ** (bản gốc): không cần Redis. Đã thay bằng Redis khi chủ dự án chọn Redis làm kênh tin chung (ADR-20).

## Hệ quả

- Mỗi người dùng giữ một kết nối dài; virtual threads (ADR-02) giữ chi phí luồng thấp.
- SOS trên màn hình điều phối hiện qua SSE kèm âm thanh; ngoài màn hình thì qua Web Push (ADR-16).
- Ứng dụng tài xế không dùng SSE; nó đồng bộ bằng `GET /driver/trips?since=` (ADR-05).
- Kiểm thử tích hợp: hai máy chủ cùng Redis, phát ở máy A thì client nối máy B nhận được.

## Xem lại khi

- Cần đẩy dữ liệu nhiều chiều (ví dụ chat với tài xế), hoặc số kết nối vượt vài trăm.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: chia sẻ tin giữa máy chủ chuyển sang Redis pub/sub từ mức A (ADR-20, Đ-22); quyền `/stream` dùng `anyOf` (Đ-25, ADR-23).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
