package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.ReturnCargoPolicy;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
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
    private final TripStopStore stopStore;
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
            TripStopStore stopStore,
            WorkItemStore workItems,
            TripPlanning planning,
            DriverStopActions stops,
            OrderApi orders,
            ObjectMapper json,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.trips = trips;
        this.stopStore = stopStore;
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
     * @param tripId chuyến có {@code stopId}; huỷ muộn thì là chuyến đã lấy hàng, có thể không còn chạy
     * @param stopId điểm đã xảy ra ngoại lệ; huỷ muộn thì là điểm đã lấy hàng
     * @param deliveryPointId điểm giao còn hàng; {@code null} khi huỷ muộn
     */
    record Cargo(
            UUID orderId,
            UUID tripId,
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
        var types = pointTypes(order.get());
        var lines = workItems.issueLinesOfOrder(companyId, orderId);

        boolean lateCancel = item.stopTaskId() == null;
        // việc của điểm lấy hẹn lại chỉ nói về phần hàng của điểm đó (Đ-63)
        boolean onePickup = WorkItemStore.ORDER_POINT.equals(item.sourceRefType());
        var orderTasks = stopStore.findOrderTasks(companyId, orderId);
        var places = places(orderTasks, types);
        UUID loadedTripId = tripId;
        TripStore.TaskRow task;
        if (lateCancel) {
            // hàng lên xe ở việc lấy đã xong, có thể ở chuyến trước khi chuyển xe hoặc xếp lại
            var pickup = (onePickup
                            ? orderTasks.stream()
                                    .filter(t -> t.task().orderPointId().equals(item.sourceRefId()) && isDone(t.task()))
                                    .findFirst()
                            : places.stream()
                                    .filter(p -> p.tripId().equals(tripId))
                                    .findFirst()
                                    .or(() -> places.stream().findFirst())
                                    .map(GoodsPlaces.Place::pickup))
                    .orElse(null);
            task = pickup == null ? null : pickup.task();
            loadedTripId = pickup == null ? tripId : pickup.tripId();
        } else {
            task = stopStore.findTasks(companyId, tripId).stream()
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
        if (!lateCancel && points.stream().noneMatch(p -> p.id().equals(pointId))) {
            return Optional.empty();
        }
        String type = types.get(pointId);
        if (!lateCancel && (type == null || !ReturnCargoPolicy.goodsOnBoard(type, item.issueType()))) {
            return Optional.empty();
        }

        Set<UUID> delivered = orderTasks.stream()
                .map(TripStopStore.OrderTask::task)
                .filter(t -> isDone(t) && "DELIVERY".equals(types.get(t.orderPointId())))
                .map(TripStore.TaskRow::orderPointId)
                .collect(Collectors.toSet());
        // huỷ muộn: mỗi điểm giao đã xong hoặc đã có đơn trả riêng thì không còn hàng (Đ-63)
        // việc khác đã trả cả đơn thì việc của một điểm giao cũng không còn hàng
        var returned = workItems.returnCoverage(companyId, orderId, item.id());
        if (returned.wholeOrder()
                || (lateCancel
                        && points.stream()
                                .filter(p -> "DELIVERY".equals(p.type()))
                                .allMatch(p -> delivered.contains(p.id()) || returned.covers(p.id())))) {
            return Optional.empty();
        }
        boolean severalDeliveries =
                points.stream().filter(p -> "DELIVERY".equals(p.type())).count() > 1;

        // dòng hàng không gắn theo điểm lấy: hàng ở nhiều xe hoặc còn điểm chưa lấy được thì không biết
        // xe chở phần nào. Đơn một điểm lấy thì khác: xe đã tới điểm giao, coi như tài xế quên bấm lấy hàng (Đ-63)
        var pickups = points.stream().filter(p -> "PICKUP".equals(p.type())).toList();
        boolean partOfTheGoods = onePickup
                || places.size() > 1
                || pickups.size() > 1
                        && pickups.stream()
                                .anyMatch(p -> orderTasks.stream()
                                        .noneMatch(t -> t.task().orderPointId().equals(p.id()) && isDone(t.task())));

        Map<UUID, BigDecimal> quantities;
        String issueItems = item.issueItems();
        if (hasReturnMadeByHand(companyId, orderId, null)) {
            // đơn trả tạo tay không ghi nó trả phần nào: gắn thêm có thể trả trùng hàng (Đ-63)
            quantities = Map.of();
        } else if (!lateCancel && item.issueType() != null) {
            // chỉ số liệu của chính ngoại lệ này: một việc có thể có nhiều ngoại lệ, mỗi cái một đơn trả (Đ-41)
            quantities = issueItems == null ? Map.of() : ReturnCargoPolicy.shortfall(parse(issueItems));
        } else if (partOfTheGoods
                || severalDeliveries
                || !delivered.isEmpty()
                || returned.deliveryPoints().stream().anyMatch(p -> lateCancel || !p.equals(pointId))) {
            // hàng không gắn theo điểm giao, hoặc đã giao hay đã trả một phần, kể cả ở lượt giao trước: không đoán được
            // phần nào còn trên xe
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
        return Optional.of(
                new Cargo(orderId, loadedTripId, task.stopId(), lateCancel ? null : task.orderPointId(), quantities));
    }

    /** BR-04, BR-06: mỗi xe còn hàng của đơn huỷ muộn một phần tử (Đ-63). Rỗng khi không còn hàng trên xe nào. */
    List<LateCancel> lateCancel(UUID companyId, UUID orderId) {
        var tasks = stopStore.findOrderTasks(companyId, orderId);
        // cargoOf tự tìm nơi có hàng, nên chuyến nào của đơn cũng cho biết còn hàng hay không
        if (tasks.isEmpty()
                || cargoOf(companyId, lateCancelItem(null, tasks.getFirst().tripId(), orderId))
                        .isEmpty()) {
            return List.of();
        }
        var types = pointTypes(orders.dispatchViews(companyId, List.of(orderId)).stream()
                .findFirst()
                .orElseThrow());
        return places(tasks, types).stream()
                .map(p -> new LateCancel(p.tripId(), p.pickup().tripId()))
                .toList();
    }

    private static Map<UUID, String> pointTypes(OrderApi.DispatchOrder order) {
        var types = new HashMap<UUID, String>();
        Stream.concat(order.points().stream(), order.earlierPoints().stream())
                .forEach(p -> types.put(p.id(), p.type()));
        return types;
    }

    private static List<GoodsPlaces.Place> places(List<TripStopStore.OrderTask> tasks, Map<UUID, String> types) {
        return GoodsPlaces.of(tasks, pointsOf(types, "PICKUP"), pointsOf(types, "DELIVERY"));
    }

    private static Set<UUID> pointsOf(Map<UUID, String> types, String type) {
        return types.entrySet().stream()
                .filter(e -> type.equals(e.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /** @param loadedTripId chuyến đã lấy hàng; khác {@code tripId} khi việc giao đã sang chuyến khác */
    record LateCancel(UUID tripId, UUID loadedTripId) {}

    static WorkItemStore.ReturnContext lateCancelItem(@Nullable UUID itemId, UUID tripId, UUID orderId) {
        return new WorkItemStore.ReturnContext(
                itemId == null ? orderId : itemId, tripId, orderId, null, null, null, "Order", orderId, null);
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
        // hàng có thể lên xe ở chuyến khác (chuyển xe, xếp lại): khoá cả hai theo thứ tự mã
        Map<UUID, TripStore.TripRow> locked = new HashMap<>();
        Stream.of(tripId, cargo.tripId())
                .distinct()
                .sorted()
                .forEach(id -> trips.findByIdForUpdate(companyId, id).ifPresent(t -> locked.put(id, t)));
        var trip = locked.get(tripId);
        var loadedTrip = locked.get(cargo.tripId());
        if (trip == null || loadedTrip == null || !isRunning(trip.status())) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        Instant now = Instant.now(clock);
        var before = TripViews.detail(trips, stopStore, trip);

        var created = orders.createOnBoardReturnOrder(
                companyId,
                new OrderApi.OnBoardReturnRequest(
                        cargo.orderId(), cargo.deliveryPointId(), cargo.quantities(), deliveryLocationId, actorId));
        // đơn gốc giờ đã khoá: đơn trả tạo tay chen vào sau khi cargoOf đọc thì từ chối, giao dịch huỷ hết
        if (hasReturnMadeByHand(companyId, cargo.orderId(), created.orderId())) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }

        var pickup = new TripStore.TaskRow(
                ids.newId(),
                cargo.stopId(),
                created.orderId(),
                created.pickupPointId(),
                StopTaskStatus.DONE,
                ProofRequirements.NONE);
        UUID originEventId = "DriverEvent".equals(item.sourceRefType()) ? item.sourceRefId() : null;
        stopStore.insertDonePickup(companyId, pickup, originEventId, now, actorId);
        events.publishEvent(new StopTaskChanged(
                ids.newId(),
                now,
                companyId,
                created.orderId(),
                created.pickupPointId(),
                pickup.id(),
                cargo.tripId(),
                StopTaskStatus.DONE.name(),
                loadedTrip.status().name(),
                null));

        var stop = stopStore.findStops(companyId, cargo.tripId()).stream()
                .filter(s -> s.id().equals(cargo.stopId()))
                .findFirst();
        events.publishEvent(new StopTaskCompleted(
                ids.newId(),
                now,
                companyId,
                StopTaskCompleted.SCHEMA_VERSION,
                cargo.tripId(),
                cargo.stopId(),
                pickup.id(),
                created.orderId(),
                created.pickupPointId(),
                loadedTrip.driverId(),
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
        int nextSeq = stopStore.findStops(companyId, tripId).stream()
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
        var after = TripViews.detail(
                trips, stopStore, trips.findById(companyId, tripId).orElseThrow());
        events.publishEvent(
                new AuditRecord(companyId, "TRIP_RETURN_ATTACHED", "Trip", tripId, before, after, null, null));
        return created.orderId();
    }

    /**
     * Đơn gốc có đơn trả còn hiệu lực mà không việc cần xử lý nào tạo ra.
     *
     * @param justCreated đơn trả vừa tạo trong giao dịch này, chưa ghi vào việc cần xử lý
     */
    private boolean hasReturnMadeByHand(UUID companyId, UUID orderId, @Nullable UUID justCreated) {
        // đọc đơn trả trước: đọc ngược lại thì đơn trả vừa được gắn xong bị nhầm là tạo tay
        var active = orders.activeReturnOrderIds(companyId, orderId);
        var fromWorkItems = workItems.returnOrderIds(companyId, orderId);
        return active.stream().anyMatch(id -> !id.equals(justCreated) && !fromWorkItems.contains(id));
    }

    private static boolean isRunning(TripStatus status) {
        return status == TripStatus.IN_PROGRESS || status == TripStatus.ACCEPTED;
    }

    private static boolean isDone(TripStore.TaskRow task) {
        return GoodsPlaces.hasGoods(task.status());
    }

    private List<ReturnCargoPolicy.Line> parse(String itemsJson) {
        return Arrays.asList(json.readValue(itemsJson, ReturnCargoPolicy.Line[].class));
    }
}
