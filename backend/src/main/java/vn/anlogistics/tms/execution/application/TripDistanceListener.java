package vn.anlogistics.tms.execution.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.execution.domain.BillableFactsCalculator;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.DataAnomalyDetected;
import vn.anlogistics.tms.shared.events.tracking.TripDistanceMeasured;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Có quãng đường thì tính dữ kiện phát sinh của chuyến và kiểm đồng hồ (DRV-07, BR-14). */
@Component
class TripDistanceListener {

    private static final String LISTENER_NAME = "execution.trip-distance";

    private final ProcessedEventRegistry processedEvents;
    private final BillableFactsRecorder recorder;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TripDistanceListener(
            ProcessedEventRegistry processedEvents,
            BillableFactsRecorder recorder,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.recorder = recorder;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripDistanceMeasured event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var measured = new BillableFactsCalculator.Distance(event.totalKm(), km(event, true), km(event, false));
        recorder.record(event.companyId(), event.tripId(), event.eventId(), measured, false)
                .ifPresent(recorded -> warnAboutOdometer(event, recorded));
    }

    private void warnAboutOdometer(TripDistanceMeasured event, BillableFactsRecorder.Recorded recorded) {
        var driver = recorded.driverUserId();
        if (driver != null && BillableFactsCalculator.isAnomaly(recorded.facts())) {
            events.publishEvent(new DataAnomalyDetected(
                    ids.newId(),
                    Instant.now(clock),
                    event.companyId(),
                    driver,
                    event.tripId(),
                    event.eventId(),
                    "ODOMETER_ANOMALY",
                    "Số km đồng hồ lệch quá ngưỡng so với thiết bị giám sát"));
        }
    }

    private static @Nullable BigDecimal km(TripDistanceMeasured event, boolean loaded) {
        if (event.distanceUnavailable()) {
            return null;
        }
        return event.legs().stream()
                .filter(l -> l.loaded() == loaded)
                .map(TripDistanceMeasured.Leg::km)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
