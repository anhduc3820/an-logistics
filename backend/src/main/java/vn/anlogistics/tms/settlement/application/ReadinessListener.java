package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.infrastructure.PeriodReadinessStore;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionRejected;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionRequested;
import vn.anlogistics.tms.shared.events.execution.DataAnomalyDetected;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Theo dõi việc còn dở để báo trước khi chốt kỳ (BR-24, Đ-71). Mọi lệnh ghi ở đây chạy lại vẫn ra cùng kết quả nên không
 * cần sổ sự kiện đã xử lý. {@code CorrectionApplied} do {@link TripLineListener} ghi, trong cùng giao dịch với dòng.
 */
@Component
class ReadinessListener {

    private final PeriodReadinessStore store;
    private final Clock clock;

    ReadinessListener(PeriodReadinessStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(CorrectionRequested event) {
        store.saveCorrectionState(
                event.companyId(),
                event.correctionId(),
                event.tripId(),
                event.field(),
                event.occurredAt(),
                "PENDING",
                Instant.now(clock));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(CorrectionRejected event) {
        store.saveCorrectionState(
                event.companyId(), event.correctionId(), event.tripId(), null, null, "REJECTED", Instant.now(clock));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderStatusChanged event) {
        store.saveOrderStatus(
                event.companyId(), event.orderId(), event.toStatus(), event.occurredAt(), Instant.now(clock));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(DataAnomalyDetected event) {
        if (event.tripId() != null) {
            store.addTripAnomaly(event.companyId(), event.tripId(), event.anomalyCode(), Instant.now(clock));
        }
    }
}
