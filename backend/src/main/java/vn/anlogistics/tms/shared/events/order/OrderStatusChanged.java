package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Trạng thái đơn tính lại bị đổi (mọi lần đổi). {@code notification} nghe để hiện trạng thái trên trang theo dõi (Đ-47, Đ-54). */
public record OrderStatusChanged(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        @Nullable String fromStatus,
        String toStatus) implements DomainEvent {}
