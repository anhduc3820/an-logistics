package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Sự kiện mang các điểm vị trí từ điện thoại tài xế khi đang trong ca và có đồng ý (BR-28, Đ-24). Phân hệ
 * {@code tracking} lắng nghe để ghi vào {@code tracking.location_points} nguồn {@code PHONE}.
 */
public record PhoneLocationsRecorded(
        int schemaVersion,
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        UUID shiftId,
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
