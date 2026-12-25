package vn.anlogistics.tms.execution.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessTime;

/** Tính dữ kiện phát sinh của một chuyến đã kết thúc (tab 2 § Dữ kiện phát sinh, BR-14, Đ-41). Hàm thuần. */
public final class BillableFactsCalculator {

    private static final String FLAG_UNAVAILABLE = "distance_unavailable";
    private static final String FLAG_FROM_DEVICE = "odometer_from_device";
    private static final String FLAG_ANOMALY = "odometer_anomaly";
    /** Có bốc dỡ mà không ai ghi người bốc xếp; nằm trên dữ kiện thời gian bốc dỡ của điểm (Đ-70). */
    private static final String FLAG_HANDLED_BY_MISSING = "handled_by_missing";

    private BillableFactsCalculator() {}

    public record Trip(
            @Nullable BigDecimal odometerStartKm,
            @Nullable BigDecimal odometerEndKm,
            @Nullable UUID vehicleTypeId,
            @Nullable Instant startedAt,
            @Nullable Instant completedAt,
            List<Stop> stops,
            List<Order> orders) {}

    public record Stop(
            UUID stopId,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable String handledBy,
            List<Task> tasks) {}

    /** @param handled hàng đã thật sự được bốc hoặc dỡ, không phải việc thất bại hay bỏ qua */
    public record Task(
            UUID orderId, UUID orderPointId, @Nullable Instant completedAt, boolean handled) {}

    /** @param redeliveryParties điểm giao lại sang bên gây ra, chuỗi rỗng khi không ghi */
    public record Order(
            UUID orderId,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets,
            boolean hasReturnOrder,
            boolean lateCancel,
            Map<UUID, String> redeliveryParties) {}

    /**
     * @param totalKm {@code null} khi thiết bị không đo được
     * @param loadedKm {@code null} khi không đo được từng chặng
     */
    public record Distance(
            @Nullable BigDecimal totalKm,
            @Nullable BigDecimal loadedKm,
            @Nullable BigDecimal emptyKm) {}

    public record Fact(
            @Nullable UUID orderId,
            @Nullable UUID stopId,
            String type,
            @Nullable BigDecimal number,
            @Nullable String text,
            List<String> flags) {}

    /** @param dayCutoff giờ cắt ngày nghiệp vụ: chuyến còn chạy qua giờ này mới tính qua đêm (Đ-48) */
    public static List<Fact> calculate(Trip trip, Distance distance, int deviationPct, LocalTime dayCutoff) {
        var facts = new ArrayList<Fact>();
        Fact total = totalKm(trip, distance, deviationPct);
        facts.add(total);
        facts.add(distanceFact("LOADED_KM", distance.loadedKm()));
        facts.add(distanceFact("EMPTY_KM", distance.emptyKm()));
        facts.add(
                number(null, null, "STOP_COUNT", BigDecimal.valueOf(trip.stops().size())));
        facts.add(number(null, null, "OVERNIGHT_COUNT", overnights(trip, dayCutoff)));
        UUID vehicleType = trip.vehicleTypeId();
        if (vehicleType != null) {
            facts.add(new Fact(null, null, "VEHICLE_TYPE_USED", null, vehicleType.toString(), List.of()));
        }
        trip.stops().forEach(stop -> facts.addAll(stopFacts(stop)));
        trip.orders().forEach(order -> facts.addAll(orderFacts(trip, order, total.number())));
        return facts;
    }

    /** BR-14: lệch quá ngưỡng so với thiết bị. */
    public static boolean isAnomaly(List<Fact> facts) {
        return facts.stream().anyMatch(f -> f.flags().contains(FLAG_ANOMALY));
    }

    private static Fact totalKm(Trip trip, Distance distance, int deviationPct) {
        var start = trip.odometerStartKm();
        var end = trip.odometerEndKm();
        var device = distance.totalKm();
        if (start == null || end == null) {
            var flag = device == null ? FLAG_UNAVAILABLE : FLAG_FROM_DEVICE;
            return new Fact(null, null, "TOTAL_KM", device, null, List.of(flag));
        }
        var driven = end.subtract(start);
        boolean anomaly = device != null
                && device.signum() > 0
                && driven.subtract(device)
                                .abs()
                                .multiply(BigDecimal.valueOf(100))
                                .compareTo(device.multiply(BigDecimal.valueOf(deviationPct)))
                        > 0;
        return new Fact(null, null, "TOTAL_KM", driven, null, anomaly ? List.of(FLAG_ANOMALY) : List.of());
    }

