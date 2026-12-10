package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** SOS chưa có người nhận quá thời hạn (Đ-19, Đ-24). */
public record SosEscalated(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID workItemId,
        @Nullable UUID tripId) implements DomainEvent {}
