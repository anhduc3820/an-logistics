# ADR-16: Thư viện Web Push cho Java

- **Ngày:** 2026-11-25
- **Trạng thái:** Chờ thử nghiệm (chọn ở Đợt 0)
- **Thay thế:** –
- **Liên quan:** ADR-02, ADR-05, ADR-12 · Đ-19 · BR-29 · PLT-03 · tab 5, tab 6

## Bối cảnh

- Thông báo đẩy cho tài xế (chuyến mới, huỷ chuyến) và cho điều phối (SOS khi đang ở tab khác) đi qua Web Push: khoá VAPID (RFC 8292), nội dung mã hoá theo RFC 8291.
- Tự viết phần mã hoá dễ sai. Thư viện Java cho việc này đều nhỏ, ít người duy trì; tình trạng bảo trì phải kiểm lúc chọn.
- Phải chạy được trên Java 25 / Spring Boot 4 (ADR-02).

## Quyết định

- Phần gửi bọc trong interface `PushSender` của phân hệ `notification`; đổi thư viện chỉ sửa một lớp.
- Chọn ở Đợt 0 giữa hai ứng viên: `dev.blanke.webpush` và `zerodep-web-push-java`.
- Cách gửi không phụ thuộc thư viện:
  - gửi bất đồng bộ từ nơi nhận sự kiện;
  - `TTL` 1 giờ cho chuyến mới, 5 phút cho SOS; `Urgency: high` cho SOS và huỷ chuyến;
  - đăng ký trả `404/410` thì xoá khỏi `identity.push_subscriptions`;
  - nội dung không chứa dữ liệu cá nhân: `{type, tripId, title}`.

## Phương án đã xem xét

- **`dev.blanke.webpush`** và **`zerodep-web-push-java`:** hai ứng viên, so theo tiêu chí dưới.
- **Tự cài RFC 8291/8292:** không phụ thuộc. Nhưng dễ sai phần mã hoá; tốn công kiểm thử.
- **Dịch vụ đẩy bên thứ ba (Firebase Cloud Messaging, OneSignal):** ít mã. Nhưng phụ thuộc nhà cung cấp; với iPhone vẫn phải đi qua Web Push chuẩn; gửi dữ liệu ra ngoài.

## Tiêu chí chọn

Đặc tả chỉ ghi "theo tình trạng bảo trì". Các tiêu chí dưới là đề xuất, rà lại ở Đợt 0:
- Còn được duy trì: có bản phát hành hoặc commit trong 12 tháng gần nhất, xử lý issue bảo mật.
- Chạy được trên Java 25, không kéo theo phụ thuộc lỗi thời hoặc xung đột với Spring Boot 4.
- Hỗ trợ đủ RFC 8291 (`aes128gcm`) và VAPID; đặt được `TTL`, `Urgency`.
- Giấy phép tương thích dùng thương mại.
- Gửi thử thành công tới Chrome Android và Safari iOS 16.4+ đã cài vào màn hình chính.

## Kết quả

Đã dùng trong mã (P20-T03, 2026-12-14): `com.zerodeplibs:zerodep-web-push-java` 2.1.5. Trạng thái vẫn là chờ thử nghiệm vì chưa gửi thử tới máy thật.

| Tiêu chí | Kết quả |
| --- | --- |
| Còn được duy trì | `dev.blanke.webpush` bị loại: kho `andreblanke/webpush-java` đã lưu trữ từ 2024-10-30 |
| Java 25 / Spring Boot 4 | Biên dịch và kiểm thử đơn vị xanh với JDK 25, Boot 4.1; không kéo theo phụ thuộc khi dùng `java.net.http` |
| RFC 8291, VAPID, `TTL`, `Urgency` | `WebPushSenderTest` kiểm header và nội dung không ở dạng rõ; chưa giải mã để kiểm, việc đó chờ gửi thử máy thật |
| Giấy phép | MIT |
| Gửi thử Chrome Android và Safari iOS 16.4+ | **Chưa làm**: cần `staging` và máy thật |

## Hệ quả

- Bản giả lập `PushSender` ghi vào bộ nhớ cho kiểm thử; nơi nhận phải idempotent khi sự kiện phát lại.
- Web Push không đảm bảo tới nơi, nên có BR-29 (báo điều phối gọi điện khi tài xế chưa xem chuyến sau 15 phút).
- Khoá VAPID lưu trong SSM; đổi khoá làm mất mọi đăng ký, phải có hướng dẫn trong tài liệu vận hành.

## Xem lại khi

- Thư viện được chọn ngừng duy trì hoặc có lỗ hổng chưa vá.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Chờ Đợt 0.
- 2026-11-26: SOS đẩy tới danh sách trực và leo thang (Đ-19).
