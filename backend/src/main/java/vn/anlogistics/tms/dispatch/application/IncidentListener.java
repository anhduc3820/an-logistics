package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.IncidentReported;
import vn.anlogistics.tms.shared.events.execution.SosRaised;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Sự cố ({@code HIGH}) và SOS ({@code CRITICAL}) tạo việc cần xử lý chưa có người nhận (Đ-19, Đ-41). */
@Component
class IncidentListener {

    private static final String LISTENER_NAME = "dispatch.incidents";

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    IncidentListener(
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
    void on(IncidentReported event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            open(
                    event.companyId(),
                    "INCIDENT",
                    "HIGH",
                    "Tài xế báo sự cố",
                    event.tripId(),
                    event.incidentId(),
                    event.driverUserId());
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(SosRaised event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            open(
                    event.companyId(),
                    "SOS",
                    "CRITICAL",
                    title(event),
                    event.tripId(),
                    event.incidentId(),
                    event.driverUserId());
        }
    }

    /** Không nói tài xế hết ca: chuyến có thể đã bắt đầu trên máy mà máy chủ chưa nhận được. */
    private static String title(SosRaised event) {
        String title = UndeliveredEventListener.sosTitle(event.pressedAt());
        return Boolean.TRUE.equals(event.outsideShift()) ? title + " (hệ thống không có ca đang mở)" : title;
    }

    private void open(
            UUID companyId,
            String type,
            String severity,
            String title,
            @Nullable UUID tripId,
            UUID incidentId,
            UUID driverUserId) {
        UUID itemId = ids.newId();
        store.openIncident(
                itemId, companyId, type, severity, title, tripId, incidentId, driverUserId, Instant.now(clock));
        events.publishEvent(
                new AuditRecord(companyId, "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
    }
}
