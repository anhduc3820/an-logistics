package vn.anlogistics.tms.dispatch.application;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Mọi tài xế kèm lý do loại và cảnh báo ({@code GET /trips/{id}/eligible-drivers}, Đ-27). GPLX xét theo xe
 * {@code vehicleId} (mặc định xe của chuyến). Có họ tên: không cache, không ghi log.
 */
@Component
public class ListEligibleDriversUseCase {

    public record EligibleDriverView(
            UUID driverId, String fullName, List<String> reasons, List<String> warnings, boolean defaultForVehicle) {}

    private final CompanyContext context;
    private final TripStore store;
    private final FleetApi fleet;
    private final AssignmentCheck check;

    ListEligibleDriversUseCase(CompanyContext context, TripStore store, FleetApi fleet, AssignmentCheck check) {
        this.context = context;
        this.store = store;
        this.fleet = fleet;
        this.check = check;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional(readOnly = true)
    public List<EligibleDriverView> handle(UUID tripId, @Nullable UUID vehicleId, @Nullable UUID trailerId) {
        UUID companyId = context.requireCompanyId();
        var trip = store.findById(companyId, tripId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var checkContext = check.context(trip);
        var vehicle = find(companyId, vehicleId != null ? vehicleId : trip.vehicleId());
        var trailer = find(companyId, vehicleId != null ? trailerId : trip.trailerId());
        return fleet.listDrivers(companyId).stream()
                .map(d -> {
                    var result = check.driver(checkContext, d, vehicle, trailer).result();
                    return new EligibleDriverView(
                            d.id(),
                            fleet.findDriverName(companyId, d.id()).orElse(""),
                            result.reasons(),
                            result.warnings(),
                            vehicle != null && d.id().equals(vehicle.defaultDriverId()));
                })
                .sorted(Comparator.comparing(EligibleDriverView::defaultForVehicle)
                        .reversed())
                .toList();
    }

    private FleetApi.@Nullable VehicleInfo find(UUID companyId, @Nullable UUID vehicleId) {
        return vehicleId == null
                ? null
                : fleet.findVehicle(companyId, vehicleId).orElse(null);
    }
}
