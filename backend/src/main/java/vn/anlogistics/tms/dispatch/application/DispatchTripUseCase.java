package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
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

/** Gửi chuyến cho tài xế ({@code POST /trips/{id}/dispatch}); chép yêu cầu bằng chứng vào từng việc (Đ-24). */
@Component
public class DispatchTripUseCase {

    public record Command(UUID tripId, long version) {}

    private final CompanyContext context;
    private final TripStore store;
    private final OrderApi orders;
    private final MasterdataApi masterdata;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final AssignmentCheck check;

    DispatchTripUseCase(
            CompanyContext context,
            TripStore store,
            OrderApi orders,
            MasterdataApi masterdata,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            AssignmentCheck check) {
        this.check = check;
        this.context = context;
        this.store = store;
        this.orders = orders;
        this.masterdata = masterdata;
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
        UUID driverUserId = trip.driverUserId();
        if (driverUserId == null || trip.vehicleId() == null) {
            throw invalid("driverId", "TRIP_NOT_ASSIGNED", "Chuyến chưa gán xe và tài xế");
        }
        var pending = store.findTasks(companyId, trip.id()).stream()
                .filter(t -> t.status() == StopTaskStatus.PENDING)
                .toList();
        if (pending.isEmpty()) {
            throw invalid("stops", "TRIP_HAS_NO_TASK", "Chuyến không còn việc nào");
        }

        // giấy tờ, trạng thái xe và tài xế có thể đã đổi từ lúc gán (Đ-38)
        check.requireAssigned(trip);

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, trip);
        copyProofRequirements(companyId, pending, now, actorId);
        store.markDispatched(companyId, trip.id(), now, actorId);
        store.insertAssignment(companyId, trip.id(), "DISPATCHED", trip, null, null, now, actorId);
        var view = TripViews.detail(store, store.findById(companyId, trip.id()).orElseThrow());
        events.publishEvent(new TripDispatched(ids.newId(), now, companyId, trip.id(), trip.code(), driverUserId));
        events.publishEvent(new AuditRecord(companyId, "TRIP_DISPATCHED", "Trip", trip.id(), before, view, null, null));
        return view;
    }

    private void copyProofRequirements(UUID companyId, List<TripStore.TaskRow> tasks, Instant now, UUID actorId) {
        var views = orders.dispatchViews(
                companyId,
                tasks.stream().map(TripStore.TaskRow::orderId).distinct().toList());
        Map<UUID, ProofRequirements> byPoint = new HashMap<>();
        for (var order : views) {
            var rules = masterdata.findCustomerProofRules(companyId, order.customerId());
            for (var point : order.points()) {
                byPoint.put(
                        point.id(),
                        rules.map(r -> ProofRequirements.of(
                                        point.type().equals("PICKUP"),
                                        r.pickupMinPhotos(),
                                        r.deliveryMinPhotos(),
                                        r.signatureRequired(),
                                        r.documentPhotoRequired(),
                                        r.recipientNameRequired(),
                                        r.paperworkRequired()))
                                .orElse(ProofRequirements.NONE));
            }
        }
        for (var task : tasks) {
            store.updateProof(
                    companyId,
                    task.id(),
                    byPoint.getOrDefault(task.orderPointId(), ProofRequirements.NONE),
                    now,
                    actorId);
        }
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
