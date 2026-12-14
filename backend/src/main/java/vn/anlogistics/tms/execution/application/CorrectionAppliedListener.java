package vn.anlogistics.tms.execution.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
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
import vn.anlogistics.tms.shared.events.dispatch.CorrectionApplied;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-22, Đ-08: nhận {@code CorrectionApplied}, tính lại dữ kiện phát sinh của chuyến với {@code revision + 1} và phát
 * {@code BillableFactsRecorded}. Idempotent theo {@code eventId} (Đ-31).
 */
@Component
class CorrectionAppliedListener {

    static final String LISTENER_NAME = "execution.correction-applied";
    private static final String EDITED_FLAG = "edited";

    private final ProcessedEventRegistry processedEvents;
    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final BillableFactStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CorrectionAppliedListener(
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
    void on(CorrectionApplied event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var found = dispatch.billableTrip(event.companyId(), event.tripId());
        if (found.isEmpty()) {
            return;
        }
        var existing = store.findByTrip(event.companyId(), event.tripId());
        int currentRevision = existing.stream()
                .mapToInt(BillableFactStore.StoredFact::revision)
                .max()
                .orElse(0);
        int nextRevision = currentRevision + 1;

        var distance = extractPreviousDeviceDistance(existing);
        var calculated = BillableFactsCalculator.calculate(
                toInput(found.get()),
                distance,
                settings.get(event.companyId(), SettingKey.ODOMETER_DEVIATION_PCT),
                LocalTime.parse(settings.get(event.companyId(), SettingKey.BUSINESS_DAY_CUTOFF_TIME)));

        Instant now = Instant.now(clock);
        var eventFacts = new ArrayList<BillableFactsRecorded.Fact>(calculated.size());
        for (var f : calculated) {
            var flags = new ArrayList<>(f.flags());
            if (!flags.contains(EDITED_FLAG)) {
                flags.add(EDITED_FLAG);
            }
            store.upsert(
                    new BillableFactStore.Row(
                            ids.newId(),
                            event.companyId(),
                            event.tripId(),
                            f.orderId(),
                            f.stopId(),
                            f.type(),
                            f.number(),
                            f.text(),
                            flags,
                            event.eventId()),
                    nextRevision,
                    now);
            eventFacts.add(
                    new BillableFactsRecorded.Fact(f.orderId(), f.stopId(), f.type(), f.number(), f.text(), flags));
        }

        events.publishEvent(new BillableFactsRecorded(
                ids.newId(), now, event.companyId(), event.tripId(), nextRevision, eventFacts));
    }

    private static BillableFactsCalculator.Distance extractPreviousDeviceDistance(
            List<BillableFactStore.StoredFact> existing) {
        BigDecimal loaded = null;
        BigDecimal empty = null;
        BigDecimal deviceTotal = null;
        for (var f : existing) {
            if (f.orderId() == null && f.stopId() == null) {
                switch (f.factType()) {
                    case "LOADED_KM" -> loaded = f.number();
                    case "EMPTY_KM" -> empty = f.number();
                    case "TOTAL_KM" -> {
                        if (f.flags().contains("odometer_from_device")) {
                            deviceTotal = f.number();
                        }
                    }
                    default -> {}
                }
            }
        }
        if (deviceTotal == null && loaded != null && empty != null) {
            deviceTotal = loaded.add(empty);
        }
        return new BillableFactsCalculator.Distance(deviceTotal, loaded, empty);
    }

    private static BillableFactsCalculator.Trip toInput(DispatchApi.BillableTrip trip) {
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
