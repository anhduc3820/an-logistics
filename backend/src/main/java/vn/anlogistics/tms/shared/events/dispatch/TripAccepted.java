package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài xế nhận chuyến. */
public record TripAccepted(
        UUID eventId, Instant occurredAt, UUID companyId, UUID tripId, String tripCode, UUID driverUserId)
        implements DomainEvent {}
