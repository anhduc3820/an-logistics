package vn.anlogistics.tms.notification.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.application.OutboundMessageSender;

/** Chưa cấu hình gửi email: không gửi gì, tin ghi nhận {@code FAILED} với mã {@code NOT_CONFIGURED}. */
@Component
@ConditionalOnProperty(name = "tms.mail.sender", havingValue = "none", matchIfMissing = true)
class NoMailSender implements OutboundMessageSender {

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public Result send(Message message) {
        return new Result.Failed("NOT_CONFIGURED");
    }
}
