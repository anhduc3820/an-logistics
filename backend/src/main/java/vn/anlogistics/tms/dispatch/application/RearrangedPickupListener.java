package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.RearrangedPickupStranded;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Điểm lấy hẹn lại không còn nơi giao (BR-05, Đ-63): huỷ việc còn chờ của điểm đó và mở một việc cần xử lý. Bản chép
 * trạng thái ở {@code order} có thể trễ, nên việc tại điểm ở đây mới quyết định hàng đã lên xe hay chưa.
 */
@Component
class RearrangedPickupListener {

    static final String LISTENER_NAME = "dispatch.rearranged-pickup";
    static final String NOT_PICKED_UP =
            "Đơn đã giao xong, điểm lấy hẹn lại đã huỷ: hàng chưa lên xe, tạo đơn mới cho phần còn lại";
    static final String MAYBE_LOADED =
            "Đơn đã giao xong khi điểm lấy hẹn lại đang chạy: hàng đã hoặc sắp lên xe, tạo đơn mới để giao phần này";

    static final String NOT_PICKED_UP_DELIVERY_FAILED =
            "Giao thất bại và điểm lấy hẹn lại đã huỷ: hàng của điểm lấy này chưa lên xe, tạo đơn mới cho phần đó";
    static final String MAYBE_LOADED_DELIVERY_FAILED =
            "Giao thất bại, hàng của điểm lấy hẹn lại đã hoặc sắp lên xe: hẹn giao lại để giao cả phần này";

    private final ProcessedEventRegistry processedEvents;
    private final TripStore trips;
    private final TripOrderChanges changes;
    private final OrderApi orders;
    private final StrandedOrders stranded;
    private final Clock clock;

    RearrangedPickupListener(
            ProcessedEventRegistry processedEvents,
            TripStore trips,
            TripOrderChanges changes,
            OrderApi orders,
            StrandedOrders stranded,
            Clock clock) {
        this.processedEvents = processedEvents;
        this.trips = trips;
        this.changes = changes;
        this.orders = orders;
        this.stranded = stranded;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(RearrangedPickupStranded event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        UUID companyId = event.companyId();
        UUID orderId = event.orderId();
        UUID pointId = event.orderPointId();
        Instant now = Instant.now(clock);
        var waiting = activeTask(trips.findOrderTasks(companyId, orderId), pointId);
        if (event.pointCancelled()) {
            waiting.filter(t -> t.task().status() == StopTaskStatus.PENDING)
                    .ifPresent(t -> changes.applyToTrip(
                            companyId,
                            t.tripId(),
                            orderId,
                            task -> task.orderPointId().equals(pointId),
                            now));
        }
        // đọc lại chính việc đó sau khi đã khoá chuyến: tài xế có thể vừa lấy hàng xong
        var tasks = trips.findOrderTasks(companyId, orderId);
        var pickup = waiting.flatMap(w ->
                tasks.stream().filter(t -> t.task().id().equals(w.task().id())).findFirst());
        boolean loaded = pickup.map(t -> hasGoods(t.task().status())).orElse(false);
        if (loaded && !event.pointCancelled() && travelledWithDelivery(event, pickup.get(), tasks)) {
            return;
        }
        stranded.openForPickup(
                companyId,
                pickup.map(TripStore.OrderTask::tripId).orElse(event.tripId()),
                orderId,
                pointId,
                title(loaded || !event.pointCancelled(), event.deliveryFailed()),
                now);
    }

    private static String title(boolean maybeLoaded, boolean deliveryFailed) {
        if (deliveryFailed) {
            return maybeLoaded ? MAYBE_LOADED_DELIVERY_FAILED : NOT_PICKED_UP_DELIVERY_FAILED;
        }
        return maybeLoaded ? MAYBE_LOADED : NOT_PICKED_UP;
    }

    /** Việc còn hiệu lực của một điểm, tối đa một ({@code uq_stop_tasks_active}). */
    private static Optional<TripStore.OrderTask> activeTask(List<TripStore.OrderTask> tasks, UUID pointId) {
        return tasks.stream()
                .filter(t -> t.task().orderPointId().equals(pointId)
                        && t.task().status() != StopTaskStatus.CANCELLED
                        && t.task().status() != StopTaskStatus.TRANSFERRED)
                .findFirst();
    }

    /** Chuyến đã lấy hàng còn mang việc giao của đơn sau lúc lấy: hàng đi cùng việc giao đó, kể cả khi chuyển chuyến. */
    private boolean travelledWithDelivery(
            RearrangedPickupStranded event, TripStore.OrderTask pickup, List<TripStore.OrderTask> tasks) {
        var deliveries = orders.dispatchViews(event.companyId(), List.of(event.orderId())).stream()
                .flatMap(o -> Stream.concat(o.points().stream(), o.earlierPoints().stream()))
                .filter(p -> p.type().equals("DELIVERY"))
                .map(OrderApi.DispatchPoint::id)
                .collect(Collectors.toSet());
        Instant loadedAt = pickup.task().completedAt();
        return tasks.stream()
                .filter(t -> t.tripId().equals(pickup.tripId())
                        && deliveries.contains(t.task().orderPointId()))
                .map(t -> t.task().completedAt())
                .anyMatch(at -> at == null || loadedAt == null || !at.isBefore(loadedAt));
    }

    private static boolean hasGoods(StopTaskStatus status) {
        return status == StopTaskStatus.DONE || status == StopTaskStatus.DONE_WITH_ISSUES;
    }
}
