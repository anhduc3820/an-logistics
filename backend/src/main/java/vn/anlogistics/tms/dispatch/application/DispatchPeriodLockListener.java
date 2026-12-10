package vn.anlogistics.tms.dispatch.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.settlement.PeriodClosed;
import vn.anlogistics.tms.shared.events.settlement.PeriodReopened;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-24, BR-25, Đ-43: khoá và mở khoá sửa chuyến khi kỳ đối soát chốt hoặc được mở lại.
 * Một chuyến ghép đơn nhiều khách có thể thuộc nhiều kỳ; mở một kỳ chỉ bỏ đúng {@code periodId} đó.
 */
@Component
class DispatchPeriodLockListener {

    static final String PERIOD_CLOSED = "dispatch.period-closed";
    static final String PERIOD_REOPENED = "dispatch.period-reopened";

    private final ProcessedEventRegistry processedEvents;
    private final TripStore store;

    DispatchPeriodLockListener(ProcessedEventRegistry processedEvents, TripStore store) {
        this.processedEvents = processedEvents;
        this.store = store;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodClosed event) {
        if (!processedEvents.firstTime(PERIOD_CLOSED, event.eventId())) {
            return;
        }
        store.lockTripsForPeriod(event.companyId(), event.periodId(), event.tripIds());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodReopened event) {
        if (!processedEvents.firstTime(PERIOD_REOPENED, event.eventId())) {
            return;
        }
        store.unlockTripsForPeriod(event.companyId(), event.periodId(), event.tripIds());
    }
}
