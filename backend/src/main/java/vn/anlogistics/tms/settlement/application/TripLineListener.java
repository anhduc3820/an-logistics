package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.infrastructure.PeriodReadinessStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionApplied;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nghe {@code StopTaskCompleted}, {@code TripCompleted} và {@code CorrectionApplied} để ghép mốc giờ, xe, bằng chứng và cờ {@code backfilled}, {@code edited} (Đ-07, Đ-08). */
@Component
class TripLineListener {

    static final String STOP_TASK_COMPLETED = "settlement.stop-task-completed";
    static final String TRIP_COMPLETED = "settlement.trip-completed";
    static final String CORRECTION_APPLIED = "settlement.correction-applied";

    private final ProcessedEventRegistry processedEvents;
    private final StatementStore store;
    private final PeriodReadinessStore readiness;
    private final SettlementLineMaterializer materializer;
    private final Clock clock;

    TripLineListener(
            ProcessedEventRegistry processedEvents,
            StatementStore store,
            PeriodReadinessStore readiness,
            SettlementLineMaterializer materializer,
            Clock clock) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.readiness = readiness;
        this.materializer = materializer;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopTaskCompleted event) {
        if (!processedEvents.firstTime(STOP_TASK_COMPLETED, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        store.addStopTaskCompleted(event, Instant.now(clock));
        materializer.materializeOrder(event.companyId(), event.orderId(), event);
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripCompleted event) {
        if (!processedEvents.firstTime(TRIP_COMPLETED, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        store.saveTripCompleted(event, Instant.now(clock));
        materializer.materializeOrdersOfTrip(event.companyId(), event.tripId(), event);
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(CorrectionApplied event) {
        if (!processedEvents.firstTime(CORRECTION_APPLIED, event.eventId())) {
            return;
        }
        store.lockCompany(event.companyId());
        Instant now = Instant.now(clock);
        readiness.saveCorrectionState(
                event.companyId(), event.correctionId(), event.tripId(), event.field(), null, "APPLIED", now);
        store.markTripEdited(event.companyId(), event.tripId(), now);
        if (event.stopId() != null && !"HANDLED_BY".equals(event.field())) {
            Instant correctedInstant = Instant.parse(event.newValue());
            for (var orderId : store.findOrderIdsByTrip(event.companyId(), event.tripId())) {
                store.applyStopTimestampCorrection(
                        event.companyId(), orderId, event.stopId(), event.field(), correctedInstant, now);
            }
        }
        materializer.materializeOrdersOfTrip(event.companyId(), event.tripId(), event);
    }
}
