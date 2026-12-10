package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài xế bấm SOS (DRV-08, Đ-19). */
public record SosRaised(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        @Nullable UUID tripId,
        UUID incidentId,
        UUID sourceEventId)
        implements DomainEvent {}
