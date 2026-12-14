package vn.anlogistics.tms.tracking.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.tracking.TripDistanceMeasured;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.domain.VehiclePositionProvider;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;

/**
 * Đo quãng đường cả chuyến và từng chặng (tab 6): lấy số của nhà cung cấp GSHT trước, không có thì tính từ điểm của
 * thiết bị; điểm điện thoại không đủ dày để đo.
 */
@Component
class TripCompletedListener {

    private static final String LISTENER_NAME = "tracking.trip-completed";

    private static final Logger log = LoggerFactory.getLogger(TripCompletedListener.class);

    private final ProcessedEventRegistry processedEvents;
    private final TrackingLocationStore store;
    private final DeviceStore devices;
    private final @Nullable VehiclePositionProvider provider;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TripCompletedListener(
            ProcessedEventRegistry processedEvents,
            TrackingLocationStore store,
            DeviceStore devices,
            ObjectProvider<VehiclePositionProvider> providers,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.devices = devices;
        this.provider = providers.getIfAvailable();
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
        return providerDistance(event.companyId(), vehicleId, from, to)
                .or(() -> store.deviceDistanceKm(event.companyId(), vehicleId, from, to))
                .orElse(null);
    }

    private Optional<BigDecimal> providerDistance(UUID companyId, UUID vehicleId, Instant from, Instant to) {
        var source = provider;
        if (source == null) {
            return Optional.empty();
        }
        try {
            return devices.activeMappings(companyId).stream()
                    // thiết bị ghép sau lúc bắt đầu đo thì số km của nó có phần của xe khác
                    .filter(mapping -> mapping.vehicleId().equals(vehicleId)
                            && !mapping.activeFrom().isAfter(from))
                    .findFirst()
                    .flatMap(mapping -> source.distanceKm(mapping.deviceId(), from, to));
        } catch (RuntimeException e) {
            log.warn("provider_distance_failed error={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
