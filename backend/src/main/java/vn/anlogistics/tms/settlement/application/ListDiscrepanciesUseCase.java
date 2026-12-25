package vn.anlogistics.tms.settlement.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.domain.DiscrepancyStatus;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-24: sai lệch của kỳ đã chốt ({@code GET /settlement/discrepancies}; Đ-68). */
@Component
public class ListDiscrepanciesUseCase {

    private final CompanyContext context;
    private final PeriodDiscrepancyStore store;
    private final MasterdataApi masterdata;

    ListDiscrepanciesUseCase(CompanyContext context, PeriodDiscrepancyStore store, MasterdataApi masterdata) {
        this.context = context;
        this.store = store;
        this.masterdata = masterdata;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public PageResult<SettlementViews.DiscrepancyView> handle(
            @Nullable DiscrepancyStatus status, @Nullable UUID periodId, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var rows = store.list(companyId, status, periodId, page, size);
        return new PageResult<>(
                rows.items().stream()
                        .map(row -> SettlementViews.toDiscrepancyView(companyId, row, masterdata))
                        .toList(),
                rows.page(),
                rows.size(),
                rows.total());
    }
}
