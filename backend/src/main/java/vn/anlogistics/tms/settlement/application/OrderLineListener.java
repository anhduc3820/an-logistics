package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.events.order.OrderCompleted;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nghe {@code OrderCompleted} và {@code OrderCancelled} để dựng dòng bảng kê (RPT-01, BR-23, Đ-07, Đ-31). */
@Component
class OrderLineListener {

    static final String ORDER_COMPLETED = "settlement.order-completed";
    static final String ORDER_CANCELLED = "settlement.order-cancelled";

    private final ProcessedEventRegistry processedEvents;
    private final StatementStore store;
    private final SettlementLineMaterializer materializer;
    private final Clock clock;

    OrderLineListener(
            ProcessedEventRegistry processedEvents,
            StatementStore store,
            SettlementLineMaterializer materializer,
            Clock clock) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.materializer = materializer;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCompleted event) {
        if (!processedEvents.firstTime(ORDER_COMPLETED, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        store.saveOrderCompleted(event, Instant.now(clock));
        materializer.materializeOrder(event.companyId(), event.orderId(), event);
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCancelled event) {
        if (!processedEvents.firstTime(ORDER_CANCELLED, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        store.saveOrderCancelled(
                event.companyId(), event.orderId(), event.reasonCode(), event.lateCancel(), Instant.now(clock));
        materializer.materializeOrder(event.companyId(), event.orderId(), event);
    }
}
