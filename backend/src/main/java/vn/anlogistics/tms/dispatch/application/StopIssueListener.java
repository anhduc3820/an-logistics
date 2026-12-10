package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-13, BR-06: mỗi ngoại lệ hoặc giao thất bại của tài xế tạo một việc cần xử lý {@code STOP_ISSUE}, chưa gán người
 * phụ trách (Đ-41). Idempotent theo mã sự kiện (Đ-31).
 */
@Component
class StopIssueListener {

    static final String LISTENER_NAME = "dispatch.stop-issue";

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    StopIssueListener(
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
    void on(StopIssueReported event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        Instant now = Instant.now(clock);
        var itemId = ids.newId();
        String title = event.issueType() == null
                ? "Việc tại điểm thất bại, cần xử lý"
                : "Ngoại lệ tại điểm: " + event.issueType();
        store.openStopIssue(itemId, event, title, now);
        events.publishEvent(
                new AuditRecord(event.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
    }
}