    private static Fact distanceFact(String type, @Nullable BigDecimal km) {
        return new Fact(null, null, type, km, null, km == null ? List.of(FLAG_UNAVAILABLE) : List.of());
    }

    private static Fact number(@Nullable UUID orderId, @Nullable UUID stopId, String type, @Nullable BigDecimal value) {
        return new Fact(orderId, stopId, type, value, null, List.of());
    }

    private static BigDecimal overnights(Trip trip, LocalTime dayCutoff) {
        var from = trip.startedAt();
        var to = trip.completedAt();
        if (from == null || to == null) {
            return BigDecimal.ZERO;
        }
        long days = ChronoUnit.DAYS.between(
                BusinessTime.businessDate(from, dayCutoff), BusinessTime.businessDate(to, dayCutoff));
        return BigDecimal.valueOf(Math.max(0, days));
    }

    private static List<Fact> stopFacts(Stop stop) {
        var lastDone = stop.tasks().stream()
                .map(Task::completedAt)
                .filter(Objects::nonNull)
                .max(Instant::compareTo)
                .orElse(null);
        String handledBy = stop.handledBy();
        boolean missing = handledBy == null && stop.tasks().stream().anyMatch(Task::handled);
        var facts = new ArrayList<Fact>();
        facts.add(number(null, stop.stopId(), "WAIT_MIN", minutes(stop.arrivedAt(), stop.workStartedAt())));
        facts.add(new Fact(
                null,
                stop.stopId(),
                "HANDLING_MIN",
                minutes(stop.workStartedAt(), lastDone),
                null,
                missing ? List.of(FLAG_HANDLED_BY_MISSING) : List.of()));
        if (handledBy != null) {
            facts.add(new Fact(null, stop.stopId(), "HANDLED_BY", null, handledBy, List.of()));
        }
        return facts;
    }

    private static @Nullable BigDecimal minutes(@Nullable Instant from, @Nullable Instant to) {
        if (from == null || to == null) {
            return null;
        }
        return BigDecimal.valueOf(Duration.between(from, to).toSeconds())
                .divide(BigDecimal.valueOf(60), 3, RoundingMode.HALF_UP);
    }

    private static List<Fact> orderFacts(Trip trip, Order order, @Nullable BigDecimal drivenKm) {
        var facts = new ArrayList<Fact>();
        UUID id = order.orderId();
        var stopIds = new LinkedHashSet<UUID>();
        for (var stop : trip.stops()) {
            for (var task : stop.tasks()) {
                if (!task.orderId().equals(id)) {
                    continue;
                }
                stopIds.add(stop.stopId());
                var party = order.redeliveryParties().get(task.orderPointId());
                if (party != null) {
                    var text = party.isEmpty() ? null : party;
                    facts.add(new Fact(id, stop.stopId(), "REDELIVERY_COUNT", BigDecimal.ONE, text, List.of()));
                }
            }
        }
        facts.add(number(id, null, "STOP_COUNT", BigDecimal.valueOf(stopIds.size())));
        if (order.lateCancel()) {
            facts.add(number(id, null, "LATE_CANCEL", drivenKm));
        }
        if (order.hasReturnOrder()) {
            facts.add(number(id, null, "RETURN", BigDecimal.ONE));
        }
        var packages = order.packages();
        var pallets = order.pallets();
        add(facts, id, "WEIGHT_KG", order.weightKg());
        add(facts, id, "VOLUME_M3", order.volumeM3());
        add(facts, id, "PACKAGES", packages == null ? null : BigDecimal.valueOf(packages));
        add(facts, id, "PALLETS", pallets == null ? null : BigDecimal.valueOf(pallets));
        return facts;
    }

    private static void add(List<Fact> facts, UUID orderId, String type, @Nullable BigDecimal value) {
        if (value != null) {
            facts.add(number(orderId, null, type, value));
        }
    }
}
