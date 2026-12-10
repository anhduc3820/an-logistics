package vn.anlogistics.tms.shared.events.dispatch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Sửa số liệu sau hoàn thành vượt ngưỡng chờ Kế toán xác nhận (BR-22, tab 4 § Sự kiện nghiệp vụ). */
public record CorrectionRequested(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID correctionId,
        UUID tripId,
        String tripCode,
        @Nullable UUID stopId,
        String field,
        @Nullable String oldValue,
        String newValue,
        @Nullable BigDecimal deviationPct,
        String reasonCode,
        UUID requestedBy)
        implements DomainEvent {}
