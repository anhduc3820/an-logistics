package vn.anlogistics.tms.notification.infrastructure;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.application.OutboundMessageSender;

/** Bản giả: giữ vài thư gần nhất trong bộ nhớ, không gửi đi đâu. Chỉ cho kiểm thử và chạy cục bộ. */
@Component
@ConditionalOnProperty(name = "tms.mail.sender", havingValue = "memory")
public class InMemoryMailSender implements OutboundMessageSender {

    private static final int KEPT = 100;

    private final Deque<Message> recent = new ArrayDeque<>();

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public synchronized Result send(Message message) {
        recent.addLast(message);
        if (recent.size() > KEPT) {
            recent.removeFirst();
        }
        return new Result.Sent();
    }

    public synchronized List<Message> recent() {
        return List.copyOf(recent);
    }
}
