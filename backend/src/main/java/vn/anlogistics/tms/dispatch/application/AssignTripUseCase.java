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
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripDispatched;
import vn.anlogistics.tms.shared.events.dispatch.TripRecalled;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Gán xe, rơ-moóc, tài xế cho chuyến {@code DRAFT}, hoặc đổi cho chuyến đã gửi, đã nhận, đang chạy (DSP-04) ({@code POST /trips/{id}/assign}); chép {@code driver_user_id}
 * (Đ-27). Không đạt BR-07/08 thì 422; cảnh báo BR-09 chưa xác nhận thì 409 và không ghi gì.
 */
@Component
public class AssignTripUseCase {

    public record Command(
            UUID tripId,
            UUID vehicleId,
            @Nullable UUID trailerId,
            UUID driverId,
            List<String> acknowledgedWarnings,
            long version) {}

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final FleetApi fleet;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final AssignmentCheck check;
    private final IdGenerator ids;

    AssignTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            FleetApi fleet,
            Clock clock,
            ApplicationEventPublisher events,
            AssignmentCheck check,
            IdGenerator ids) {
        this.ids = ids;
        this.check = check;
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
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
        boolean running = trip.status() == TripStatus.DISPATCHED
                || trip.status() == TripStatus.ACCEPTED
                || trip.status() == TripStatus.IN_PROGRESS;
        if (trip.kind() != TripKind.OWN || !(trip.status() == TripStatus.DRAFT || running)) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        // DSP-04: tài xế đã nhận hoặc đang chạy thì không đổi người lái, dùng chuyển chuyến (BR-26, Đ-40)
        boolean driverChanged = !cmd.driverId().equals(trip.driverId());
        if (running && driverChanged && trip.status() != TripStatus.DISPATCHED) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        var vehicle = requireVehicle(companyId, cmd.vehicleId(), "vehicleId", false);
        var trailer = cmd.trailerId() == null ? null : requireVehicle(companyId, cmd.trailerId(), "trailerId", true);
        var driver = fleet.findDriver(companyId, cmd.driverId())
                .filter(d -> !d.archived())
                .orElseThrow(() -> invalid("driverId", "DRIVER_NOT_FOUND", "Không tìm thấy tài xế"));

        check.lockResources(companyId, vehicle.id(), trailer == null ? null : trailer.id(), driver.id());
        var warnings = check.require(check.context(trip), vehicle, trailer, driver);
        if (warnings.stream().anyMatch(w -> !cmd.acknowledgedWarnings().contains(w.code()))) {
            throw new BusinessRuleViolation(ErrorCode.WARNINGS_NOT_ACKNOWLEDGED, warnings);
        }

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);
        store.assign(
                companyId, trip.id(), cmd.vehicleId(), cmd.trailerId(), driver.id(), driver.userId(), now, actorId);
        if (running && driverChanged) {
            store.markDispatched(companyId, trip.id(), now, actorId); // người lái mới phải xem và nhận lại
        }
        var after = store.findById(companyId, trip.id()).orElseThrow();
        var acknowledged =
                warnings.stream().map(FieldViolation::code).distinct().toList();
        assignments.insertAssignment(companyId, trip.id(), "ASSIGNED", after, null, null, acknowledged, now, actorId);
        var view = TripViews.detail(store, stopStore, after);
        notifyDrivers(companyId, trip, driver.userId(), driverChanged, now);
        events.publishEvent(new AuditRecord(companyId, "TRIP_ASSIGNED", "Trip", trip.id(), before, view, null, null));
        return view;
    }

    /** Chuyến đang ở chỗ tài xế mà đổi xe hoặc người lái: báo người lái mới, thu hồi bên người lái cũ (Đ-40). */
    private void notifyDrivers(
            UUID companyId, TripStore.TripRow trip, UUID newDriverUserId, boolean driverChanged, Instant now) {
        if (!trip.status().isWithDriver()) {
            return;
        }
        if (driverChanged && trip.driverUserId() != null) {
            events.publishEvent(
                    new TripRecalled(ids.newId(), now, companyId, trip.id(), trip.code(), trip.driverUserId()));
            events.publishEvent(
                    new TripDispatched(ids.newId(), now, companyId, trip.id(), trip.code(), newDriverUserId));
        } else {
            events.publishEvent(new TripChanged(ids.newId(), now, companyId, trip.id(), trip.code(), newDriverUserId));
        }
    }

    /** Rơ-moóc chỉ gán vào ô rơ-moóc, xe kéo và xe tải chỉ gán vào ô xe. */
    private FleetApi.VehicleInfo requireVehicle(UUID companyId, UUID vehicleId, String field, boolean trailer) {
        var vehicle = fleet.findVehicle(companyId, vehicleId)
                .filter(v -> !v.archived())
                .orElseThrow(() -> invalid(field, "VEHICLE_NOT_FOUND", "Không tìm thấy xe"));
        if (vehicle.kind().equals("TRAILER") != trailer) {
            throw invalid(field, "VEHICLE_KIND_INVALID", "Loại xe không đúng ô gán");
        }
        return vehicle;
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
