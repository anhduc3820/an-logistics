package vn.anlogistics.tms.execution.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.BillableFactsCalculator;
import vn.anlogistics.tms.execution.infrastructure.BillableFactStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.events.execution.DataAnomalyDetected;
import vn.anlogistics.tms.shared.events.tracking.TripDistanceMeasured;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Có quãng đường thì tính dữ kiện phát sinh của chuyến và kiểm đồng hồ (DRV-07, BR-14). */
@Component
class TripDistanceListener {

    private static final String LISTENER_NAME = "execution.trip-distance";

    private final ProcessedEventRegistry processedEvents;
    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final BillableFactStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TripDistanceListener(
            ProcessedEventRegistry processedEvents,
            DispatchApi dispatch,
            SettingsApi settings,
            BillableFactStore store,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.dispatch = dispatch;
        this.settings = settings;
        this.store = store;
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
        var found = dispatch.billableTrip(event.companyId(), event.tripId());
        if (found.isEmpty()) {
            return;
        }
        var trip = found.get();
        var facts = BillableFactsCalculator.calculate(
                input(trip),
                new BillableFactsCalculator.Distance(event.totalKm(), km(event, true), km(event, false)),
                settings.get(event.companyId(), SettingKey.ODOMETER_DEVIATION_PCT),
                LocalTime.parse(settings.get(event.companyId(), SettingKey.BUSINESS_DAY_CUTOFF_TIME)));
        Instant now = Instant.now(clock);
        // có thể chạy sau một lần sửa số liệu: revision phải tăng để settlement không bỏ qua (Đ-08)
        int revision = store.findByTrip(event.companyId(), event.tripId()).stream()
                        .mapToInt(BillableFactStore.StoredFact::revision)
                        .max()
                        .orElse(0)
                + 1;
        facts.forEach(f -> store.upsert(
                new BillableFactStore.Row(
                        ids.newId(),
                        event.companyId(),
                        event.tripId(),
                        f.orderId(),
                        f.stopId(),
                        f.type(),
                        f.number(),
                        f.text(),
                        f.flags(),
                        event.eventId()),
                revision,
                now));
        events.publishEvent(new BillableFactsRecorded(
                ids.newId(),
                now,
                event.companyId(),
                event.tripId(),
                revision,
                facts.stream()
                        .map(f -> new BillableFactsRecorded.Fact(
                                f.orderId(), f.stopId(), f.type(), f.number(), f.text(), f.flags()))
                        .toList()));
        var driver = trip.driverUserId();
        if (driver != null && BillableFactsCalculator.isAnomaly(facts)) {
            events.publishEvent(new DataAnomalyDetected(
                    ids.newId(),
                    now,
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

    private static BillableFactsCalculator.Trip input(DispatchApi.BillableTrip trip) {
        var stops = trip.stops().stream()
                .map(s -> new BillableFactsCalculator.Stop(
                        s.stopId(),
                        s.arrivedAt(),
                        s.workStartedAt(),
                        s.handledBy(),
                        s.tasks().stream()
                                .map(t -> new BillableFactsCalculator.Task(
                                        t.orderId(), t.orderPointId(), t.completedAt()))
                                .toList()))
                .toList();
        var orders = trip.orders().stream()
                .map(o -> new BillableFactsCalculator.Order(
                        o.orderId(),
                        o.weightKg(),
                        o.volumeM3(),
                        o.packages(),
                        o.pallets(),
                        o.hasReturnOrder(),
                        o.lateCancel(),
                        o.redeliveryParties()))
                .toList();
        return new BillableFactsCalculator.Trip(
                trip.odometerStartKm(),
                trip.odometerEndKm(),
                trip.vehicleTypeId(),
                trip.startedAt(),
                trip.completedAt(),
                stops,
                List.copyOf(orders));
    }
}
