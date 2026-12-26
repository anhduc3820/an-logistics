package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Kế toán từ chối lần sửa số liệu (BR-22); {@code settlement} thôi coi kỳ còn lần sửa chờ duyệt (Đ-71). */
public record CorrectionRejected(UUID eventId, Instant occurredAt, UUID companyId, UUID correctionId, UUID tripId)
        implements DomainEvent {}
