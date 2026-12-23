package vn.anlogistics.tms.execution.application;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.execution.infrastructure.UndeliveredEventStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventResolved;

/**
 * Sự kiện đã bàn giao cho văn phòng mà sau đó vẫn vào được {@code driver_events} thì không còn gì để xử lý (Đ-62). Gọi
 * trong chính giao dịch ghi sự kiện đó.
 */
@Component
class UndeliveredEventResolver {

    private final UndeliveredEventStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    UndeliveredEventResolver(UndeliveredEventStore store, IdGenerator ids, ApplicationEventPublisher events) {
        this.store = store;
        this.ids = ids;
        this.events = events;
    }

    void enteredByDriver(UUID companyId, UUID eventId, UUID driverUserId, Instant now) {
        entered(companyId, eventId, driverUserId, false, now);
    }

    void enteredByOffice(UUID companyId, UUID eventId, UUID officeUserId, Instant now) {
        entered(companyId, eventId, officeUserId, true, now);
    }

    private void entered(UUID companyId, UUID eventId, UUID actorId, boolean office, Instant now) {
        if (!store.markEntered(companyId, eventId, actorId, now)) {
            return;
        }
        events.publishEvent(new UndeliveredEventResolved(
                ids.newId(), now, companyId, eventId, "ENTERED", null, office ? actorId : null));
        events.publishEvent(new AuditRecord(
                companyId,
                "UNDELIVERED_EVENT_RESOLVED",
                "UndeliveredEvent",
                eventId,
                null,
                Map.of("resolution", "ENTERED"),
                null,
                null));
    }
}
