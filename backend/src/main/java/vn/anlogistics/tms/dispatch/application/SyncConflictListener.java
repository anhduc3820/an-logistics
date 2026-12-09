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
import vn.anlogistics.tms.shared.events.execution.SyncConflictDetected;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-16: thao tác của tài xế đến cho điểm hoặc việc điều phối đã huỷ, chuyển hoặc đổi. {@code execution} đã ghi sự
 * kiện và giữ kết quả của tài xế; ở đây chỉ tạo việc cần xử lý {@code SYNC_CONFLICT} để điều phối quyết định. Idempotent
 * theo mã sự kiện (Đ-31).
 */
@Component
class SyncConflictListener {

    static final String LISTENER_NAME = "dispatch.sync-conflict";

    private final ProcessedEventRegistry processedEvents;
    private final WorkItemStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    SyncConflictListener(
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
    void on(SyncConflictDetected event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        Instant now = Instant.now(clock);
        var itemId = ids.newId();
        String title = "Tài xế gửi thao tác " + event.eventType() + " cho chuyến đã đổi, cần kiểm tra";
        store.openSyncConflict(itemId, event, title, now);
        events.publishEvent(
                new AuditRecord(event.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
    }
}
