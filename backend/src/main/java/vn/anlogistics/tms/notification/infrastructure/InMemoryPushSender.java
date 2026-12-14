package vn.anlogistics.tms.notification.infrastructure;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.notification.application.PushSender;

/**
 * Bản giả: giữ lại vài thông báo gần nhất trong bộ nhớ, không gửi đi đâu. Chỉ cho kiểm thử và chạy cục bộ.
 */
@Component
@ConditionalOnProperty(name = "tms.push.sender", havingValue = "memory")
class InMemoryPushSender implements PushSender {

    private static final int KEPT = 100;

    private final Deque<PushMessage> recent = new ArrayDeque<>();

    @Override
    public synchronized PushResult send(IdentityApi.PushSubscription to, PushMessage message, Delivery delivery) {
        recent.addLast(message);
        if (recent.size() > KEPT) {
            recent.removeFirst();
        }
        return PushResult.SENT;
    }

    synchronized List<PushMessage> recent() {
        return List.copyOf(recent);
    }
}
