package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài xế từ chối chuyến; chuyến đã về nháp (BR-29). */
public record TripRejected(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID tripId,
        String tripCode,
        UUID driverUserId,
        String reasonCode)
        implements DomainEvent {}
