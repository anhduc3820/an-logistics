package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.infrastructure.NotificationStore;
import vn.anlogistics.tms.shared.IdGenerator;

/** Ghi một thông báo cho một người, trong giao dịch của nơi nhận sự kiện. */
@Component
class Notifier {

    enum Priority {
        NORMAL,
        HIGH,
        CRITICAL
    }

    /** @param title không được chứa dữ liệu cá nhân hay địa chỉ (tab 5 § Thông báo đẩy) */
    record Message(
            UUID companyId, UUID userId, String type, Priority priority, String title, String refType, UUID refId) {

        static Message aboutTrip(
                UUID companyId, UUID userId, String type, Priority priority, String title, UUID tripId) {
            return new Message(companyId, userId, type, priority, title, "Trip", tripId);
        }
    }

    private final NotificationStore store;
    private final IdGenerator ids;
    private final Clock clock;

    private final ApplicationEventPublisher events;

    Notifier(NotificationStore store, IdGenerator ids, Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        this.store = store;
        this.ids = ids;
        this.clock = clock;
    }

    void notify(Message message) {
        UUID id = ids.newId();
        store.insert(
                id,
                message.companyId(),
                message.userId(),
                message.type(),
                message.priority().name(),
                message.title(),
                message.refType(),
                message.refId(),
                Instant.now(clock));
        events.publishEvent(new PushRequested(
                id,
                message.companyId(),
                message.userId(),
                message.type(),
                message.refType().equals("Trip") ? message.refId() : null,
                message.title(),
                message.priority() != Priority.NORMAL));
    }
}
