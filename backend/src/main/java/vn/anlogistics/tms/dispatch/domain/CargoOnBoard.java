package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Hàng trên xe sau từng điểm, để tách km có hàng và km rỗng (tab 2 § Dữ kiện phát sinh, Đ-41). Hàm thuần. */
public final class CargoOnBoard {

    private CargoOnBoard() {}

    /** Một việc đã xong (lấy hoặc giao được) tại điểm. */
    public record Done(UUID orderId, UUID orderPointId, boolean pickup) {}

    /**
     * @param deliveryPoints các điểm giao còn hiệu lực của đơn
     * @param weightKg {@code null} khi đơn không ghi khối lượng
     */
    public record Cargo(Set<UUID> deliveryPoints, @Nullable BigDecimal weightKg) {}

    public record After(boolean loaded, @Nullable BigDecimal weightKg) {}

    /**
     * @param stops việc đã xong của từng điểm, theo thứ tự xe đến
     * @param preloaded đơn đã có hàng trên xe từ đầu chuyến (lấy ở chuyến khác)
     */
    public static List<After> after(List<List<Done>> stops, Map<UUID, Cargo> orders, Set<UUID> preloaded) {
        var onBoard = atStart(orders, preloaded);
        Set<UUID> partlyDelivered = new HashSet<>();
        var result = new ArrayList<After>();
        for (var done : stops) {
            visit(done, orders, onBoard, partlyDelivered);
            result.add(new After(!onBoard.isEmpty(), weight(onBoard.keySet(), partlyDelivered, orders)));
        }
        return result;
    }

    /**
     * Các đơn còn hàng trên xe sau khi đã làm {@code done}, kèm các điểm giao chưa xong; cùng quy tắc với {@link #after}.
     */
    public static Map<UUID, Set<UUID>> remaining(List<Done> done, Map<UUID, Cargo> orders, Set<UUID> preloaded) {
        var onBoard = atStart(orders, preloaded);
        visit(done, orders, onBoard, new HashSet<>());
        return onBoard;
    }

    private static Map<UUID, Set<UUID>> atStart(Map<UUID, Cargo> orders, Set<UUID> preloaded) {
        Map<UUID, Set<UUID>> onBoard = new HashMap<>();
        for (UUID orderId : preloaded) {
            var cargo = orders.get(orderId);
            onBoard.put(orderId, new HashSet<>(cargo == null ? Set.of() : cargo.deliveryPoints()));
        }
        return onBoard;
    }

    private static void visit(
            List<Done> done, Map<UUID, Cargo> orders, Map<UUID, Set<UUID>> onBoard, Set<UUID> partlyDelivered) {
        // lấy trước, giao sau: cùng một điểm có thể vừa lấy vừa giao
        done.stream().filter(Done::pickup).forEach(d -> {
            var cargo = orders.get(d.orderId());
            onBoard.put(d.orderId(), new HashSet<>(cargo == null ? Set.of() : cargo.deliveryPoints()));
        });
        done.stream().filter(d -> !d.pickup()).forEach(d -> {
            var remaining = onBoard.get(d.orderId());
            if (remaining == null) {
                return;
            }
            remaining.remove(d.orderPointId());
            if (remaining.isEmpty()) {
                onBoard.remove(d.orderId());
                partlyDelivered.remove(d.orderId());
            } else {
                partlyDelivered.add(d.orderId());
            }
        });
    }

    private static @Nullable BigDecimal weight(Set<UUID> onBoard, Set<UUID> partly, Map<UUID, Cargo> orders) {
        var total = BigDecimal.ZERO;
        for (UUID orderId : onBoard) {
            var cargo = orders.get(orderId);
            if (cargo == null || cargo.weightKg() == null || partly.contains(orderId)) {
                return null;
            }
            total = total.add(cargo.weightKg());
        }
        return total;
    }
}
