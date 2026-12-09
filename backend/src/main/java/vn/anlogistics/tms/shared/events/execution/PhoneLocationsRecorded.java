package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Sự kiện mang các điểm vị trí từ điện thoại tài xế khi đang trong ca và có đồng ý (BR-28, Đ-24). Phân hệ
 * {@code tracking} lắng nghe để ghi vào {@code tracking.location_points} nguồn {@code PHONE}. {@code vehicleId} và
 * {@code tripId} là xe và chuyến đang chạy của tài xế lúc nhận (rỗng nếu không có chuyến; Đ-40).
 */
public record PhoneLocationsRecorded(
        int schemaVersion,
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        UUID shiftId,
        @Nullable UUID vehicleId,
        @Nullable UUID tripId,
        List<Point> points)
        implements CarriedStateEvent {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    public PhoneLocationsRecorded {
        points = List.copyOf(points);
    }

    public record Point(
            Instant recordedAt,
            double lat,
            double lon,
            @Nullable Integer accuracyM) {}
}
