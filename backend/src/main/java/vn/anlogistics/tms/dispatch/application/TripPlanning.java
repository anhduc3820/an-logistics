package vn.anlogistics.tms.dispatch.application;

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
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopPlanner;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;

/** Đưa đơn vào chuyến: chọn điểm gán được, tạo điểm dừng và việc, chép yêu cầu bằng chứng (Đ-24, Đ-37). */
@Component
class TripPlanning {

    /** Các điểm gán được của một nhóm đơn. */
    record Selection(
            List<OrderApi.DispatchOrder> orders,
            List<StopPlanner.Candidate> candidates,
            Map<UUID, OrderApi.DispatchPoint> points) {}

    private final TripStopStore stopStore;
    private final OrderApi orders;
    private final MasterdataApi masterdata;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    TripPlanning(
            TripStopStore stopStore,
            OrderApi orders,
            MasterdataApi masterdata,
            IdGenerator ids,
            ApplicationEventPublisher events) {
        this.stopStore = stopStore;
        this.orders = orders;
        this.masterdata = masterdata;
        this.ids = ids;
        this.events = events;
    }

    /**
     * Điểm chưa thuộc chuyến nào của các đơn. Đơn nào không còn điểm gán được (đơn cha đã tách, đơn huỷ hoặc đã kết
     * thúc) thì 422 {@code ORDER_NOT_ASSIGNABLE} (BR-03).
     */
    Selection select(UUID companyId, List<UUID> orderIds) {
        // đơn vừa bị huỷ hoặc vừa vào chuyến khác phải thấy được ở các lần đọc bên dưới
        orders.lockForPlanning(companyId, orderIds);
        var views = orders.dispatchViews(companyId, orderIds);
        var points = new HashMap<UUID, OrderApi.DispatchPoint>();
        views.forEach(o -> o.points().forEach(p -> points.put(p.id(), p)));
        var taken = stopStore.pointsWithActiveTask(companyId, points.keySet());

        var candidates = new ArrayList<StopPlanner.Candidate>();
        var usable = new HashSet<UUID>();
        for (var order : views) {
            if (!orders.isOrderAssignable(companyId, order.id()) || awaitsNewPickup(order)) {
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
        if (!usable.containsAll(orderIds)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "orderIds", "ORDER_NOT_ASSIGNABLE", "Có đơn không còn điểm nào gán được vào chuyến")));
        }
        return new Selection(views, candidates, points);
    }

    /** Đơn huỷ mà việc của nó chưa kịp gỡ khỏi chuyến thì chưa gửi hay chuyển được: tài xế sẽ đi lấy hàng đã huỷ (BR-04). */
    void requireActiveOrders(UUID companyId, List<TripStore.TaskRow> pending) {
        var orderIds =
                pending.stream().map(TripStore.TaskRow::orderId).distinct().toList();
        var cancelled = orders.lockForPlanning(companyId, orderIds).stream()
                .filter(OrderApi.LockedOrder::cancelled)
                .map(o -> new FieldViolation("orderIds", "ORDER_CANCELLED", "Đơn " + o.code() + " đã huỷ"))
                .toList();
        if (!cancelled.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION, cancelled);
        }
    }

    /** Điểm lấy thất bại, chưa hẹn lại và chưa điểm lấy nào khác có hàng: chưa có gì để giao (Đ-63, DEC-08). */
    private static boolean awaitsNewPickup(OrderApi.DispatchOrder order) {
        var pickups = order.points().stream()
                .filter(p -> p.type().equals("PICKUP"))
                .map(OrderApi.DispatchPoint::status)
                .toList();
        return pickups.contains("FAILED") && !pickups.contains("DONE") && !pickups.contains("DONE_WITH_ISSUES");
    }

    /**
     * Thêm điểm dừng và việc vào cuối chuyến, từ số thứ tự {@code firstSeq}.
     *
     * @return các việc vừa tạo
     */
    List<TripStore.TaskRow> append(
            UUID companyId,
            UUID tripId,
            TripStatus tripStatus,
            Selection selection,
            int firstSeq,
            Instant now,
            @Nullable UUID actorId) {
        var added = new ArrayList<TripStore.TaskRow>();
        int seq = firstSeq;
        for (var planned : StopPlanner.plan(selection.candidates())) {
            UUID stopId = ids.newId();
            stopStore.insertStop(companyId, stop(companyId, stopId, tripId, seq++, planned, selection), now, actorId);
            for (var candidate : planned.tasks()) {
                var task = new TripStore.TaskRow(
                        ids.newId(),
                        stopId,
                        candidate.orderId(),
                        candidate.orderPointId(),
                        StopTaskStatus.PENDING,
                        ProofRequirements.NONE);
                insert(companyId, task, now, actorId);
                added.add(task);
                events.publishEvent(new StopTaskChanged(
                        ids.newId(),
                        now,
                        companyId,
                        task.orderId(),
                        task.orderPointId(),
                        task.id(),
                        tripId,
                        StopTaskStatus.PENDING.name(),
                        tripStatus.name(),
                        null));
            }
        }
        return added;
    }

    /** Chép yêu cầu bằng chứng của khách vào từng việc: lúc gửi chuyến, hoặc lúc thêm việc vào chuyến đã gửi. */
    void copyProofRequirements(UUID companyId, List<TripStore.TaskRow> tasks, Instant now, @Nullable UUID actorId) {
        var views = orders.dispatchViews(
                companyId,
                tasks.stream().map(TripStore.TaskRow::orderId).distinct().toList());
        Map<UUID, ProofRequirements> byPoint = new HashMap<>();
        Map<UUID, Short> retentionByOrder = new HashMap<>();
        for (var order : views) {
            var rules = masterdata.findCustomerProofRules(companyId, order.customerId());
            rules.map(MasterdataApi.CustomerProofRules::photoRetentionMonths)
                    .ifPresent(months -> retentionByOrder.put(order.id(), months));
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
                                        r.paperworkRequired(),
                                        r.palletReturnRequired()))
                                .orElse(ProofRequirements.NONE));
            }
        }
        for (var task : tasks) {
            stopStore.updateProof(
                    companyId,
                    task.id(),
                    byPoint.getOrDefault(task.orderPointId(), ProofRequirements.NONE),
                    now,
                    actorId);
            // Đ-51: hạn lưu ảnh riêng của khách chép cùng lúc (ADR-22); trống thì dùng hạn chung
            stopStore.updatePhotoRetention(companyId, task.id(), retentionByOrder.get(task.orderId()));
        }
    }

    private void insert(UUID companyId, TripStore.TaskRow task, Instant now, @Nullable UUID actorId) {
        try {
            stopStore.insertTask(companyId, task, now, actorId);
        } catch (DuplicateKeyException e) {
            // người khác vừa đưa điểm này vào chuyến khác (uq_stop_tasks_active)
            throw new BusinessRuleViolation(ErrorCode.DUPLICATE);
        }
    }

    private TripStore.StopRow stop(
            UUID companyId, UUID stopId, UUID tripId, int seq, StopPlanner.PlannedStop planned, Selection selection) {
        var point = Objects.requireNonNull(
                selection.points().get(planned.tasks().getFirst().orderPointId()));
        var location = point.locationId() == null
                ? null
                : masterdata.findLocation(companyId, point.locationId()).orElse(null);
        String address = point.addressText();
        Double lat = point.lat();
        Double lng = point.lng();
        @Nullable Integer radius = null;
        if (location != null) {
            address = address != null ? address : location.addressText();
            if (lat == null || lng == null) {
                lat = location.lat();
                lng = location.lng();
            }
            radius = location.geofenceRadiusM();
        }
        return new TripStore.StopRow(
                stopId, tripId, seq, point.locationId(), address, lat, lng, radius, StopStatus.PENDING);
    }
}
