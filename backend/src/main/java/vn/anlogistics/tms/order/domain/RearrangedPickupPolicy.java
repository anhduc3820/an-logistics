package vn.anlogistics.tms.order.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Điểm lấy được hẹn lại kết thúc cùng việc giao cuối của đơn (BR-05, Đ-63). Hàm thuần. */
public final class RearrangedPickupPolicy {

    private RearrangedPickupPolicy() {}

    /** Lượt mới nhất của một điểm. {@code tripId} rỗng khi điểm chưa thuộc chuyến nào. */
    public record LatestPoint(
            UUID id,
            OrderPointType type,
            int attemptNo,
            OrderPointStatus status,
            @Nullable UUID tripId) {}

    /** @param cancel huỷ được vì chưa chuyến nào chạy tới; ngược lại xe có thể đã nhận hàng */
    public record Stranded(UUID pointId, boolean cancel) {}

    /**
     * Các điểm lấy hẹn lại không còn nơi giao, sau khi một việc giao vừa kết thúc trên {@code deliveryTripId}. Rỗng khi
     * đơn còn việc giao chưa kết thúc.
     */
    public static List<Stranded> afterDelivery(List<LatestPoint> points, UUID deliveryTripId) {
        boolean deliveryOpen = points.stream()
                .anyMatch(
                        p -> p.type() == OrderPointType.DELIVERY && !p.status().isFinished());
        if (deliveryOpen) {
            return List.of();
        }
        return points.stream()
                .filter(p -> p.type() == OrderPointType.PICKUP && p.attemptNo() > 1)
                .flatMap(p -> check(p, deliveryTripId.equals(p.tripId())).stream())
                .toList();
    }

    private static Optional<Stranded> check(LatestPoint pickup, boolean onDeliveryTrip) {
        return switch (pickup.status()) {
            case UNPLANNED -> Optional.of(new Stranded(pickup.id(), true));
            // chuyến vừa giao xong thì đã chạy: PLANNED ở đây là bản chép trễ, không được huỷ
            case PLANNED -> Optional.of(new Stranded(pickup.id(), !onDeliveryTrip));
            case IN_PROGRESS -> Optional.of(new Stranded(pickup.id(), false));
            case DONE, DONE_WITH_ISSUES ->
                onDeliveryTrip ? Optional.empty() : Optional.of(new Stranded(pickup.id(), false));
            case FAILED, CANCELLED -> Optional.empty();
        };
    }
}
