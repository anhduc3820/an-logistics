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
import vn.anlogistics.tms.shared.events.execution.DataAnomalyDetected;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** BR-14, BR-17: dữ liệu bất thường tạo việc cần xử lý {@code DATA_ANOMALY}. */
@Component
class DataAnomalyListener {

    private static final String LISTENER_NAME = "dispatch.data-anomaly";

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DataAnomalyListener(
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
    void on(DataAnomalyDetected event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        UUID itemId = ids.newId();
        store.openDataAnomaly(itemId, event, event.detail(), Instant.now(clock));
        events.publishEvent(new AuditRecord(
                event.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, event.detail(), null, null));
    }
}
