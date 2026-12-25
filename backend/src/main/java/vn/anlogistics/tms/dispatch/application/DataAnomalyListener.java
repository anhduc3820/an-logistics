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
import vn.anlogistics.tms.shared.events.reporting.ConsistencyIssueFound;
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

    /** Mỗi kiểm tra và mỗi bản ghi lệch có một việc đang mở; đóng mà chưa sửa thì đêm sau mở lại (Đ-74). */
    @SystemOnly
    @ApplicationModuleListener
    void on(ConsistencyIssueFound event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        String title = titleOf(event.check());
        var alert = new WorkItemStore.NewAlert(
                ids.newId(),
                event.companyId(),
                "DATA_ANOMALY",
                "NORMAL",
                title,
                event.tripId(),
                null,
                event.orderId(),
                "Consistency." + event.check(),
                event.entityId(),
                null);
        if (store.openOnce(alert, Instant.now(clock))) {
            events.publishEvent(new AuditRecord(
                    event.companyId(), "WORK_ITEM_OPENED", "WorkItem", alert.id(), null, title, null, null));
        }
    }

    private static String titleOf(String check) {
        return switch (check) {
            case "pending_tasks" -> "Chuyến đã kết thúc mà còn việc chưa làm";
            case "cancelled_orders" -> "Đơn đã huỷ mà còn việc trên chuyến";
            case "lost_orders" -> "Đơn chưa xong mà không ở chuyến nào, cũng không trong danh sách chờ";
            case "trip_km" -> "Số km của chuyến lệch giữa điều phối và bảng kê";
            case "shared_resources" -> "Hai chuyến trùng giờ, chung xe hoặc tài xế mà chưa ai xác nhận";
            default -> "Dữ liệu lệch giữa các phần của hệ thống";
        };
    }
}
