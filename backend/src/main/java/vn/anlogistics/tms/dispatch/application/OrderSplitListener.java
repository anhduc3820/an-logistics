package vn.anlogistics.tms.dispatch.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderSplit;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Đơn cha đã tách không được nằm trên chuyến (BR-03). Bình thường đơn đã vào chuyến không tách được; nơi này chặn
 * khe hở khi {@code StopTaskChanged} chưa tới {@code order} (Đ-37).
 */
@Component
class OrderSplitListener {

    static final String LISTENER_NAME = "dispatch.order-split";

    private final ProcessedEventRegistry processedEvents;
    private final TripOrderChanges changes;

    OrderSplitListener(ProcessedEventRegistry processedEvents, TripOrderChanges changes) {
        this.processedEvents = processedEvents;
        this.changes = changes;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderSplit event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            changes.apply(event.companyId(), event.parentOrderId(), task -> true);
        }
    }
}
