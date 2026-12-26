package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderStatusCalculator;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCompleted;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;

/**
 * Tính lại {@code orders.status} từ {@code order_points} (không ai đặt tay) và phát {@code OrderStatusChanged} /
 * {@code OrderCompleted}. Gọi trong giao dịch của use case hoặc listener.
 */
@Component
class OrderStatusRecalculator {

    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    OrderStatusRecalculator(
            OrderStore store,
            OrderContentStore contentStore,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.store = store;
        this.contentStore = contentStore;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /** Tính lại một đơn rồi đơn cha (nếu là đơn con). */
    void recalculate(UUID companyId, UUID orderId) {
        var order = store.findByIdForUpdate(companyId, orderId).orElse(null);
        if (order == null || order.status() == OrderStatus.CANCELLED) {
            return;
        }
        if (!store.hasChildOrders(companyId, orderId)) {
            var points = contentStore.findPoints(companyId, orderId);
            var next = OrderStatusCalculator.compute(false, OrderSupport.snapshots(points));
            applyStatus(order, next, points);
        }
        syncParent(companyId, order.parentOrderId());
    }

    /** Sau khi một đơn con đổi trạng thái hoặc bị huỷ: tính lại đơn cha. */
    void syncParent(UUID companyId, UUID parentOrderId) {
        if (parentOrderId == null) {
            return;
        }
        var parent = store.findByIdForUpdate(companyId, parentOrderId).orElse(null);
        if (parent == null || parent.status() == OrderStatus.CANCELLED) {
            return;
        }
        var childStatuses = store.findChildOrders(companyId, parentOrderId).stream()
                .map(OrderStore.OrderRow::status)
                .toList();
        OrderStatusCalculator.computeParentStatus(childStatuses).ifPresent(next -> {
            if (next != parent.status()) {
                Instant now = Instant.now(clock);
                store.updateStatus(companyId, parentOrderId, next, now, null);
                events.publishEvent(new OrderStatusChanged(
                        ids.newId(),
                        now,
                        companyId,
                        parentOrderId,
                        parent.status().name(),
                        next.name()));
            }
        });
    }

    /** Phát sự kiện khi trạng thái đổi; trạng thái cuối thì phát thêm {@code OrderCompleted}. */
    void applyStatus(OrderStore.OrderRow order, OrderStatus next, List<OrderStore.OrderPointRow> points) {
        if (next == order.status()) {
            return;
        }
        Instant now = Instant.now(clock);
        store.updateStatus(order.companyId(), order.id(), next, now, null);
        events.publishEvent(new OrderStatusChanged(
                ids.newId(), now, order.companyId(), order.id(), order.status().name(), next.name()));
        if (next.isTerminal()) {
            events.publishEvent(completed(order, next, points));
        }
    }

    OrderCompleted completed(OrderStore.OrderRow order, OrderStatus status, List<OrderStore.OrderPointRow> points) {
        var results = points.stream()
                .map(p -> new OrderCompleted.PointResult(
                        p.id(),
                        p.type().name(),
                        p.seq(),
                        p.attemptNo(),
                        p.locationId(),
                        p.partyId(),
                        p.addressText(),
                        p.windowFrom(),
                        p.windowTo(),
                        p.status().name(),
                        p.failureParty() == null ? null : p.failureParty().name()))
                .toList();
        return new OrderCompleted(
                ids.newId(),
                Instant.now(clock),
                order.companyId(),
                OrderCompleted.SCHEMA_VERSION,
                order.id(),
                order.code(),
                order.type().name(),
                status.name(),
                order.customerId(),
                order.contractId(),
                order.customerRef(),
                order.parentOrderId(),
                order.returnOfOrderId(),
                order.totalWeightKg(),
                order.totalVolumeM3(),
                order.totalPackages(),
                order.totalPallets(),
                order.lateCancel(),
                results,
                store.findReturnOrderIds(order.companyId(), order.id()),
                order.paperworkRequired());
    }
}
