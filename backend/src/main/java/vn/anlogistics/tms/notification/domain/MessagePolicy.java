package vn.anlogistics.tms.notification.domain;

import java.util.UUID;

/** Quy tắc chọn thời điểm gửi tin "đã lấy hàng" (Đ-47, Đ-54). */
public final class MessagePolicy {

    private MessagePolicy() {}

    /**
     * Việc lấy hàng {@code orderPointId} vừa xong có phải lần lấy đầu tiên của đơn không. Không gửi cho đơn trả hàng
     * ({@code RETURN}): việc lấy của đơn trả gắn vào chuyến tự {@code DONE} (Đ-17). Đơn nhiều điểm lấy chỉ báo một lần.
     */
    public static boolean announcesPickup(TrackedOrder order, UUID orderPointId) {
        if ("RETURN".equals(order.orderType())) {
            return false;
        }
        var point = order.point(orderPointId);
        if (point.isEmpty() || !"PICKUP".equals(point.get().type())) {
            return false;
        }
        return order.points().stream()
                .noneMatch(
                        p -> "PICKUP".equals(p.type()) && !p.orderPointId().equals(orderPointId) && p.result() != null);
    }
}
