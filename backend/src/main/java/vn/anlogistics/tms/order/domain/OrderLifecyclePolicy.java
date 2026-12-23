package vn.anlogistics.tms.order.domain;

import java.util.List;

/** Chính sách vòng đời đơn: huỷ muộn (BR-04), được huỷ, được hẹn lại (BR-05). Hàm thuần. */
public final class OrderLifecyclePolicy {

    private OrderLifecyclePolicy() {}

    /**
     * Huỷ muộn (BR-04): chuyến đã {@code IN_PROGRESS} (điểm của đơn ở {@code IN_PROGRESS}) hoặc xe đã đến/đã làm điểm lấy.
     * Điểm {@code IN_PROGRESS} nghĩa là chuyến chứa nó đã chạy (Đ-29), nên một điểm bất kỳ {@code IN_PROGRESS} cũng là
     * huỷ muộn.
     */
    public static boolean isLateCancel(List<OrderStatusCalculator.OrderPointSnapshot> points) {
        return points.stream()
                .anyMatch(p -> p.status() == OrderPointStatus.IN_PROGRESS
                        || (p.type() == OrderPointType.PICKUP
                                && (p.status() == OrderPointStatus.DONE
                                        || p.status() == OrderPointStatus.DONE_WITH_ISSUES
                                        || p.status() == OrderPointStatus.FAILED)));
    }

    /** Đơn chưa kết thúc (và chưa tách) thì huỷ được. */
    public static boolean canCancel(OrderStatus status, boolean hasChildren) {
        return !status.isTerminal() && !hasChildren;
    }

    /**
     * Điểm được hẹn lại khi chưa thuộc chuyến nào hoặc đã giao thất bại (BR-05, Đ-37). Điểm đang trong chuyến
     * ({@code PLANNED}, {@code IN_PROGRESS}) bị chặn vì {@code dispatch} không biết lượt mới. Điểm lấy chỉ hẹn lại được khi
     * đã thất bại và đơn còn việc giao chưa kết thúc; nếu không, hàng lấy về không còn nơi giao (Đ-63).
     */
    public static boolean canReschedulePoint(OrderPointType type, OrderPointStatus status, boolean deliveryOpen) {
        if (type == OrderPointType.PICKUP) {
            return status == OrderPointStatus.FAILED && deliveryOpen;
        }
        return status == OrderPointStatus.UNPLANNED || status == OrderPointStatus.FAILED;
    }

    /** Đơn còn hẹn lại được (chưa huỷ, chưa giao xong, chưa tách); điểm nào được hẹn lại xem {@link #canReschedulePoint}. */
    public static boolean canReschedule(OrderStatus status, boolean hasChildren) {
        return status != OrderStatus.CANCELLED && status != OrderStatus.DONE && !hasChildren;
    }
}
