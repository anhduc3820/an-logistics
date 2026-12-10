package vn.anlogistics.tms.shared.events.dispatch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Chuyến hoàn thành (tab 4 § Sự kiện nghiệp vụ, Đ-07, Đ-24). Mang đủ dữ liệu để {@code execution}, {@code tracking} và
 * {@code settlement} không gọi ngược {@code dispatch}.
 *
 * @param odometerEndKm {@code null} khi đồng hồ hỏng (BR-14)
 * @param loadedAtStart xe đã chở hàng lấy ở chuyến khác ngay từ lúc xuất phát
 * @param stops các điểm xe đã đến, theo thứ tự đến thực tế
 */
public record TripCompleted(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        int schemaVersion,
        UUID tripId,
        String tripCode,
        String kind,
        @Nullable UUID vehicleId,
        @Nullable String vehiclePlate,
        @Nullable UUID trailerId,
        @Nullable UUID driverId,
        @Nullable UUID driverUserId,
        @Nullable UUID carrierId,
        @Nullable String carrierPlate,
        @Nullable UUID vehicleTypeId,
        @Nullable Instant startedAt,
        Instant completedAt,
        @Nullable BigDecimal odometerStartKm,
        @Nullable BigDecimal odometerEndKm,
        boolean odometerBroken,
        boolean loadedAtStart,
        List<Stop> stops)
        implements CarriedStateEvent {

    public static final int SCHEMA_VERSION = 2;

    public TripCompleted {
        stops = List.copyOf(stops);
    }

    /**
     * @param loadedAfter xe rời điểm còn chở hàng, xét theo việc lấy và giao đã xong (Đ-41)
     * @param loadAfterKg khối lượng còn trên xe; {@code null} khi không đủ số liệu
     */
    public record Stop(
            UUID stopId,
            @Nullable Instant arrivedAt,
            @Nullable Instant departedAt,
            boolean loadedAfter,
            @Nullable BigDecimal loadAfterKg) {}
}
