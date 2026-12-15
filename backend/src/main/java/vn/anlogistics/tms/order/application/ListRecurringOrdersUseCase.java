package vn.anlogistics.tms.order.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-06: danh sách mẫu đơn định kỳ ({@code GET /recurring-orders}), kèm lỗi sinh đơn chưa xử lý (BR-32). */
@Component
public class ListRecurringOrdersUseCase {

    private final CompanyContext context;
    private final RecurringOrderStore store;

    ListRecurringOrdersUseCase(CompanyContext context, RecurringOrderStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public List<RecurringViews.RecurringOrderView> handle(boolean includeArchived) {
        UUID companyId = context.requireCompanyId();
        var errors = store.findOpenErrors(companyId);
        return store.list(companyId, includeArchived).stream()
                .map(r -> RecurringViews.RecurringOrderView.of(r, errors.get(r.id()), List.of()))
                .toList();
    }
}
