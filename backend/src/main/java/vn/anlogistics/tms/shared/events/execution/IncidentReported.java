package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài xế báo sự cố (DRV-08; tab 4 § Sự kiện nghiệp vụ). */
public record IncidentReported(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        @Nullable UUID tripId,
        UUID incidentId,
        UUID sourceEventId,
        String incidentType)
        implements DomainEvent {}
