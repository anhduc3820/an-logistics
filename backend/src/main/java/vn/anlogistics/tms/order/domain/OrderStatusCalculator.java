package vn.anlogistics.tms.order.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Tính trạng thái đơn từ bản chép tình trạng từng điểm (tab 2 § Đơn, Đ-29). Hàm thuần: xét từ trên xuống, dòng đầu
 * khớp là kết quả. Không ai đặt tay trạng thái đơn.
 */
public final class OrderStatusCalculator {

    private OrderStatusCalculator() {}

    /** Ảnh chụp một điểm của đơn. {@code seq} và {@code attemptNo} xác định lượt giao hiện hành. */
    public record OrderPointSnapshot(
            int seq,
            OrderPointType type,
            int attemptNo,
            OrderPointStatus status,
            @Nullable FailureParty failureParty) {}

    public static OrderStatus compute(boolean orderCancelled, List<OrderPointSnapshot> points) {
        if (orderCancelled) {
            return OrderStatus.CANCELLED;
        }
        List<OrderPointSnapshot> effective = effectivePoints(points);
        if (effective.isEmpty()) {
            return points.isEmpty() ? OrderStatus.UNASSIGNED : OrderStatus.CANCELLED;
        }

        boolean allUnplanned = effective.stream().allMatch(p -> p.status() == OrderPointStatus.UNPLANNED);
        boolean rescheduledPending = effective.stream()
                .anyMatch(p -> p.type() == OrderPointType.DELIVERY
                        && p.attemptNo() > 1
                        && p.status() == OrderPointStatus.UNPLANNED);

        // 2. Chưa có việc nào thuộc chuyến
        if (allUnplanned && !rescheduledPending) {
            return OrderStatus.UNASSIGNED;
        }
        // 3. Chưa lấy được hàng, chờ hẹn lại điểm lấy (Đ-63)
        if (awaitsNewPickup(effective)) {
            return OrderStatus.PICKING_UP;
        }
        // 4. Có điểm giao mới do hẹn lại, chưa thuộc chuyến
        if (rescheduledPending) {
            return OrderStatus.RESCHEDULED;
        }
        // 5. Chuyến chưa chạy
        boolean anyStarted = effective.stream()
                .anyMatch(p ->
                        p.status() == OrderPointStatus.IN_PROGRESS || p.status().isFinished());
        if (!anyStarted) {
            return OrderStatus.ASSIGNED;
        }
        // 6. Còn việc lấy chưa kết thúc
        boolean pickupOpen = effective.stream()
                .anyMatch(p -> p.type() == OrderPointType.PICKUP && !p.status().isFinished());
        if (pickupOpen) {
            return OrderStatus.PICKING_UP;
        }

        List<OrderPointSnapshot> deliveries = effective.stream()
                .filter(p -> p.type() == OrderPointType.DELIVERY)
                .toList();
        boolean deliveryOpen = deliveries.stream().anyMatch(p -> !p.status().isFinished());
        if (deliveryOpen) {
            boolean anyDeliveryDone = deliveries.stream()
                    .anyMatch(p ->
                            p.status() == OrderPointStatus.DONE || p.status() == OrderPointStatus.DONE_WITH_ISSUES);
            return anyDeliveryDone ? OrderStatus.PARTIALLY_DONE : OrderStatus.IN_TRANSIT;
        }
        // Mọi việc đã kết thúc
        if (!deliveries.isEmpty() && deliveries.stream().allMatch(p -> p.status() == OrderPointStatus.FAILED)) {
            return OrderStatus.FAILED;
        }
        boolean anyIssue = effective.stream()
                .anyMatch(
                        p -> p.status() == OrderPointStatus.DONE_WITH_ISSUES || p.status() == OrderPointStatus.FAILED);
        return anyIssue || failedPickupGivenUp(points) ? OrderStatus.DONE_WITH_ISSUES : OrderStatus.DONE;
    }

    /** Điểm lấy thất bại, lượt hẹn lại bị huỷ khi đơn giao xong: vẫn là ngoại lệ (BR-05, Đ-63). */
    private static boolean failedPickupGivenUp(List<OrderPointSnapshot> points) {
        return points.stream()
                .filter(p -> p.type() == OrderPointType.PICKUP && p.status() == OrderPointStatus.FAILED)
                .anyMatch(failed -> points.stream()
                        .anyMatch(p -> p.seq() == failed.seq()
                                && p.attemptNo() > failed.attemptNo()
                                && p.status() == OrderPointStatus.CANCELLED));
    }

    /** Có điểm lấy thất bại, chưa điểm lấy nào có hàng và còn việc giao chưa kết thúc. */
    private static boolean awaitsNewPickup(List<OrderPointSnapshot> effective) {
        var pickups = effective.stream()
                .filter(p -> p.type() == OrderPointType.PICKUP)
                .map(OrderPointSnapshot::status)
                .toList();
        return pickups.contains(OrderPointStatus.FAILED)
                && !pickups.contains(OrderPointStatus.DONE)
                && !pickups.contains(OrderPointStatus.DONE_WITH_ISSUES)
                && effective.stream()
                        .anyMatch(p -> p.type() == OrderPointType.DELIVERY
                                && !p.status().isFinished());
    }

    /**
     * Đơn cha đã tách: {@code DONE} khi mọi đơn con {@code DONE}; có đơn con {@code FAILED} hoặc
     * {@code DONE_WITH_ISSUES} thì {@code DONE_WITH_ISSUES}; còn lại {@code PARTIALLY_DONE}. Đơn con đã huỷ không tính;
     * không còn đơn con nào thì để nguyên trạng thái đơn cha (rỗng).
     */
    public static Optional<OrderStatus> computeParentStatus(List<OrderStatus> childStatuses) {
        List<OrderStatus> live =
                childStatuses.stream().filter(s -> s != OrderStatus.CANCELLED).toList();
        if (live.isEmpty()) {
            return Optional.empty();
        }
        // Chưa đơn con nào chạy (mọi đơn con còn UNASSIGNED/RESCHEDULED/ASSIGNED): giữ nguyên trạng thái đơn cha
        if (live.stream()
                .allMatch(s ->
                        s == OrderStatus.UNASSIGNED || s == OrderStatus.RESCHEDULED || s == OrderStatus.ASSIGNED)) {
            return Optional.empty();
        }
        if (live.stream().allMatch(s -> s == OrderStatus.DONE)) {
            return Optional.of(OrderStatus.DONE);
        }
        if (live.stream().anyMatch(s -> s == OrderStatus.FAILED || s == OrderStatus.DONE_WITH_ISSUES)) {
            return Optional.of(OrderStatus.DONE_WITH_ISSUES);
        }
        return Optional.of(OrderStatus.PARTIALLY_DONE);
    }

    /** Việc còn hiệu lực: mỗi {@code seq} giữ lượt giao mới nhất; bỏ điểm {@code CANCELLED}. */
    static List<OrderPointSnapshot> effectivePoints(List<OrderPointSnapshot> points) {
        var latestBySeq = points.stream()
                .collect(Collectors.toMap(
                        OrderPointSnapshot::seq, p -> p, (a, b) -> a.attemptNo() >= b.attemptNo() ? a : b));
        List<OrderPointSnapshot> result = new ArrayList<>();
        for (var p : latestBySeq.values()) {
            if (p.status() != OrderPointStatus.CANCELLED) {
                result.add(p);
            }
        }
        result.sort(Comparator.comparingInt(OrderPointSnapshot::seq));
        return result;
    }
}
