package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Việc giao cuối của đơn đã kết thúc mà điểm lấy được hẹn lại chưa xong, hoặc lấy ở chuyến khác (BR-05, Đ-63): hàng
 * của điểm đó không còn nơi giao. {@code dispatch} huỷ việc tại điểm và mở việc cần xử lý.
 *
 * @param tripId chuyến của việc giao cuối
 * @param pointCancelled {@code true} khi điểm chưa chạy và đã bị huỷ; {@code false} khi xe có thể đã nhận hàng
 * @param deliveryFailed có việc giao thất bại: đơn còn có thể được hẹn giao lại
 */
public record RearrangedPickupStranded(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        UUID orderPointId,
        UUID tripId,
        boolean pointCancelled,
        boolean deliveryFailed)
        implements DomainEvent {}
