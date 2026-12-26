package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.TripDispatched;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Gửi chuyến cho tài xế ({@code POST /trips/{id}/dispatch}); chép yêu cầu bằng chứng vào từng việc (Đ-24). Chuyến thuê
 * ngoài không có tài xế dùng app nên đi thẳng sang {@code IN_PROGRESS} (DSP-05, Đ-42).
 */
@Component
public class DispatchTripUseCase {

    /** @param acknowledgedWarnings mã BR-09 điều phối vừa xác nhận; chuyến thuê ngoài bỏ qua */
    public record Command(UUID tripId, List<String> acknowledgedWarnings, long version) {}

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final TripPlanning planning;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final AssignmentCheck check;
    private final DriverStopActions stops;

    DispatchTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            TripPlanning planning,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            AssignmentCheck check,
            DriverStopActions stops) {
        this.stops = stops;
        this.check = check;
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.planning = planning;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TripViews.TripDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var trip = TripSupport.lock(store, companyId, cmd.tripId(), cmd.version());
        Trip.apply(trip.status(), trip.kind(), new TripTransition.Dispatch());
        if (trip.kind() == TripKind.OUTSOURCED) {
            return startOutsourced(trip, actorId);
        }
        UUID driverUserId = trip.driverUserId();
        if (driverUserId == null || trip.vehicleId() == null) {
            throw invalid("driverId", "TRIP_NOT_ASSIGNED", "Chuyến chưa gán xe và tài xế");
        }
        var pending = requirePendingTasks(trip);

        // giấy tờ, trạng thái, lịch và ngày nghỉ có thể đã đổi từ lúc gán (Đ-38, Đ-64)
        var acknowledged = check.requireAcknowledged(trip, cmd.acknowledgedWarnings());

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);
        planning.copyProofRequirements(companyId, pending, now, actorId);
        store.markDispatched(companyId, trip.id(), now, actorId);
        assignments.insertAssignment(companyId, trip.id(), "DISPATCHED", trip, null, null, acknowledged, now, actorId);
        var view = TripViews.detail(
                store, stopStore, store.findById(companyId, trip.id()).orElseThrow());
        events.publishEvent(new TripDispatched(ids.newId(), now, companyId, trip.id(), trip.code(), driverUserId));
        events.publishEvent(new AuditRecord(companyId, "TRIP_DISPATCHED", "Trip", trip.id(), before, view, null, null));
        return view;
    }

    /** Xe thuê ngoài không có tài xế dùng app: xuất phát là chạy luôn, mốc giờ về sau nhập bù (Đ-42). */
    private TripViews.TripDetailView startOutsourced(TripStore.TripRow trip, UUID actorId) {
        UUID companyId = trip.companyId();
        var pending = requirePendingTasks(trip);
        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);
        planning.copyProofRequirements(companyId, pending, now, actorId);
        store.markStarted(companyId, trip.id(), null, now, now, actorId);
        stops.promoteEnRouteIfNeeded(companyId, trip.id(), TripStatus.IN_PROGRESS, now);
        stops.publishStarted(trip, null, now, now);
        var view = TripViews.detail(
                store, stopStore, store.findById(companyId, trip.id()).orElseThrow());
        events.publishEvent(new AuditRecord(companyId, "TRIP_DISPATCHED", "Trip", trip.id(), before, view, null, null));
        return view;
    }

    private List<TripStore.TaskRow> requirePendingTasks(TripStore.TripRow trip) {
        var pending = stopStore.findTasks(trip.companyId(), trip.id()).stream()
                .filter(t -> t.status() == StopTaskStatus.PENDING)
                .toList();
        if (pending.isEmpty()) {
            throw invalid("stops", "TRIP_HAS_NO_TASK", "Chuyến không còn việc nào");
        }
        planning.requireActiveOrders(trip.companyId(), pending);
        return pending;
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
