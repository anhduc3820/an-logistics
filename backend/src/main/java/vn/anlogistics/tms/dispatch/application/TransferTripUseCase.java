package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopStatusCalculator;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.domain.TripTransferPlanner;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripTransferred;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * DSP-04, BR-26: xe hỏng giữa đường ({@code POST /trips/{id}/transfer}). Các việc chưa làm sang chuyến mới
 * {@code DRAFT} có {@code transferred_from_trip_id}; việc cũ và điểm cũ (khi mọi việc đã chuyển) sang
 * {@code TRANSFERRED}; chuyến cũ sang {@code TRANSFERRED}, rồi {@code COMPLETED} khi tài xế kết thúc phần đã làm
 * (Đ-04). Chuyến mới chưa có xe và tài xế: điều phối gán rồi gửi như mọi chuyến nháp.
 */
@Component
public class TransferTripUseCase {

    public record Command(
            UUID tripId,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            long version) {}

    /** Chuyến cũ và chuyến mới sau khi chuyển. */
    public record TransferTripResult(TripViews.TripDetailView oldTrip, TripViews.TripDetailView newTrip) {}

    private static final String REASON_GROUP = "INCIDENT";

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final TripPlanning planning;
    private final SettingsApi settings;
    private final CodeGenerator codes;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TransferTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            TripPlanning planning,
            SettingsApi settings,
            CodeGenerator codes,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.planning = planning;
        this.settings = settings;
        this.codes = codes;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TransferTripResult handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var trip = TripSupport.lock(store, companyId, cmd.tripId(), cmd.version());
        Trip.apply(trip.status(), trip.kind(), new TripTransition.Transfer());
        String reasonCode = requireReason(companyId, cmd);

        var stops = stopStore.findStops(companyId, trip.id());
        var tasks = stopStore.findTasks(companyId, trip.id());
        var plan = TripTransferPlanner.plan(
                stops.stream()
                        .map(s -> new TripTransferPlanner.StopItem(
                                s.id(), s.actualSeq() != null ? s.actualSeq() : s.seq(), s.seq()))
                        .toList(),
                tasks.stream()
                        .map(t -> new TripTransferPlanner.TaskItem(t.id(), t.stopId(), t.status()))
                        .toList());

