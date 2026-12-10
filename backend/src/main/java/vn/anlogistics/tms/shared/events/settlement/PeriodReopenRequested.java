package vn.anlogistics.tms.shared.events.settlement;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Kế toán đề nghị mở lại kỳ đã chốt; {@code notification} báo Ban giám đốc ({@code period.reopen.approve}; BR-25). */
public record PeriodReopenRequested(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID periodId,
        UUID requestId,
        UUID customerId,
        LocalDate periodStart,
        LocalDate periodEnd,
        String reasonCode,
        UUID requestedBy)
        implements DomainEvent {}
