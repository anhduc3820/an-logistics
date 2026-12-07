package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopPlanner;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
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
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Lõi DSP-01: tạo chuyến xe công ty ở {@code DRAFT} từ các đơn ({@code POST /trips}). Chỉ lấy điểm chưa thuộc chuyến
 * nào; đơn cha đã tách, đơn huỷ hoặc đã kết thúc bị chặn (BR-03).
 */
@Component
public class CreateTripUseCase {

    public record Command(
            List<UUID> orderIds,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt) {

        public Command {
            orderIds = orderIds.stream().distinct().toList();
        }
    }

    private final CompanyContext context;
    private final TripStore store;
    private final OrderApi orders;
    private final MasterdataApi masterdata;
    private final CodeGenerator codes;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CreateTripUseCase(
            CompanyContext context,
            TripStore store,
            OrderApi orders,
            MasterdataApi masterdata,
            CodeGenerator codes,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.orders = orders;
        this.masterdata = masterdata;
        this.codes = codes;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TripViews.TripDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (cmd.plannedStartAt() != null
                && cmd.plannedEndAt() != null
                && !cmd.plannedStartAt().isBefore(cmd.plannedEndAt())) {
            throw invalid("plannedEndAt", "INVALID_TIME_WINDOW", "Giờ kết thúc phải sau giờ bắt đầu");
        }
        var views = orders.dispatchViews(companyId, cmd.orderIds());
        var points = new HashMap<UUID, OrderApi.DispatchPoint>();
        views.forEach(o -> o.points().forEach(p -> points.put(p.id(), p)));
        var taken = store.pointsWithActiveTask(companyId, points.keySet());

        var candidates = new ArrayList<StopPlanner.Candidate>();
        var usable = new HashSet<UUID>();
        for (var order : views) {
            if (!orders.isOrderAssignable(companyId, order.id())) {
                continue;
            }
            for (var point : order.points()) {
                if (point.status().equals("UNPLANNED") && !taken.contains(point.id())) {
                    candidates.add(new StopPlanner.Candidate(
                            order.id(), point.id(), point.type().equals("PICKUP"), point.locationId()));
                    usable.add(order.id());
                }
            }
        }
        if (cmd.orderIds().isEmpty() || !usable.containsAll(cmd.orderIds())) {
            throw invalid("orderIds", "ORDER_NOT_ASSIGNABLE", "Có đơn không còn điểm nào gán được vào chuyến");
        }

        Instant now = Instant.now(clock);
        var trip = new TripStore.TripRow(
                ids.newId(),
                companyId,
                views.getFirst().branchId(),
                codes.next(companyId, CodePrefix.CX),
                TripKind.OWN,
                TripStatus.DRAFT,
                null,
                null,
                null,
                null,
                cmd.plannedStartAt(),
                cmd.plannedEndAt(),
                null,
                null,
                1,
                now,
                0);
        store.insertTrip(trip, actorId);

        int seq = 1;
        for (var planned : StopPlanner.plan(candidates)) {
            UUID stopId = ids.newId();
            store.insertStop(companyId, stop(companyId, stopId, trip.id(), seq++, planned, points), now, actorId);
            for (var task : planned.tasks()) {
                UUID taskId = ids.newId();
                insertTask(companyId, taskId, stopId, task, now, actorId);
                events.publishEvent(new StopTaskChanged(
                        ids.newId(),
                        now,
                        companyId,
                        task.orderId(),
                        task.orderPointId(),
                        taskId,
                        trip.id(),
                        StopTaskStatus.PENDING.name(),
                        TripStatus.DRAFT.name()));
            }
        }
        var view = TripViews.detail(store, trip);
        events.publishEvent(new AuditRecord(companyId, "TRIP_CREATED", "Trip", trip.id(), null, view, null, null));
        return view;
    }

    private void insertTask(
            UUID companyId, UUID taskId, UUID stopId, StopPlanner.Candidate task, Instant now, UUID actorId) {
        try {
            store.insertTask(
                    companyId,
                    new TripStore.TaskRow(
                            taskId,
                            stopId,
                            task.orderId(),
                            task.orderPointId(),
                            StopTaskStatus.PENDING,
                            ProofRequirements.NONE),
                    now,
                    actorId);
        } catch (DuplicateKeyException e) {
            // người khác vừa đưa điểm này vào chuyến khác (uq_stop_tasks_active)
            throw new BusinessRuleViolation(ErrorCode.DUPLICATE);
        }
    }

    private TripStore.StopRow stop(
            UUID companyId,
            UUID stopId,
            UUID tripId,
            int seq,
            StopPlanner.PlannedStop planned,
            Map<UUID, OrderApi.DispatchPoint> points) {
        var point = Objects.requireNonNull(points.get(planned.tasks().getFirst().orderPointId()));
        var location = point.locationId() == null
                ? null
                : masterdata.findLocation(companyId, point.locationId()).orElse(null);
        String address = point.addressText();
        Double lat = point.lat();
        Double lng = point.lng();
        if (location != null) {
            address = address != null ? address : location.addressText();
            if (lat == null || lng == null) {
                lat = location.lat();
                lng = location.lng();
            }
        }
        return new TripStore.StopRow(
                stopId,
                tripId,
                seq,
                point.locationId(),
                address,
                lat,
                lng,
                location == null ? null : location.geofenceRadiusM(),
                StopStatus.PENDING);
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
