package vn.anlogistics.tms.shared.infrastructure;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SseMessage.Type;
import vn.anlogistics.tms.shared.SsePublisher;
import vn.anlogistics.tms.shared.SseSubscriptions;

/**
 * Trung tâm luồng cập nhật trực tiếp (ADR-12, ADR-20). Tin được phát sau commit lên kênh Redis; mọi máy (kể cả máy
 * phát) nhận tin qua {@link #deliver} rồi gửi cho các kết nối của mình. Redis hỏng thì máy phát vẫn gửi cho kết nối
 * của chính nó và bỏ qua lỗi: tin chỉ là gợi ý làm mới, giao diện luôn tải lại qua API.
 */
final class SseHub implements SsePublisher, SseSubscriptions {

    static final Duration EMITTER_TIMEOUT = Duration.ofMinutes(30); // EventSource tự nối lại

    private static final Logger log = LoggerFactory.getLogger(SseHub.class);

    /** Đường phát tin sang các máy; cài bằng Redis pub/sub. */
    @FunctionalInterface
    interface Transport {
        void publish(String payload);
    }

    /** Nơi nhận một kết nối; {@code false} nghĩa là kết nối đã đóng. */
    @FunctionalInterface
    interface Sink {
        boolean send(SseMessage message);
    }

    private record Subscriber(UUID companyId, Set<Type> types, Sink sink) {}

    private final Transport transport;
    private final JsonMapper json;
    private final Set<Subscriber> subscribers = ConcurrentHashMap.newKeySet();

    SseHub(Transport transport, JsonMapper json) {
        this.transport = transport;
        this.json = json;
    }

    @Override
    public void publishAfterCommit(SseMessage message) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publishNow(message);
                }
            });
        } else {
            publishNow(message);
        }
    }

    private void publishNow(SseMessage message) {
        try {
            transport.publish(json.writeValueAsString(
                    new Wire(message.companyId().toString(), message.type().name(), message.data())));
        } catch (RuntimeException e) {
            log.warn("Could not publish a live update through the message channel; delivering locally only", e);
            dispatchLocal(message);
        }
    }

    /** Nhận tin từ kênh Redis (cả tin của chính máy này). */
    void deliver(String payload) {
        try {
            var wire = json.readValue(payload, Wire.class);
            dispatchLocal(new SseMessage(UUID.fromString(wire.companyId()), Type.valueOf(wire.type()), wire.data()));
        } catch (RuntimeException e) {
            log.warn("Ignoring a malformed live update message", e);
        }
    }

    private void dispatchLocal(SseMessage message) {
        for (var subscriber : subscribers) {
            if (subscriber.companyId().equals(message.companyId())
                    && subscriber.types().contains(message.type())) {
                send(subscriber, message);
            }
        }
    }

    @Override
    public void heartbeat() {
        for (var subscriber : subscribers) {
            send(subscriber, new SseMessage(subscriber.companyId(), Type.HEARTBEAT, Map.of()));
        }
    }

    private void send(Subscriber subscriber, SseMessage message) {
        boolean open;
        try {
            open = subscriber.sink().send(message);
        } catch (RuntimeException e) {
            open = false;
        }
        if (!open) {
            subscribers.remove(subscriber);
        }
    }

    void subscribe(UUID companyId, Set<Type> types, Sink sink) {
        subscribers.add(new Subscriber(companyId, Set.copyOf(types), sink));
    }

    int subscriberCount() {
        return subscribers.size();
    }

    @Override
    public SseEmitter open(UUID companyId, Set<Type> types) {
        var emitter = new SseEmitter(EMITTER_TIMEOUT.toMillis());
        var subscriber = new Subscriber(companyId, Set.copyOf(types), new EmitterSink(emitter));
        subscribers.add(subscriber);
        Runnable remove = () -> subscribers.remove(subscriber);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        send(subscriber, new SseMessage(companyId, Type.HEARTBEAT, Map.of())); // mở luồng ngay, báo "đã nối"
        return emitter;
    }

    private final class EmitterSink implements Sink {
        private final SseEmitter emitter;

        EmitterSink(SseEmitter emitter) {
            this.emitter = emitter;
        }

        @Override
        public boolean send(SseMessage message) {
            try {
                synchronized (emitter) { // heartbeat và tin nghiệp vụ có thể tới cùng lúc
                    emitter.send(SseEmitter.event()
                            .name(message.type().eventName())
                            .data(json.writeValueAsString(message.data())));
                }
                return true;
            } catch (IOException | IllegalStateException e) {
                return false;
            }
        }
    }

    private record Wire(String companyId, String type, Map<String, Object> data) {}
}
