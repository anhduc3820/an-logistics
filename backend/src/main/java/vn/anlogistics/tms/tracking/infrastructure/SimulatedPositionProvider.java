package vn.anlogistics.tms.tracking.infrastructure;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.tracking.domain.VehiclePositionProvider;

/** Xe giả chạy theo một tuyến mẫu (tab 6); vị trí tính từ đồng hồ nên lặp lại được trong kiểm thử. */
@Component
@ConditionalOnProperty(name = "tms.tracking.provider", havingValue = "simulated")
class SimulatedPositionProvider implements VehiclePositionProvider {

    private static final int STEP_SECONDS = 30;

    // Long Hậu → Nhà Bè → Quận 7 → Quận 4 rồi quay lại
    private static final List<double[]> ROUTE = List.of(
            new double[] {10.6389, 106.7296},
            new double[] {10.6652, 106.7332},
            new double[] {10.6950, 106.7361},
            new double[] {10.7294, 106.7217},
            new double[] {10.7579, 106.7040},
            new double[] {10.7294, 106.7217},
            new double[] {10.6950, 106.7361},
            new double[] {10.6652, 106.7332});

    private final DeviceStore devices;
    private final Clock clock;

    SimulatedPositionProvider(DeviceStore devices, Clock clock) {
        this.devices = devices;
        this.clock = clock;
    }

    @Override
    public PositionBatch fetch(ProviderCursor cursor) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS);
        var positions = devices.activeDeviceIds().stream()
                .map(deviceId -> position(deviceId, now))
                .toList();
        return new PositionBatch(
                positions,
                new ProviderCursor(now.toString()),
                "{\"provider\":\"simulated\",\"count\":" + positions.size() + "}");
    }

    @Override
    public Optional<BigDecimal> distanceKm(String deviceId, Instant from, Instant to) {
        return Optional.empty();
    }

    private static DevicePosition position(String deviceId, Instant now) {
        long step = Math.floorDiv(now.getEpochSecond(), STEP_SECONDS) + Math.floorMod(deviceId.hashCode(), 97);
        var point = ROUTE.get((int) Math.floorMod(step, (long) ROUTE.size()));
        return new DevicePosition(deviceId, now, point[0], point[1], 35f, null, null);
    }
}
