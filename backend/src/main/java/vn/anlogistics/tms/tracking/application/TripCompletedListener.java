package vn.anlogistics.tms.tracking.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.tracking.TripDistanceMeasured;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;

/** Đo quãng đường cả chuyến và từng chặng từ điểm của thiết bị GSHT (tab 6); điểm điện thoại không đủ dày để đo. */
@Component
class TripCompletedListener {

    private static final String LISTENER_NAME = "tracking.trip-completed";

    private final ProcessedEventRegistry processedEvents;
    private final TrackingLocationStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TripCompletedListener(
            ProcessedEventRegistry processedEvents,
            TrackingLocationStore store,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripCompleted event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        BigDecimal total = distance(event, event.startedAt(), event.completedAt());
        var legs = total == null ? null : legs(event);
        events.publishEvent(new TripDistanceMeasured(
                ids.newId(),
                Instant.now(clock),
                event.companyId(),
                event.tripId(),
                total,
                legs == null ? List.of() : legs,
                legs == null));
    }

    /** Chặng tới mỗi điểm tính từ lúc rời điểm trước; {@code null} khi có chặng không đo được. */
    private @Nullable List<TripDistanceMeasured.Leg> legs(TripCompleted event) {
        var legs = new ArrayList<TripDistanceMeasured.Leg>();
        Instant from = event.startedAt();
        boolean loaded = event.loadedAtStart();
        for (var stop : event.stops()) {
            BigDecimal km = distance(event, from, stop.arrivedAt());
            if (km == null) {
                return null;
            }
            legs.add(new TripDistanceMeasured.Leg(stop.stopId(), km, loaded));
            from = stop.departedAt();
            loaded = stop.loadedAfter();
        }
        return legs;
    }

    private @Nullable BigDecimal distance(TripCompleted event, @Nullable Instant from, @Nullable Instant to) {
        UUID vehicleId = event.vehicleId();
        if (vehicleId == null || from == null || to == null) {
            return null;
        }
        return store.deviceDistanceKm(event.companyId(), vehicleId, from, to).orElse(null);
    }
}
