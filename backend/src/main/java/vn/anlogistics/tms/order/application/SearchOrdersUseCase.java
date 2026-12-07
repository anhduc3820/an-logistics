package vn.anlogistics.tms.order.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-05: tìm kiếm, lọc đơn ({@code GET /orders}); {@code pg_trgm} cho mã và mã tham chiếu. */
@Component
public class SearchOrdersUseCase {

    private final CompanyContext context;
    private final OrderStore store;

    SearchOrdersUseCase(CompanyContext context, OrderStore store) {
        this.context = context;
        this.store = store;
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
        var criteria = new OrderStore.SearchCriteria(q, status, customerId, branchId, fromDate, toDate);
        var result = store.search(
                companyId, criteria, AccessScope.company(companyId), Math.max(0, page), Math.clamp(size, 1, 200), sort);
        return new PageResult<>(
                result.items().stream().map(OrderViews.OrderSummaryView::from).toList(),
                result.page(),
                result.size(),
                result.total());
    }
}
