package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nghe {@code StopTaskCompleted} và {@code TripCompleted} để ghép mốc giờ, xe, bằng chứng và cờ {@code backfilled} (Đ-07, Đ-08). */
@Component
class TripLineListener {

    static final String STOP_TASK_COMPLETED = "settlement.stop-task-completed";
    static final String TRIP_COMPLETED = "settlement.trip-completed";

    private final ProcessedEventRegistry processedEvents;
    private final StatementStore store;
    private final SettlementLineMaterializer materializer;
    private final Clock clock;

    TripLineListener(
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
    void on(StopTaskCompleted event) {
        if (!processedEvents.firstTime(STOP_TASK_COMPLETED, event.eventId())) {
            return;
        }
        store.addStopTaskCompleted(event, Instant.now(clock));
        materializer.materializeOrder(event.companyId(), event.orderId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripCompleted event) {
        if (!processedEvents.firstTime(TRIP_COMPLETED, event.eventId())) {
            return;
        }
        store.saveTripCompleted(event, Instant.now(clock));
        materializer.materializeOrdersOfTrip(event.companyId(), event.tripId());
    }
}
