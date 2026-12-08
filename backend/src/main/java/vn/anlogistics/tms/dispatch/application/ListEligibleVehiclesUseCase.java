package vn.anlogistics.tms.dispatch.application;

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
 * Mọi xe kèm lý do loại và cảnh báo cho một chuyến ({@code GET /trips/{id}/eligible-vehicles}, Đ-27). Đầu kéo được xét
 * cùng rơ-moóc {@code trailerId}; rơ-moóc được xét như thùng chở hàng.
 */
@Component
public class ListEligibleVehiclesUseCase {

    public record EligibleVehicleView(
            UUID vehicleId, String plate, String kind, List<String> reasons, List<String> warnings) {}

    private final CompanyContext context;
    private final TripStore store;
    private final FleetApi fleet;
    private final AssignmentCheck check;

    ListEligibleVehiclesUseCase(CompanyContext context, TripStore store, FleetApi fleet, AssignmentCheck check) {
        this.context = context;
        this.store = store;
        this.fleet = fleet;
        this.check = check;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional(readOnly = true)
    public List<EligibleVehicleView> handle(UUID tripId, @Nullable UUID trailerId) {
        UUID companyId = context.requireCompanyId();
        var trip = store.findById(companyId, tripId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var checkContext = check.context(trip);
        var vehicles = fleet.listVehicles(companyId);
        var trailer = vehicles.stream()
                .filter(v -> v.id().equals(trailerId))
                .findFirst()
                .orElse(null);
        return vehicles.stream()
                .map(v -> {
                    var result = check.vehicle(checkContext, v, v.kind().equals("TRACTOR") ? trailer : null)
                            .result();
                    return new EligibleVehicleView(v.id(), v.plate(), v.kind(), result.reasons(), result.warnings());
                })
                .toList();
    }
}
