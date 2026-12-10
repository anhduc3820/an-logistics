package vn.anlogistics.tms.order.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.settlement.PeriodClosed;
import vn.anlogistics.tms.shared.events.settlement.PeriodReopened;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** BR-24, BR-25, Đ-43: khoá và mở khoá sửa đơn khi kỳ đối soát chốt hoặc được mở lại. */
@Component
class OrderPeriodLockListener {

    static final String PERIOD_CLOSED = "order.period-closed";
    static final String PERIOD_REOPENED = "order.period-reopened";

    private final ProcessedEventRegistry processedEvents;
    private final OrderStore store;

    OrderPeriodLockListener(ProcessedEventRegistry processedEvents, OrderStore store) {
        this.processedEvents = processedEvents;
        this.store = store;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodClosed event) {
        if (!processedEvents.firstTime(PERIOD_CLOSED, event.eventId())) {
            return;
        }
        store.lockOrdersForPeriod(event.companyId(), event.periodId(), event.orderIds());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodReopened event) {
        if (!processedEvents.firstTime(PERIOD_REOPENED, event.eventId())) {
            return;
        }
        store.unlockOrdersForPeriod(event.companyId(), event.periodId(), event.orderIds());
    }
}
