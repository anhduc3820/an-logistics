package vn.anlogistics.tms.shared.events.tracking;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Xe đang có chuyến mà không có vị trí mới quá ngưỡng (tab 4 § Sự kiện nghiệp vụ, Đ-24). */
public record VehiclePositionStale(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID vehicleId,
        UUID tripId,
        @Nullable Instant lastRecordedAt) implements DomainEvent {}
