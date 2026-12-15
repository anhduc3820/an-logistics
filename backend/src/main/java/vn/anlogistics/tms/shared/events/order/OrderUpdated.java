package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Sự kiện cập nhật thông tin đơn hàng (ORD-01, ORD-03). {@code orderPoints} là các điểm ở lượt mới nhất sau khi sửa,
 * để {@code notification} làm mới bản chiếu theo dõi đơn (Đ-47).
 */
public record OrderUpdated(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        String reasonCode,
        String code,
        List<OrderPointInfo> orderPoints)
        implements DomainEvent {

    public OrderUpdated {
        orderPoints = List.copyOf(orderPoints);
    }
}
