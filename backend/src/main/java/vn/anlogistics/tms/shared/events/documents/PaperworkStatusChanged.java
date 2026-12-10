package vn.anlogistics.tms.shared.events.documents;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Chứng từ gốc của một đơn chuyển trạng thái (BR-20); {@code settlement} cập nhật cột chứng từ. */
public record PaperworkStatusChanged(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        UUID customerId,
        String status,
        @Nullable UUID driverId)
        implements DomainEvent {}
