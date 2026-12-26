package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.dispatch.DispatchApi.Performer;
import vn.anlogistics.tms.dispatch.domain.CargoOnBoard;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;

/** Kết thúc chuyến trong giao dịch của người gọi (DRV-07, BR-14, Đ-04). */
@Component
class TripCompletion {

    private final TripStore store;
    private final TripStopStore stopStore;
    private final DriverStopActions stops;
    private final OrderApi orders;
    private final FleetApi fleet;
    private final StrandedOrders stranded;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TripCompletion(
            TripStore store,
            TripStopStore stopStore,
            DriverStopActions stops,
            OrderApi orders,
            FleetApi fleet,
            StrandedOrders stranded,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.store = store;
        this.stopStore = stopStore;
        this.stops = stops;
        this.orders = orders;
        this.fleet = fleet;
        this.stranded = stranded;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    DriverMilestoneOutcome complete(
            UUID companyId, Performer performer, UUID tripId, @Nullable BigDecimal odometerEndKm, Instant at) {
        return stops.withLockedTrip(companyId, performer, tripId, (trip, current) -> {
            var tripStops = stopStore.findStops(companyId, tripId);
            if (!StopMilestonePolicy.canComplete(
                    trip.status(),
                    current,
                    tripStops.stream().map(TripStore.StopRow::status).toList())) {
                return DriverMilestoneOutcome.conflict();
            }
            BigDecimal startKm = trip.odometerStartKm();
            if (!StopMilestonePolicy.isValidEndOdometer(startKm, odometerEndKm)) {
                return DriverMilestoneOutcome.rejected("ODOMETER_BELOW_START");
            }
            Trip.apply(trip.status(), trip.kind(), new TripTransition.Complete());
            Instant now = Instant.now(clock);
            var before = TripViews.detail(store, stopStore, trip);
            store.markCompleted(companyId, tripId, odometerEndKm, at, now, performer.userId());

            var carrier = store.findCarrier(companyId, tripId);
            UUID vehicleId = trip.vehicleId();
            var vehicle = vehicleId == null
                    ? Optional.<FleetApi.VehicleInfo>empty()
                    : fleet.findVehicle(companyId, vehicleId);
            UUID vehicleTypeId =
                    vehicle.map(FleetApi.VehicleInfo::vehicleTypeId).orElse(null);
            String vehiclePlate = vehicle.map(FleetApi.VehicleInfo::plate).orElse(null);
            events.publishEvent(new TripCompleted(
                    ids.newId(),
                    now,
                    companyId,
                    TripCompleted.SCHEMA_VERSION,
                    tripId,
                    trip.code(),
                    trip.kind().name(),
                    vehicleId,
                    vehiclePlate,
                    trip.trailerId(),
                    trip.driverId(),
                    trip.driverUserId(),
                    carrier.carrierId(),
                    carrier.plate(),
                    vehicleTypeId,
                    trip.startedAt(),
                    at,
                    startKm,
                    odometerEndKm,
                    odometerEndKm == null,
                    loadedAtStart(companyId, tripId),
                    visited(companyId, tripId, tripStops)));
            // sau TripCompleted: km có hàng và km rỗng tính theo hàng thật sự đã chở (Đ-41)
            releaseUnfinished(companyId, trip, tripStops, now);
            var after = TripViews.detail(
                    store, stopStore, store.findById(companyId, tripId).orElseThrow());
            events.publishEvent(
                    new AuditRecord(companyId, "TRIP_COMPLETED", "Trip", tripId, before, after, null, null));
            return DriverMilestoneOutcome.applied(false, false);
        });
    }

    /**
     * Đ-60 (DEC-02): việc chưa làm của điểm bị bỏ qua về chờ điều phối, mỗi đơn một việc cần xử lý. Điểm vẫn giữ
     * {@code SKIPPED} để còn thấy lý do và thời gian chờ.
     */
    private void releaseUnfinished(
            UUID companyId, TripStore.TripRow trip, List<TripStore.StopRow> tripStops, Instant now) {
        var pending = stopStore.findTasks(companyId, trip.id()).stream()
                .filter(t -> t.status() == StopTaskStatus.PENDING)
                .toList();
        if (pending.isEmpty()) {
            return;
        }
        var onBoard = stranded.onBoard(companyId, trip.id());
        for (var task : pending) {
            stopStore.cancelTask(companyId, task.id(), now);
            events.publishEvent(new StopTaskChanged(
                    ids.newId(),
                    now,
                    companyId,
                    task.orderId(),
                    task.orderPointId(),
                    task.id(),
                    trip.id(),
                    StopTaskStatus.CANCELLED.name(),
                    TripStatus.COMPLETED.name(),
                    null));
        }
        var skipReasons = tripStops.stream()
                .filter(s -> s.skipReasonCode() != null)
                .collect(Collectors.toMap(TripStore.StopRow::id, TripStore.StopRow::skipReasonCode));
        pending.stream()
                .collect(Collectors.groupingBy(TripStore.TaskRow::orderId, LinkedHashMap::new, Collectors.toList()))
                .forEach((orderId, tasks) -> stranded.openForSkipped(
                        companyId,
                        trip.id(),
                        orderId,
                        tasks.stream()
                                .map(t -> skipReasons.get(t.stopId()))
                                .filter(Objects::nonNull)
                                .distinct()
                                .toList(),
                        onBoard.contains(orderId),
                        now));
    }

    Optional<DispatchApi.BillableTrip> billable(UUID companyId, UUID tripId) {
        var found = store.findById(companyId, tripId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        var trip = found.get();
        var carried = stopStore.findTasks(companyId, tripId).stream()
                .filter(t -> t.status() != StopTaskStatus.TRANSFERRED)
                .toList();
        var tasks = carried.stream()
                .filter(t -> t.status() != StopTaskStatus.CANCELLED)
                .toList();
        var stopRows = stopStore.findStops(companyId, tripId).stream()
                .filter(s -> s.status() != StopStatus.CANCELLED && s.status() != StopStatus.TRANSFERRED)
                .map(s -> {
                    var handledBy = s.handledBy();
                    return new DispatchApi.BillableStop(
                            s.id(),
                            s.arrivedAt(),
                            s.workStartedAt(),
                            handledBy == null ? null : handledBy.name(),
                            tasks.stream()
                                    .filter(t -> t.stopId().equals(s.id()))
                                    .map(t -> new DispatchApi.BillableTask(
                                            t.orderId(),
                                            t.orderPointId(),
                                            t.completedAt(),
                                            t.status() == StopTaskStatus.DONE
                                                    || t.status() == StopTaskStatus.DONE_WITH_ISSUES))
                                    .toList());
                })
                .toList();
        // Đơn huỷ muộn: mọi việc đã huỷ nhưng vẫn giữ dữ kiện phát sinh (BR-04)
        var active = tasks.stream().map(TripStore.TaskRow::orderId).collect(Collectors.toSet());
        var views = orders.billingViews(
                companyId,
                carried.stream().map(TripStore.TaskRow::orderId).distinct().toList());
        var billableOrders = views.stream()
                .filter(o -> o.lateCancel() || active.contains(o.id()))
                .map(o -> new DispatchApi.BillableOrder(
                        o.id(),
                        o.weightKg(),
                        o.volumeM3(),
                        o.packages(),
                        o.pallets(),
                        o.hasReturnOrder(),
                        o.lateCancel(),
                        o.redeliveries().stream()
                                .collect(Collectors.toMap(
                                        OrderApi.Redelivery::orderPointId,
                                        r -> Objects.requireNonNullElse(r.failureParty(), "")))))
                .toList();
        UUID vehicleId = trip.vehicleId();
        return Optional.of(new DispatchApi.BillableTrip(
                trip.driverUserId(),
                trip.odometerStartKm(),
                store.findOdometerEndKm(companyId, tripId),
                vehicleId == null
                        ? null
                        : fleet.findVehicle(companyId, vehicleId)
                                .map(FleetApi.VehicleInfo::vehicleTypeId)
                                .orElse(null),
                trip.startedAt(),
                trip.completedAt(),
                stopRows,
                billableOrders));
    }

    private boolean loadedAtStart(UUID companyId, UUID tripId) {
        var tasks = carriedTasks(companyId, tripId);
        var pickup = new HashMap<UUID, Boolean>();
        orders.dispatchViews(
                        companyId,
                        tasks.stream()
                                .map(TripStore.TaskRow::orderId)
                                .distinct()
                                .toList())
                .forEach(order -> Stream.concat(order.points().stream(), order.earlierPoints().stream())
                        .forEach(p -> pickup.put(p.id(), "PICKUP".equals(p.type()))));
        return !preloaded(tasks, pickup).isEmpty();
    }

    private List<TripStore.TaskRow> carriedTasks(UUID companyId, UUID tripId) {
        return stopStore.findTasks(companyId, tripId).stream()
                .filter(t -> t.status() != StopTaskStatus.CANCELLED && t.status() != StopTaskStatus.TRANSFERRED)
                .toList();
    }

    private List<TripCompleted.Stop> visited(UUID companyId, UUID tripId, List<TripStore.StopRow> tripStops) {
        var allTasks = carriedTasks(companyId, tripId);
        var visited = tripStops.stream()
                .filter(s -> s.arrivedAt() != null)
                .sorted(Comparator.comparing(TripStore.StopRow::arrivedAt))
                .toList();
        var tasks = allTasks.stream()
                .filter(t -> t.status() == StopTaskStatus.DONE || t.status() == StopTaskStatus.DONE_WITH_ISSUES)
                .toList();
        var views = orders.dispatchViews(
                companyId,
                allTasks.stream().map(TripStore.TaskRow::orderId).distinct().toList());
        Map<UUID, Boolean> pickup = new HashMap<>();
        Map<UUID, CargoOnBoard.Cargo> cargo = new HashMap<>();
        for (var order : views) {
            Stream.concat(order.points().stream(), order.earlierPoints().stream())
                    .forEach(p -> pickup.put(p.id(), "PICKUP".equals(p.type())));
            cargo.put(
                    order.id(),
                    new CargoOnBoard.Cargo(
                            order.points().stream()
                                    .filter(p -> "DELIVERY".equals(p.type()) && !"CANCELLED".equals(p.status()))
                                    .map(OrderApi.DispatchPoint::id)
                                    .collect(Collectors.toSet()),
                            order.totalWeightKg()));
        }
        var done = visited.stream()
                .map(stop -> tasks.stream()
                        .filter(t -> t.stopId().equals(stop.id()))
                        .map(t -> new CargoOnBoard.Done(
                                t.orderId(), t.orderPointId(), pickup.getOrDefault(t.orderPointId(), false)))
                        .toList())
                .toList();
        var preloaded = preloaded(allTasks, pickup);
        // chỉ phần giao thuộc chuyến này mới còn trên xe này
        preloaded.forEach((orderId, points) ->
                cargo.computeIfPresent(orderId, (id, c) -> new CargoOnBoard.Cargo(points, c.weightKg())));
        var loads = CargoOnBoard.after(done, cargo, preloaded.keySet());
        return IntStream.range(0, visited.size())
                .mapToObj(i -> new TripCompleted.Stop(
                        visited.get(i).id(),
                        visited.get(i).arrivedAt(),
                        visited.get(i).departedAt(),
                        loads.get(i).loaded(),
                        loads.get(i).weightKg()))
                .toList();
    }

    /** Đơn có việc giao nhưng không có việc lấy trên chuyến: chuyến nhận chuyển xe hoặc giao lại. */
    static Map<UUID, Set<UUID>> preloaded(List<TripStore.TaskRow> tasks, Map<UUID, Boolean> pickup) {
        var pickedHere = tasks.stream()
                .filter(t -> pickup.getOrDefault(t.orderPointId(), false))
                .map(TripStore.TaskRow::orderId)
                .collect(Collectors.toSet());
        return tasks.stream()
                .filter(t -> !pickedHere.contains(t.orderId()))
                .collect(Collectors.groupingBy(
                        TripStore.TaskRow::orderId,
                        Collectors.mapping(TripStore.TaskRow::orderPointId, Collectors.toSet())));
    }
}
