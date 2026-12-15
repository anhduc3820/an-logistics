package vn.anlogistics.tms.notification.application;

import java.time.Duration;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.identity.IdentityApi;

/**
 * Cổng gửi thông báo đẩy (tab 6 § Web Push). Bản gửi thật là {@code WebPushSender} (ADR-16); đổi thư viện chỉ sửa một lớp.
 */
public interface PushSender {

    /** Nội dung chỉ gồm ba trường này: không dữ liệu cá nhân, không địa chỉ (tab 5 § Thông báo đẩy). */
    record PushMessage(String type, @Nullable UUID tripId, String title) {}

    /** @param urgent gửi với {@code Urgency: high} */
    record Delivery(boolean urgent, Duration ttl) {}

    enum PushResult {
        SENT,
        /** Nhà cung cấp trả 404 hoặc 410: đăng ký không còn, phải xoá. */
        GONE,
        FAILED
    }

    /** Bản gửi này lo kênh nào; bản giả lo mọi kênh (Đ-55). */
    default boolean supports(IdentityApi.PushChannel channel) {
        return true;
    }

    PushResult send(IdentityApi.PushSubscription to, PushMessage message, Delivery delivery);
}
