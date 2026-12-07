package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Sự kiện tạo đơn hàng mới (ORD-01, ORD-04). {@code documents} lắng nghe để tạo bản ghi chứng từ gốc nếu cần. */
public record OrderCreated(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        String code,
        String type,
        UUID customerId,
        boolean paperworkRequired,
        boolean paperworkReturnRequired)
        implements DomainEvent {}
