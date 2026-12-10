package vn.anlogistics.tms.documents.application;

import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.documents.domain.PaperworkFilter;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Đơn còn nợ chứng từ gốc ({@code GET /paperwork}, DOC-01), cũ trước. */
@Service
public class ListPaperworkUseCase {

    private final CompanyContext context;
    private final PaperworkStore store;
    private final OrderApi orders;

    ListPaperworkUseCase(CompanyContext context, PaperworkStore store, OrderApi orders) {
        this.context = context;
        this.store = store;
        this.orders = orders;
    }

    @RequiresPermission(Permission.PAPERWORK_READ)
    @Transactional(readOnly = true)
    public PageResult<PaperworkViews.PaperworkView> handle(PaperworkFilter filter, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var rows = store.list(companyId, filter, page, size);
        var codes = orders
                .dispatchViews(
                        companyId,
                        rows.stream().map(PaperworkStore.Row::orderId).toList())
                .stream()
                .collect(Collectors.toMap(OrderApi.DispatchOrder::id, OrderApi.DispatchOrder::code));
        return new PageResult<>(
                rows.stream()
                        .map(r -> PaperworkViews.view(r, codes.get(r.orderId())))
                        .toList(),
                page,
                size,
                store.count(companyId, filter));
    }
}
