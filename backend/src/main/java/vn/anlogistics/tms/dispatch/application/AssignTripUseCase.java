package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Gán xe, rơ-moóc, tài xế cho chuyến {@code DRAFT} ({@code POST /trips/{id}/assign}); chép {@code driver_user_id}
 * (Đ-27). Kiểm BR-07/08/09 thuộc P10.
 */
@Component
public class AssignTripUseCase {

    public record Command(
            UUID tripId, UUID vehicleId, @Nullable UUID trailerId, UUID driverId, long version) {}

    private final CompanyContext context;
    private final TripStore store;
    private final FleetApi fleet;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    AssignTripUseCase(
            CompanyContext context, TripStore store, FleetApi fleet, Clock clock, ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.fleet = fleet;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TripViews.TripDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var trip = TripSupport.lock(store, companyId, cmd.tripId(), cmd.version());
        if (trip.status() != TripStatus.DRAFT || trip.kind() != TripKind.OWN) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        // P10 thêm EligibilityPolicy (BR-07, BR-08, BR-09)
        requireVehicle(companyId, cmd.vehicleId(), "vehicleId", false);
        if (cmd.trailerId() != null) {
            requireVehicle(companyId, cmd.trailerId(), "trailerId", true);
        }
        var driver = fleet.findDriver(companyId, cmd.driverId())
                .filter(d -> !d.archived())
                .orElseThrow(() -> invalid("driverId", "DRIVER_NOT_FOUND", "Không tìm thấy tài xế"));

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, trip);
        store.assign(
                companyId, trip.id(), cmd.vehicleId(), cmd.trailerId(), driver.id(), driver.userId(), now, actorId);
        var after = store.findById(companyId, trip.id()).orElseThrow();
        store.insertAssignment(companyId, trip.id(), "ASSIGNED", after, null, null, now, actorId);
        var view = TripViews.detail(store, after);
        events.publishEvent(new AuditRecord(companyId, "TRIP_ASSIGNED", "Trip", trip.id(), before, view, null, null));
        return view;
    }

    /** Rơ-moóc chỉ gán vào ô rơ-moóc, xe kéo và xe tải chỉ gán vào ô xe. */
    private void requireVehicle(UUID companyId, UUID vehicleId, String field, boolean trailer) {
        var vehicle = fleet.findVehicle(companyId, vehicleId)
                .filter(v -> !v.archived())
                .orElseThrow(() -> invalid(field, "VEHICLE_NOT_FOUND", "Không tìm thấy xe"));
        if (vehicle.kind().equals("TRAILER") != trailer) {
            throw invalid(field, "VEHICLE_KIND_INVALID", "Loại xe không đúng ô gán");
        }
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
