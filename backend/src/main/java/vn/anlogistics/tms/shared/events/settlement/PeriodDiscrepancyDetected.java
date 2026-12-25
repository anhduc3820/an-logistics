package vn.anlogistics.tms.shared.events.settlement;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Có thay đổi đến sau khi kỳ đã chốt, hoặc sai lệch đang mở đổi nội dung (BR-24, Đ-68); {@code notification} báo người có
 * {@code period.close}. Không mang giá trị thay đổi.
 */
public record PeriodDiscrepancyDetected(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID periodId,
        UUID orderId,
        LocalDate periodStart,
        LocalDate periodEnd)
        implements DomainEvent {}
