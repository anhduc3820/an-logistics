package vn.anlogistics.tms.tracking.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;

/**
 * {@code GET /fleet-map}: vị trí mới nhất của mọi xe của công ty (TRK-01). Trạng thái chuyến và điểm kế tiếp lấy từ
 * {@code /dispatch-board}, giao diện ghép theo {@code vehicleId} (Đ-24). Không cache: vị trí đổi nhanh và là dữ liệu cá
 * nhân (ADR-20).
 */
@Component
public class GetFleetMapUseCase {

    public record VehiclePosition(
            UUID vehicleId,
            String source,
            Instant recordedAt,
            double lat,
            double lon,
            @Nullable Float speedKmh,
            @Nullable Short headingDeg) {}

    private final CompanyContext context;
    private final TrackingLocationStore store;

    GetFleetMapUseCase(CompanyContext context, TrackingLocationStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MAP_VIEW)
    @Transactional(readOnly = true)
    public List<VehiclePosition> handle() {
        return store.lastPositions(context.requireCompanyId()).stream()
                .map(p -> new VehiclePosition(
                        p.vehicleId(), p.source(), p.recordedAt(), p.lat(), p.lon(), p.speedKmh(), p.headingDeg()))
                .toList();
    }
}
