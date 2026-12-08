package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Tải lớn nhất cộng dồn theo thứ tự điểm (BR-07). Đơn chỉ có số liệu tổng nên tính dư cho an toàn (Đ-38): cả đơn lên
 * xe ở điểm lấy đầu tiên, xuống sau điểm giao cuối cùng; đơn không có điểm lấy trong chuyến đã ở trên xe từ đầu.
 */
public record TripLoad(BigDecimal weightKg, BigDecimal volumeM3, int pallets) {

    private static final TripLoad EMPTY = new TripLoad(BigDecimal.ZERO, BigDecimal.ZERO, 0);

    /** Số liệu của một đơn; trường chưa khai tính là 0. */
    public record Cargo(
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer pallets) {}

    /** Một việc còn hiệu lực của chuyến. */
    public record Visit(int stopSeq, UUID orderId, boolean pickup, boolean failed) {

        public Visit(int stopSeq, UUID orderId, boolean pickup) {
            this(stopSeq, orderId, pickup, false);
        }
    }

    /** Đỉnh riêng của từng đại lượng; trong một điểm dỡ trước, bốc sau. */
    public static TripLoad peak(List<Visit> visits, Map<UUID, Cargo> cargo) {
        var loads = new TreeMap<Integer, TripLoad>();
        var unloads = new TreeMap<Integer, TripLoad>();
        TripLoad onBoard = EMPTY;
        for (var order :
                visits.stream().collect(Collectors.groupingBy(Visit::orderId)).entrySet()) {
            TripLoad load = of(cargo.get(order.getKey()));
            var pickups = order.getValue().stream()
                    .filter(Visit::pickup)
                    .mapToInt(Visit::stopSeq)
                    .summaryStatistics();
            var deliveries = order.getValue().stream()
                    .filter(v -> !v.pickup())
                    .mapToInt(Visit::stopSeq)
                    .summaryStatistics();
            boolean pickedUpHere = pickups.getCount() > 0;
            if (pickedUpHere) {
                loads.merge(pickups.getMin(), load, TripLoad::plus);
            } else {
                onBoard = onBoard.plus(load);
            }
            // giao thất bại thì hàng còn trên xe (BR-06)
            boolean undelivered = order.getValue().stream().anyMatch(v -> !v.pickup() && v.failed());
            // giao xếp trước hoặc cùng lúc với lấy thì coi như chưa dỡ
            if (!undelivered
                    && deliveries.getCount() > 0
                    && (!pickedUpHere || deliveries.getMax() > pickups.getMax())) {
                unloads.merge(deliveries.getMax(), load, TripLoad::plus);
            }
        }

        TripLoad peak = onBoard;
        for (int seq :
                visits.stream().mapToInt(Visit::stopSeq).distinct().sorted().toArray()) {
            onBoard = onBoard.minus(unloads.getOrDefault(seq, EMPTY)).plus(loads.getOrDefault(seq, EMPTY));
            peak = peak.max(onBoard);
        }
        return peak;
    }

    private static TripLoad of(@Nullable Cargo cargo) {
        if (cargo == null) {
            return EMPTY;
        }
        return new TripLoad(
                orZero(cargo.weightKg()), orZero(cargo.volumeM3()), cargo.pallets() == null ? 0 : cargo.pallets());
    }

    private static BigDecimal orZero(@Nullable BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private TripLoad plus(TripLoad other) {
        return new TripLoad(weightKg.add(other.weightKg), volumeM3.add(other.volumeM3), pallets + other.pallets);
    }

    private TripLoad minus(TripLoad other) {
        return new TripLoad(
                weightKg.subtract(other.weightKg), volumeM3.subtract(other.volumeM3), pallets - other.pallets);
    }

    private TripLoad max(TripLoad other) {
        return new TripLoad(
                weightKg.max(other.weightKg), volumeM3.max(other.volumeM3), Math.max(pallets, other.pallets));
    }
}
