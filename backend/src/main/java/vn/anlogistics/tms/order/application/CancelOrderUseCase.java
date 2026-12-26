package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.domain.OrderLifecyclePolicy;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-03: huỷ đơn ({@code POST /orders/{id}/cancel}). BR-04: bắt buộc lý do nhóm {@code CANCEL}; huỷ muộn giữ dữ liệu. */
@Component
public class CancelOrderUseCase {

    public record Command(
            UUID orderId,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            long version) {}

    private final CompanyContext context;
    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final SettingsApi settingsApi;
    private final OrderStatusRecalculator recalculator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CancelOrderUseCase(
            CompanyContext context,
            OrderStore store,
            OrderContentStore contentStore,
            SettingsApi settingsApi,
            OrderStatusRecalculator recalculator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.contentStore = contentStore;
        this.settingsApi = settingsApi;
        this.recalculator = recalculator;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public OrderViews.OrderDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var order = store.findByIdForUpdate(companyId, cmd.orderId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.isPeriodLocked(companyId, order.id())) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        String reasonCode = OrderSupport.requireReason(
                        settingsApi, companyId, "CANCEL", cmd.reasonCode(), cmd.reasonNote())
                .code();
        if (!OrderLifecyclePolicy.canCancel(order.status(), store.hasChildOrders(companyId, order.id()))) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        var points = contentStore.findPoints(companyId, order.id());
        boolean late = OrderLifecyclePolicy.isLateCancel(OrderSupport.snapshots(points));
        Instant now = Instant.now(clock);
        if (store.markCancelled(companyId, order.id(), cmd.version(), reasonCode, late, now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        var cancelled = store.findById(companyId, order.id()).orElseThrow();
        events.publishEvent(new OrderCancelled(ids.newId(), now, companyId, order.id(), reasonCode, late));
        events.publishEvent(new OrderStatusChanged(
                ids.newId(), now, companyId, order.id(), order.status().name(), OrderStatus.CANCELLED.name()));
        events.publishEvent(recalculator.completed(cancelled, OrderStatus.CANCELLED, points));
        events.publishEvent(new AuditRecord(
                companyId, "ORDER_CANCELLED", "Order", order.id(), order, cancelled, reasonCode, cmd.reasonNote()));
        if (order.parentOrderId() != null) {
            recalculator.syncParent(companyId, order.parentOrderId());
        }
        return OrderViews.OrderDetailView.of(cancelled, points, contentStore.findItems(companyId, order.id()));
    }
}
