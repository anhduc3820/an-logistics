package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Sự kiện cập nhật thông tin đơn hàng (ORD-01, ORD-03). */
public record OrderUpdated(UUID eventId, Instant occurredAt, UUID companyId, UUID orderId, String reasonCode)
        implements DomainEvent {}
