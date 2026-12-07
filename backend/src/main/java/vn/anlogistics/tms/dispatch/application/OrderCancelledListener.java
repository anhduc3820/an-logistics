package vn.anlogistics.tms.dispatch.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Đơn bị huỷ: huỷ việc tại điểm còn chờ và báo tài xế (tab 4 § Sự kiện nghiệp vụ). */
@Component
class OrderCancelledListener {

    static final String LISTENER_NAME = "dispatch.order-cancelled";

    private final ProcessedEventRegistry processedEvents;
    private final TripOrderChanges changes;

    OrderCancelledListener(ProcessedEventRegistry processedEvents, TripOrderChanges changes) {
        this.processedEvents = processedEvents;
        this.changes = changes;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCancelled event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            changes.apply(event.companyId(), event.orderId(), task -> true);
        }
    }
}