        // khoá đơn: đơn huỷ sau đây chờ chuyển xong, rồi việc của nó được gỡ khỏi chuyến mới
        var moved = tasks.stream().filter(t -> plan.taskIds().contains(t.id())).toList();
        planning.requireActiveOrders(companyId, moved);

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);

        // việc cũ phải sang TRANSFERRED trước: chỉ mục uq_stop_tasks_active cho mỗi điểm đơn một việc hiệu lực
        moved.forEach(task -> stopStore.transferTask(companyId, task.id(), now));

        var newTrip = new TripStore.TripRow(
                ids.newId(),
                companyId,
                trip.branchId(),
                codes.next(companyId, CodePrefix.CX),
                TripKind.OWN,
                TripStatus.DRAFT,
                null,
                null,
                null,
                null,
                trip.plannedStartAt(),
                trip.plannedEndAt(),
                null,
                null,
                1,
                now,
                0);
        store.insertTrip(newTrip, actorId);
        store.setTransferredFrom(companyId, newTrip.id(), trip.id());

        var newEvents = new ArrayList<StopTaskChanged>();
        int seq = 1;
        for (UUID oldStopId : plan.stopIds()) {
            var oldStop = stops.stream()
                    .filter(s -> s.id().equals(oldStopId))
                    .findFirst()
                    .orElseThrow();
            UUID newStopId = ids.newId();
            stopStore.insertStop(
                    companyId,
                    new TripStore.StopRow(
                            newStopId,
                            newTrip.id(),
                            seq++,
                            oldStop.locationId(),
                            oldStop.addressText(),
                            oldStop.lat(),
                            oldStop.lng(),
                            oldStop.geofenceRadiusM(),
                            StopStatus.PENDING),
                    now,
                    actorId);
            for (var task : moved) {
                if (!task.stopId().equals(oldStopId)) {
                    continue;
                }
                UUID newTaskId = ids.newId();
                stopStore.insertTask(
                        companyId,
                        new TripStore.TaskRow(
                                newTaskId,
                                newStopId,
                                task.orderId(),
                                task.orderPointId(),
                                StopTaskStatus.PENDING,
                                task.proof()),
                        now,
                        actorId);
                // việc mới sau việc cũ một mili giây: order bỏ qua sự kiện cũ hơn lần đã áp dụng (Đ-37)
                newEvents.add(new StopTaskChanged(
                        ids.newId(),
                        now.plusMillis(1),
                        companyId,
                        task.orderId(),
                        task.orderPointId(),
                        newTaskId,
                        newTrip.id(),
                        StopTaskStatus.PENDING.name(),
                        TripStatus.DRAFT.name(),
                        null));
            }
        }
        for (var task : moved) {
            events.publishEvent(new StopTaskChanged(
                    ids.newId(),
                    now,
                    companyId,
                    task.orderId(),
                    task.orderPointId(),
                    task.id(),
                    trip.id(),
                    StopTaskStatus.TRANSFERRED.name(),
                    TripStatus.TRANSFERRED.name(),
                    null));
        }
        newEvents.forEach(events::publishEvent);

        recomputeOldStops(companyId, trip.id(), now);
        store.markTransferred(companyId, trip.id(), now, actorId);
        var transferredTrip = store.findById(companyId, trip.id()).orElseThrow();
        assignments.insertAssignment(
                companyId, trip.id(), "TRANSFERRED", transferredTrip, reasonCode, cmd.reasonNote(), now, actorId);

        var oldView = TripViews.detail(store, stopStore, transferredTrip);
        var newView = TripViews.detail(
                store, stopStore, store.findById(companyId, newTrip.id()).orElseThrow());
        events.publishEvent(new TripTransferred(
                ids.newId(),
                now,
                companyId,
                trip.id(),
                trip.code(),
                newTrip.id(),
                newTrip.code(),
                trip.driverUserId()));
        if (trip.driverUserId() != null) {
            events.publishEvent(
                    new TripChanged(ids.newId(), now, companyId, trip.id(), trip.code(), trip.driverUserId()));
        }
        events.publishEvent(new AuditRecord(
                companyId, "TRIP_TRANSFERRED", "Trip", trip.id(), before, oldView, reasonCode, cmd.reasonNote()));
        events.publishEvent(
                new AuditRecord(companyId, "TRIP_CREATED", "Trip", newTrip.id(), null, newView, null, null));
        return new TransferTripResult(oldView, newView);
    }

    private void recomputeOldStops(UUID companyId, UUID tripId, Instant now) {
        var tasks = stopStore.findTasks(companyId, tripId);
        for (var stop : stopStore.findStops(companyId, tripId)) {
            var statuses = tasks.stream()
                    .filter(t -> t.stopId().equals(stop.id()))
                    .map(TripStore.TaskRow::status)
                    .toList();
            var status = StopStatusCalculator.compute(stop.status(), statuses);
            if (status != stop.status()) {
                stopStore.updateStopStatus(companyId, stop.id(), status, now);
            }
        }
    }

    private String requireReason(UUID companyId, Command cmd) {
        var reason = settings.listActiveReasonCodes(companyId).stream()
                .filter(r -> REASON_GROUP.equals(r.groupCode()) && r.code().equals(cmd.reasonCode()))
                .findFirst()
                .orElseThrow(() -> invalidReason("Bắt buộc chọn lý do chuyển chuyến"));
        String note = cmd.reasonNote();
        if (reason.requiresNote() && (note == null || note.isBlank())) {
            throw invalidReason("Lý do này cần ghi chú");
        }
        return reason.code();
    }

    private static BusinessRuleViolation invalidReason(String message) {
        return new BusinessRuleViolation(
                ErrorCode.REASON_REQUIRED, List.of(new FieldViolation("reasonCode", "INVALID_REASON", message)));
    }
}
