package vn.anlogistics.tms.notification.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.notification.application.PushSender;

/** Chưa cấu hình Web Push: không gửi gì; tài xế vẫn thấy chuyến khi mở app (BR-29). */
@Component
@ConditionalOnProperty(name = "tms.push.sender", havingValue = "none", matchIfMissing = true)
class NoPushSender implements PushSender {

    @Override
    public PushResult send(IdentityApi.PushSubscription to, PushMessage message, Delivery delivery) {
        return PushResult.FAILED;
    }
}
