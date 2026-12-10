package vn.anlogistics.tms.shared.events.tracking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Đo xong quãng đường một chuyến (tab 4 § Sự kiện nghiệp vụ, Đ-24).
 *
 * @param totalKm {@code null} khi không đủ vị trí của thiết bị
 * @param legs chặng tới từng điểm đã đến; rỗng khi {@code distanceUnavailable}
 */
public record TripDistanceMeasured(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID tripId,
        @Nullable BigDecimal totalKm,
        List<Leg> legs,
        boolean distanceUnavailable)
        implements DomainEvent {

    public TripDistanceMeasured {
        legs = List.copyOf(legs);
    }

    /** @param loaded xe chở hàng trên chặng này */
    public record Leg(UUID stopId, BigDecimal km, boolean loaded) {}
}
