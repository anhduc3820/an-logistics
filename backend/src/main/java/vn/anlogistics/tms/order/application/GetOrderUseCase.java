package vn.anlogistics.tms.order.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-01: chi tiết đơn ({@code GET /orders/{id}}). */
@Component
public class GetOrderUseCase {

    private final CompanyContext context;
    private final OrderStore store;
    private final RecurringOrderStore recurring;

    GetOrderUseCase(CompanyContext context, OrderStore store, RecurringOrderStore recurring) {
        this.context = context;
        this.store = store;
        this.recurring = recurring;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public OrderViews.OrderDetailView handle(UUID orderId) {
        UUID companyId = context.requireCompanyId();
        var order =
                store.findById(companyId, orderId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return OrderViews.OrderDetailView.of(
                        order, store.findPoints(companyId, orderId), store.findItems(companyId, orderId))
                .withChildren(store.findChildOrders(companyId, orderId))
                .withRecurringOrderId(recurring
                        .findRecurringLinks(companyId, List.of(orderId))
                        .get(orderId));
    }
}
