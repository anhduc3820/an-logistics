package vn.anlogistics.tms.execution.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.BillableFactsCalculator;
import vn.anlogistics.tms.execution.infrastructure.BillableFactStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;

/**
 * Nơi duy nhất tính, ghi và phát dữ kiện phát sinh của một chuyến (Đ-08, BR-14, BR-22). Khoá theo chuyến trước khi đọc:
 * hai lần tính song song thì lần sau thấy số liệu mới nhất và lấy {@code revision} lớn hơn, để {@code settlement} không
 * bỏ qua.
 */
@Component
class BillableFactsRecorder {

    private static final String EDITED_FLAG = "edited";

    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final BillableFactStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    BillableFactsRecorder(
            DispatchApi dispatch,
            SettingsApi settings,
            BillableFactStore store,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.dispatch = dispatch;
        this.settings = settings;
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    record Recorded(@Nullable UUID driverUserId, List<BillableFactsCalculator.Fact> facts) {}

    /**
     * @param measured quãng đường vừa đo; {@code null} thì dùng lại quãng đường của lần ghi trước
     * @param edited tính lại do sửa số liệu: mọi dữ kiện mang cờ {@code edited}
     * @return rỗng khi chuyến chưa có số liệu để tính
     */
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<Recorded> record(
            UUID companyId,
            UUID tripId,
            UUID sourceEventId,
            BillableFactsCalculator.@Nullable Distance measured,
            boolean edited) {
        store.lockTrip(companyId, tripId);
        var found = dispatch.billableTrip(companyId, tripId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        var existing = store.findByTrip(companyId, tripId);
        int revision = existing.stream()
                        .mapToInt(BillableFactStore.StoredFact::revision)
                        .max()
                        .orElse(0)
                + 1;
        var facts = BillableFactsCalculator.calculate(
                        input(found.get()),
                        measured != null ? measured : previousDistance(existing),
                        settings.get(companyId, SettingKey.ODOMETER_DEVIATION_PCT),
                        LocalTime.parse(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME)))
                .stream()
                .map(f -> edited ? withEditedFlag(f) : f)
                .toList();
        Instant now = Instant.now(clock);
        facts.forEach(f -> store.upsert(
                new BillableFactStore.Row(
                        ids.newId(),
                        companyId,
                        tripId,
                        f.orderId(),
                        f.stopId(),
                        f.type(),
                        f.number(),
                        f.text(),
                        f.flags(),
                        sourceEventId),
                revision,
                now));
        events.publishEvent(new BillableFactsRecorded(
                ids.newId(),
                now,
                companyId,
                tripId,
                revision,
                facts.stream()
                        .map(f -> new BillableFactsRecorded.Fact(
                                f.orderId(), f.stopId(), f.type(), f.number(), f.text(), f.flags()))
                        .toList()));
        return Optional.of(new Recorded(found.get().driverUserId(), facts));
    }

    private static BillableFactsCalculator.Fact withEditedFlag(BillableFactsCalculator.Fact fact) {
        var flags = new ArrayList<>(fact.flags());
        if (!flags.contains(EDITED_FLAG)) {
            flags.add(EDITED_FLAG);
        }
        return new BillableFactsCalculator.Fact(
                fact.orderId(), fact.stopId(), fact.type(), fact.number(), fact.text(), List.copyOf(flags));
    }

    private static BillableFactsCalculator.Distance previousDistance(List<BillableFactStore.StoredFact> existing) {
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

    private static BillableFactsCalculator.Trip input(DispatchApi.BillableTrip trip) {
        var stops = trip.stops().stream()
                .map(s -> new BillableFactsCalculator.Stop(
                        s.stopId(),
                        s.arrivedAt(),
                        s.workStartedAt(),
                        s.handledBy(),
                        s.tasks().stream()
                                .map(t -> new BillableFactsCalculator.Task(
                                        t.orderId(), t.orderPointId(), t.completedAt(), t.handled()))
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
                orders);
    }
}
