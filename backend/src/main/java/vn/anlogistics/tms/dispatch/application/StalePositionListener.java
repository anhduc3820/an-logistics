package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.tracking.VehiclePositionStale;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Xe mất tín hiệu khi đang chạy chuyến: việc cần xử lý {@code DATA_ANOMALY} (tab 6, Đ-24). */
@Component
class StalePositionListener {

    private static final String LISTENER_NAME = "dispatch.stale-position";

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    StalePositionListener(
            ProcessedEventRegistry processedEvents,
            WorkItemStore store,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(VehiclePositionStale event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        UUID itemId = ids.newId();
        String title = "Xe đang chạy chuyến mất tín hiệu vị trí";
        store.openStalePosition(itemId, event.companyId(), event.tripId(), title, Instant.now(clock));
        events.publishEvent(
                new AuditRecord(event.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
    }
}
