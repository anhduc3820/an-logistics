package vn.anlogistics.tms.tracking.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Nguồn vị trí của thiết bị giám sát hành trình (TRK-02, tab 6). Bản thật chờ chọn nhà cung cấp (ADR-08). */
public interface VehiclePositionProvider {

    /** Vị trí mới từ sau con trỏ; nhà cung cấp không hỗ trợ con trỏ thì trả vị trí hiện tại của mọi xe. */
    PositionBatch fetch(ProviderCursor cursor);

    /**
     * Quãng đường nhà cung cấp đo được; rỗng thì tự tính từ các điểm đã lưu. Được gọi trong giao dịch của nơi nhận
     * {@code TripCompleted}: bản gọi ra ngoài phải đặt hết giờ ngắn.
     */
    Optional<BigDecimal> distanceKm(String deviceId, Instant from, Instant to);

    record ProviderCursor(@Nullable String value) {}

    record PositionBatch(
            List<DevicePosition> positions,
            ProviderCursor next,
            @Nullable String rawJson) {

        public PositionBatch {
            positions = List.copyOf(positions);
        }
    }

    record DevicePosition(
            String deviceId,
            Instant recordedAt,
            double lat,
            double lon,
            @Nullable Float speedKmh,
            @Nullable Short headingDeg,
            @Nullable BigDecimal odometerKm) {}
}
