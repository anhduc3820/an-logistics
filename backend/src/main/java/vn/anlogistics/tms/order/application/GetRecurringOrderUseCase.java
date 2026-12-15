package vn.anlogistics.tms.order.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-06: chi tiết mẫu đơn định kỳ ({@code GET /recurring-orders/{id}}) kèm 10 lần chạy gần nhất. */
@Component
public class GetRecurringOrderUseCase {

    private final CompanyContext context;
    private final RecurringOrderStore store;

    GetRecurringOrderUseCase(CompanyContext context, RecurringOrderStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public RecurringViews.RecurringOrderView handle(UUID id) {
        UUID companyId = context.requireCompanyId();
        var row = store.find(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return RecurringViews.RecurringOrderView.of(
                row, store.findOpenErrors(companyId).get(id), store.findRecentRuns(id, 10));
    }
}
