package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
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
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Sửa chuyến ({@code PUT /trips/{id}}, DSP-01): thêm, bớt đơn, sắp lại điểm, đổi giờ. Việc đang có được giữ nguyên;
 * điểm đã đến không đổi chỗ. Chuyến đã gán được kiểm lại BR-07/08/09 (Đ-38).
 */
@Component
public class UpdateTripUseCase {

    /**
     * @param orderIds mọi đơn của chuyến sau khi sửa
     * @param stopSequence thứ tự mới của toàn bộ điểm đang có; điểm của đơn mới nối cuối
     */
    public record Command(
            UUID tripId,
            List<UUID> orderIds,
            @Nullable List<UUID> stopSequence,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            List<String> acknowledgedWarnings,
            TripViews.@Nullable Outsource outsource,
            long version) {

        public Command {
            orderIds = orderIds.stream().distinct().toList();
        }
    }

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final TripPlanning planning;
    private final TripOrderChanges changes;
    private final AssignmentCheck check;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final OutsourceCheck outsourceCheck;

    UpdateTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            TripPlanning planning,
            TripOrderChanges changes,
            AssignmentCheck check,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events,
            OutsourceCheck outsourceCheck) {
        this.outsourceCheck = outsourceCheck;
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.planning = planning;
        this.changes = changes;
        this.check = check;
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
        if (!isEditable(trip.status()) || (cmd.outsource() != null && trip.status() != TripStatus.DRAFT)) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        TripSupport.requireValidTimes(cmd.plannedStartAt(), cmd.plannedEndAt());

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);
        var removed = removeOrders(trip, cmd.orderIds(), now);
        boolean reordered = reorder(trip, cmd.stopSequence(), now);
        var added = addOrders(trip, cmd.orderIds(), before, now, actorId);
        // đổi nhà xe, biển số chỉ khi còn nháp; kind của chuyến không đổi
        boolean recarried = false;
        if (cmd.outsource() != null) {
            var carrier = outsourceCheck.require(companyId, trip.kind(), cmd.outsource());
            if (carrier != null) {
                recarried = !samePaper(store.findCarrier(companyId, trip.id()), carrier);
                store.setCarrier(companyId, trip.id(), carrier);
            }
        }

        boolean changed = removed || reordered || recarried || !added.isEmpty();
        boolean retimed =
                !same(trip.plannedStartAt(), cmd.plannedStartAt()) || !same(trip.plannedEndAt(), cmd.plannedEndAt());
        store.applyEdit(companyId, trip.id(), cmd.plannedStartAt(), cmd.plannedEndAt(), changed, now, actorId);
        var after = store.findById(companyId, trip.id()).orElseThrow();
        recheck(after, cmd.acknowledgedWarnings(), now, actorId);

        var view = TripViews.detail(store, stopStore, after);
        UUID driverUserId = after.driverUserId();
        if ((changed || retimed) && after.status().isWithDriver() && driverUserId != null) {
            events.publishEvent(new TripChanged(ids.newId(), now, companyId, trip.id(), trip.code(), driverUserId));
        }
        events.publishEvent(new AuditRecord(companyId, "TRIP_UPDATED", "Trip", trip.id(), before, view, null, null));
        return view;
    }

    /** Phần của nhà xe được in trên giấy vận tải (Đ-18); số điện thoại không in. */
    private static boolean samePaper(TripStore.Carrier before, TripStore.Carrier after) {
        return Objects.equals(before.carrierId(), after.carrierId())
                && Objects.equals(before.plate(), after.plate())
                && Objects.equals(before.driverName(), after.driverName());
    }

    private static boolean isEditable(TripStatus status) {
        return status == TripStatus.DRAFT
                || status == TripStatus.DISPATCHED
                || status == TripStatus.ACCEPTED
                || status == TripStatus.IN_PROGRESS;
    }

    private boolean removeOrders(TripStore.TripRow trip, List<UUID> keep, Instant now) {
        var dropped = activeTasks(trip).stream()
                .filter(t -> !keep.contains(t.orderId()))
                .toList();
        if (dropped.stream().anyMatch(t -> t.status() != StopTaskStatus.PENDING)) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        for (var task : dropped) {
            stopStore.cancelTask(trip.companyId(), task.id(), now);
            events.publishEvent(new StopTaskChanged(
                    ids.newId(),
                    now,
                    trip.companyId(),
                    task.orderId(),
                    task.orderPointId(),
                    task.id(),
                    trip.id(),
                    StopTaskStatus.CANCELLED.name(),
                    trip.status().name(),
                    null));
        }
        changes.recomputeStops(trip.companyId(), trip.id(), dropped, now);
        return !dropped.isEmpty();
    }

    private boolean reorder(TripStore.TripRow trip, @Nullable List<UUID> sequence, Instant now) {
        if (sequence == null) {
            return false;
        }
        var stops = stopStore.findStops(trip.companyId(), trip.id());
        var current = stops.stream().map(TripStore.StopRow::id).toList();
        if (sequence.size() != current.size() || !new HashSet<>(sequence).equals(new HashSet<>(current))) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "stopSequence", "STOP_SEQUENCE_INVALID", "Thứ tự phải gồm đúng các điểm đang có")));
        }
        for (int i = 0; i < stops.size(); i++) {
            var status = stops.get(i).status();
            boolean fixed = status != StopStatus.PENDING && status != StopStatus.CANCELLED;
            if (fixed && !sequence.get(i).equals(stops.get(i).id())) {
                throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
            }
        }
        if (sequence.equals(current)) {
            return false;
        }
        for (int i = 0; i < sequence.size(); i++) {
            stopStore.updateStopSeq(trip.companyId(), sequence.get(i), i + 1, now);
        }
        return true;
    }

    private List<TripStore.TaskRow> addOrders(
            TripStore.TripRow trip, List<UUID> orderIds, TripViews.TripDetailView before, Instant now, UUID actorId) {
        var present = before.stops().stream()
                .flatMap(s -> s.tasks().stream())
                .filter(t -> t.status() != StopTaskStatus.CANCELLED && t.status() != StopTaskStatus.TRANSFERRED)
                .map(TripViews.TripTaskView::orderId)
                .collect(Collectors.toSet());
        var fresh = orderIds.stream().filter(id -> !present.contains(id)).toList();
        if (fresh.isEmpty()) {
            return List.of();
        }
        var selection = planning.select(trip.companyId(), fresh);
        int nextSeq = before.stops().stream()
                        .mapToInt(TripViews.TripStopView::seq)
                        .max()
                        .orElse(0)
                + 1;
        var added = planning.append(trip.companyId(), trip.id(), trip.status(), selection, nextSeq, now, actorId);
        // việc thêm sau khi đã gửi cũng phải có yêu cầu bằng chứng (Đ-24)
        if (trip.status() != TripStatus.DRAFT) {
            planning.copyProofRequirements(trip.companyId(), added, now, actorId);
        }
        return added;
    }

    private void recheck(TripStore.TripRow trip, List<String> acknowledged, Instant now, UUID actorId) {
        var codes = check.requireAcknowledged(trip, acknowledged);
        if (codes.isEmpty()) {
            return;
        }
        assignments.insertAssignment(trip.companyId(), trip.id(), "ASSIGNED", trip, null, null, codes, now, actorId);
    }

    private List<TripStore.TaskRow> activeTasks(TripStore.TripRow trip) {
        return stopStore.findTasks(trip.companyId(), trip.id()).stream()
                .filter(t -> t.status() != StopTaskStatus.CANCELLED && t.status() != StopTaskStatus.TRANSFERRED)
                .toList();
    }

    /** DB lưu tới micro giây nên so tới mili giây. */
    private static boolean same(@Nullable Instant stored, @Nullable Instant requested) {
        if (stored == null || requested == null) {
            return stored == requested;
        }
        return stored.toEpochMilli() == requested.toEpochMilli();
    }
}
