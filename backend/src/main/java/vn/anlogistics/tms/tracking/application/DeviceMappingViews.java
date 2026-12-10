package vn.anlogistics.tms.tracking.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class DeviceMappingViews {

    private DeviceMappingViews() {}

    public record DeviceMappingView(
            String deviceId, UUID vehicleId, @Nullable String plate, Instant activeFrom) {}
}
