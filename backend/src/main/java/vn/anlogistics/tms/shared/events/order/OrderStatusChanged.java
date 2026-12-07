package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Trạng thái đơn tính lại bị đổi (giai đoạn 1 chưa có nơi nhận). */
public record OrderStatusChanged(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        @Nullable String fromStatus,
        String toStatus) implements DomainEvent {}
