package vn.anlogistics.tms.order.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderSearchStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-05: tìm kiếm, lọc đơn ({@code GET /orders}); {@code pg_trgm} cho mã và mã tham chiếu. */
@Component
public class SearchOrdersUseCase {

    private final CompanyContext context;
    private final OrderSearchStore searchStore;
    private final RecurringOrderStore recurring;

    SearchOrdersUseCase(CompanyContext context, OrderSearchStore searchStore, RecurringOrderStore recurring) {
        this.context = context;
        this.searchStore = searchStore;
        this.recurring = recurring;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public PageResult<OrderViews.OrderSummaryView> handle(
            @Nullable String q,
            @Nullable OrderStatus status,
            @Nullable UUID customerId,
            @Nullable UUID branchId,
            @Nullable Instant fromDate,
            @Nullable Instant toDate,
            int page,
            int size,
            String sort) {
        var companyId = context.requireCompanyId();
        var criteria = new OrderSearchStore.SearchCriteria(q, status, customerId, branchId, fromDate, toDate);
        var result = searchStore.search(
                companyId, criteria, AccessScope.company(companyId), Math.max(0, page), Math.clamp(size, 1, 200), sort);
        var links = recurring.findRecurringLinks(
                companyId, result.items().stream().map(OrderStore.OrderRow::id).toList());
        return new PageResult<>(
                result.items().stream()
                        .map(r -> OrderViews.OrderSummaryView.from(r).withRecurringOrderId(links.get(r.id())))
                        .toList(),
                result.page(),
                result.size(),
                result.total());
    }
}
