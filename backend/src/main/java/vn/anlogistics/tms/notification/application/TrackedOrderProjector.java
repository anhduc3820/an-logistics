package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Photo;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Plan;
import vn.anlogistics.tms.notification.domain.TrackedOrder.PlanStop;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripStopPlanChanged;
import vn.anlogistics.tms.shared.events.order.OrderCreated;
import vn.anlogistics.tms.shared.events.order.OrderPointInfo;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Dựng bản chiếu {@code tracked_orders} từ sự kiện để trang theo dõi không gọi {@code order}, {@code dispatch},
 * {@code execution} (TRK-04, Đ-47, ADR-22). Đơn tạo trước khi tính năng chạy không có bản chiếu, nên không có đường dẫn.
 */
@Component
class TrackedOrderProjector {

    static final String LISTENER_NAME = "notification.tracked-orders";
    private static final String PHOTO = "PHOTO";

    private final ProcessedEventRegistry processedEvents;
    private final TrackedOrderStore store;
    private final TrackingLinks trackingLinks;
    private final Clock clock;

    TrackedOrderProjector(
            ProcessedEventRegistry processedEvents, TrackedOrderStore store, TrackingLinks trackingLinks, Clock clock) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.trackingLinks = trackingLinks;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCreated event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        store.save(
                TrackedOrder.create(
                        event.orderId(),
                        event.companyId(),
                        event.customerId(),
                        event.code(),
                        event.type(),
                        points(event.orderPoints())),
                Instant.now(clock));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderUpdated event) {
        update(event.eventId(), event.companyId(), event.orderId(), o -> o.withPoints(points(event.orderPoints())));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderStatusChanged event) {
        var found = store.findForUpdate(event.companyId(), event.orderId());
        if (found.isEmpty() || !processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var order = found.get();
        var next = order.withStatus(event.toStatus(), event.occurredAt());
        if (!next.equals(order)) {
            store.save(next, Instant.now(clock));
        }
        if (!java.util.Objects.equals(order.finishedAt(), next.finishedAt())) {
            trackingLinks.syncExpiry(event.companyId(), event.orderId(), next.finishedAt());
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopTaskCompleted event) {
        var photos = event.proofs().stream()
                .filter(p -> PHOTO.equals(p.kind()))
                .map(p -> new Photo(p.proofId(), p.s3Key()))
                .toList();
        update(
                event.eventId(),
                event.companyId(),
                event.orderId(),
                o -> o.withPointCompleted(
                        event.orderPointId(), event.status(), event.arrivedAt(), event.completedAt(), photos));
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripStopPlanChanged event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var plan = new Plan(
                event.tripId(),
                event.tripStatus(),
                event.vehicleId(),
                event.stops().stream()
                        .map(s -> new PlanStop(s.stopId(), s.seq(), s.orderIds(), s.finished()))
                        .toList(),
                event.occurredAt());
        Map<UUID, TrackedOrder> affected = new LinkedHashMap<>();
        store.findByTrip(event.companyId(), event.tripId()).forEach(o -> affected.put(o.orderId(), o));
        var inPlan = event.stops().stream()
                .flatMap(s -> s.orderIds().stream())
                .distinct()
                .toList();
        store.findAll(event.companyId(), inPlan).forEach(o -> affected.put(o.orderId(), o));
        Instant now = Instant.now(clock);
        for (var order : affected.values()) {
            var next = order.withPlan(plan);
            if (!next.equals(order)) {
                store.save(next, now);
            }
        }
    }

    /**
     * Chỉ ghi nhận sự kiện đã xử lý khi đã có bản chiếu: sự kiện đến trước {@code OrderCreated} (listener chạy bất đồng
     * bộ) không bị đánh dấu xong rồi mất.
     */
    private void update(
            UUID eventId, UUID companyId, UUID orderId, java.util.function.UnaryOperator<TrackedOrder> change) {
        var found = store.findForUpdate(companyId, orderId);
        if (found.isEmpty() || !processedEvents.firstTime(LISTENER_NAME, eventId)) {
            return;
        }
        var order = found.get();
        var next = change.apply(order);
        if (!next.equals(order)) {
            store.save(next, Instant.now(clock));
        }
    }

    private static List<Point> points(List<OrderPointInfo> infos) {
        return infos.stream()
                .map(p -> Point.planned(
                        p.orderPointId(), p.type(), p.seq(), p.locationName(), p.windowFrom(), p.windowTo()))
                .toList();
    }
}
