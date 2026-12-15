package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.ReturnCargoPolicy;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;

/**
 * Hàng còn trên xe (BR-06, Đ-17): gắn đơn trả vào chuyến đang chạy trong giao dịch của người gọi, và xác định việc
 * nào còn hàng, số lượng bao nhiêu.
 */
@Component
class ReturnCargo {

    private final TripStore trips;
    private final WorkItemStore workItems;
    private final TripPlanning planning;
    private final DriverStopActions stops;
    private final OrderApi orders;
    private final ObjectMapper json;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    ReturnCargo(
            TripStore trips,
            WorkItemStore workItems,
            TripPlanning planning,
            DriverStopActions stops,
            OrderApi orders,
            ObjectMapper json,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.trips = trips;
        this.workItems = workItems;
        this.planning = planning;
        this.stops = stops;
        this.orders = orders;
        this.json = json;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Nơi hàng đang nằm.
     *
     * @param stopId điểm đã xảy ra ngoại lệ; huỷ muộn thì là điểm đã lấy hàng
     * @param deliveryPointId điểm giao còn hàng; {@code null} khi huỷ muộn
     */
    record Cargo(
            UUID orderId,
            UUID stopId,
            @Nullable UUID deliveryPointId,
            @Nullable Map<UUID, BigDecimal> quantities) {

        /** {@code null} là trả cả đơn; rỗng là không biết số lượng, điều phối tạo đơn trả thủ công. */
        boolean hasQuantities() {
            return quantities == null || !quantities.isEmpty();
        }
    }

    /** Rỗng khi việc cần xử lý không nói về hàng còn trên xe. */
    Optional<Cargo> cargoOf(UUID companyId, WorkItemStore.ReturnContext item) {
        UUID tripId = item.tripId();
        UUID orderId = item.orderId();
        if (tripId == null || orderId == null) {
            return Optional.empty();
        }
        var order = orders.dispatchViews(companyId, List.of(orderId)).stream().findFirst();
        if (order.isEmpty()) {
            return Optional.empty();
        }
        Map<UUID, String> types = new HashMap<>();
        Stream.concat(order.get().points().stream(), order.get().earlierPoints().stream())
                .forEach(p -> types.put(p.id(), p.type()));
        var tasks = trips.findTasks(companyId, tripId);
        var lines = workItems.issueLinesOfOrder(companyId, orderId);

        TripStore.TaskRow task;
        if (item.stopTaskId() == null) {
            // huỷ muộn: hàng lên xe ở việc lấy đã xong
            task = tasks.stream()
                    .filter(t ->
                            t.orderId().equals(orderId) && isDone(t) && "PICKUP".equals(types.get(t.orderPointId())))
                    .findFirst()
                    .orElse(null);
        } else {
            task = tasks.stream()
                    .filter(t -> t.id().equals(item.stopTaskId()))
                    .findFirst()
                    .orElse(null);
        }
        if (task == null) {
            return Optional.empty();
        }
        var points = order.get().points();
        UUID pointId = task.orderPointId();
        // điểm đã được hẹn lại (không còn là lượt mới nhất) thì hàng đã có hướng xử lý
        if (item.stopTaskId() != null && points.stream().noneMatch(p -> p.id().equals(pointId))) {
            return Optional.empty();
        }
        String type = types.get(pointId);
        boolean lateCancel = item.stopTaskId() == null;
        if (!lateCancel && (type == null || !ReturnCargoPolicy.goodsOnBoard(type, item.issueType()))) {
            return Optional.empty();
        }

        // huỷ muộn: đã giao xong thì không còn hàng; đã có đơn trả thì không tạo thêm
        if (lateCancel
                && (workItems.hasReturnOrder(companyId, orderId)
                        || tasks.stream()
                                .anyMatch(t -> t.orderId().equals(orderId)
                                        && isDone(t)
                                        && "DELIVERY".equals(types.get(t.orderPointId()))))) {
            return Optional.empty();
        }
        boolean severalDeliveries =
                points.stream().filter(p -> "DELIVERY".equals(p.type())).count() > 1;

        Map<UUID, BigDecimal> quantities;
        String issueItems = item.issueItems();
        if (!lateCancel && item.issueType() != null) {
            // chỉ số liệu của chính ngoại lệ này: một việc có thể có nhiều ngoại lệ, mỗi cái một đơn trả (Đ-41)
            quantities = issueItems == null ? Map.of() : ReturnCargoPolicy.shortfall(parse(issueItems));
        } else if (severalDeliveries) {
            // hàng không gắn theo điểm giao: không đoán được phần nào còn trên xe
            quantities = Map.of();
        } else {
            var pickupLines = lines.stream()
                    .filter(l -> "PICKUP".equals(types.get(l.orderPointId())))
                    .flatMap(l -> parse(l.itemsJson()).stream())
                    .toList();
            var planned = new HashMap<UUID, BigDecimal>();
            order.get().items().forEach(i -> planned.put(i.id(), i.quantity()));
            quantities =
                    pickupLines.isEmpty() || planned.isEmpty() ? null : ReturnCargoPolicy.loaded(planned, pickupLines);
        }
        return Optional.of(new Cargo(orderId, task.stopId(), lateCancel ? null : task.orderPointId(), quantities));
    }

    /** Chuyến còn chạy thì mới gắn được đơn trả. */
    boolean canAttach(UUID companyId, UUID tripId) {
        return trips.findById(companyId, tripId).map(t -> isRunning(t.status())).orElse(false);
    }

    /** @return đơn trả vừa tạo */
    UUID attach(
            UUID companyId,
            WorkItemStore.ReturnContext item,
            Cargo cargo,
            @Nullable UUID deliveryLocationId,
            @Nullable UUID actorId) {
        if (!cargo.hasQuantities()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        UUID tripId = java.util.Objects.requireNonNull(item.tripId());
        var trip = trips.findByIdForUpdate(companyId, tripId)
                .filter(t -> isRunning(t.status()))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION));
        Instant now = Instant.now(clock);
        var before = TripViews.detail(trips, trip);

        var created = orders.createOnBoardReturnOrder(
                companyId,
                new OrderApi.OnBoardReturnRequest(
                        cargo.orderId(), cargo.deliveryPointId(), cargo.quantities(), deliveryLocationId, actorId));

        var pickup = new TripStore.TaskRow(
                ids.newId(),
                cargo.stopId(),
                created.orderId(),
                created.pickupPointId(),
                StopTaskStatus.DONE,
                ProofRequirements.NONE);
        UUID originEventId = "DriverEvent".equals(item.sourceRefType()) ? item.sourceRefId() : null;
        trips.insertDonePickup(companyId, pickup, originEventId, now, actorId);
        events.publishEvent(new StopTaskChanged(
                ids.newId(),
                now,
                companyId,
                created.orderId(),
                created.pickupPointId(),
                pickup.id(),
                tripId,
                StopTaskStatus.DONE.name(),
                trip.status().name(),
                null));

        var stop = trips.findStops(companyId, tripId).stream()
                .filter(s -> s.id().equals(cargo.stopId()))
                .findFirst();
        events.publishEvent(new StopTaskCompleted(
                ids.newId(),
                now,
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                tripId,
                cargo.stopId(),
                pickup.id(),
                created.orderId(),
                created.pickupPointId(),
                trip.driverId(),
                StopTaskStatus.DONE.name(),
                stop.map(TripStore.StopRow::arrivedAt).orElse(null),
                stop.map(TripStore.StopRow::workStartedAt).orElse(null),
                now,
                stop.map(TripStore.StopRow::departedAt).orElse(null),
                null,
                List.of(),
                false,
                false,
                null,
                null));

        var selection = planning.select(companyId, List.of(created.orderId()));
        int nextSeq = trips.findStops(companyId, tripId).stream()
                        .mapToInt(TripStore.StopRow::seq)
                        .max()
                        .orElse(0)
                + 1;
        var added = planning.append(companyId, tripId, trip.status(), selection, nextSeq, now, actorId);
        planning.copyProofRequirements(companyId, added, now, actorId);
        stops.promoteEnRouteIfNeeded(companyId, tripId, trip.status(), now);
        trips.touch(companyId, tripId, now);

        UUID driverUserId = trip.driverUserId();
        if (driverUserId != null) {
            events.publishEvent(new TripChanged(ids.newId(), now, companyId, tripId, trip.code(), driverUserId));
        }
        var after = TripViews.detail(trips, trips.findById(companyId, tripId).orElseThrow());
        events.publishEvent(
                new AuditRecord(companyId, "TRIP_RETURN_ATTACHED", "Trip", tripId, before, after, null, null));
        return created.orderId();
    }

    private static boolean isRunning(TripStatus status) {
        return status == TripStatus.IN_PROGRESS || status == TripStatus.ACCEPTED;
    }

    private static boolean isDone(TripStore.TaskRow task) {
        return task.status() == StopTaskStatus.DONE || task.status() == StopTaskStatus.DONE_WITH_ISSUES;
    }

    private List<ReturnCargoPolicy.Line> parse(String itemsJson) {
        return Arrays.asList(json.readValue(itemsJson, ReturnCargoPolicy.Line[].class));
    }
}
