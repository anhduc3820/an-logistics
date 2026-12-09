package vn.anlogistics.tms.shared.events.dispatch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Chuyến bắt đầu chạy ({@code ACCEPTED -> IN_PROGRESS} với xe công ty, hoặc {@code DRAFT -> IN_PROGRESS} với xe thuê
 * ngoài; tab 2, tab 4 § Sự kiện nghiệp vụ). Mang đủ thông tin cho {@code tracking}, {@code execution} và
 * {@code settlement} không cần gọi ngược {@code dispatch} (ADR-22, ADR-24).
 */
public record TripStarted(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        int schemaVersion,
        UUID tripId,
        String tripCode,
        String kind,
        @Nullable UUID vehicleId,
        @Nullable UUID trailerId,
        @Nullable UUID driverId,
        @Nullable UUID driverUserId,
        Instant startedAt,
        @Nullable BigDecimal odometerStartKm)
        implements CarriedStateEvent {

    public static final int SCHEMA_VERSION = 1;
}
