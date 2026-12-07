package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Đơn cha được tách thành các đơn con (ORD-02). */
public record OrderSplit(UUID eventId, Instant occurredAt, UUID companyId, UUID parentOrderId, List<UUID> childOrderIds)
        implements DomainEvent {

    public OrderSplit {
        childOrderIds = List.copyOf(childOrderIds);
    }
}
