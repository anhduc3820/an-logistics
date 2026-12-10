package vn.anlogistics.tms.settlement.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.domain.ReopenRequestStatus;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02: danh sách đề nghị mở lại kỳ ({@code GET /settlement/reopen-requests}). */
@Component
public class ListReopenRequestsUseCase {

    private final CompanyContext context;
    private final StatementVersionStore versions;

    ListReopenRequestsUseCase(CompanyContext context, StatementVersionStore versions) {
        this.context = context;
        this.versions = versions;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public PageResult<SettlementViews.ReopenRequestView> handle(
            @Nullable ReopenRequestStatus status, @Nullable UUID periodId, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var rows = versions.listReopenRequests(companyId, status, periodId, page, size);
        return new PageResult<>(
                rows.items().stream().map(SettlementViews.ReopenRequestView::of).toList(),
                rows.page(),
                rows.size(),
                rows.total());
    }
}
