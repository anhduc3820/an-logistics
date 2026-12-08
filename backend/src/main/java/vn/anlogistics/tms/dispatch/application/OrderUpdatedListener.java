package vn.anlogistics.tms.dispatch.application;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Đơn đã vào chuyến bị sửa: tăng phiên bản giấy vận tải và báo tài xế (Đ-37). Việc còn trỏ tới điểm đã được hẹn lại
 * (hẹn lại lọt vào lúc {@code StopTaskChanged} chưa tới {@code order}) thì huỷ.
 */
@Component
class OrderUpdatedListener {

    static final String LISTENER_NAME = "dispatch.order-updated";

    private final ProcessedEventRegistry processedEvents;
    private final OrderApi orders;
    private final TripOrderChanges changes;

    OrderUpdatedListener(ProcessedEventRegistry processedEvents, OrderApi orders, TripOrderChanges changes) {
        this.processedEvents = processedEvents;
        this.orders = orders;
        this.changes = changes;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderUpdated event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var latestPoints = orders.dispatchViews(event.companyId(), List.of(event.orderId())).stream()
                .flatMap(o -> o.points().stream())
                .map(OrderApi.DispatchPoint::id)
                .collect(Collectors.toSet());
        changes.apply(event.companyId(), event.orderId(), task -> !latestPoints.contains(task.orderPointId()));
    }
}
