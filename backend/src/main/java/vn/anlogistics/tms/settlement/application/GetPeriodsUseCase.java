package vn.anlogistics.tms.settlement.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-01: danh sách kỳ đối soát ({@code GET /settlement/periods}). */
@Component
public class GetPeriodsUseCase {

    private final CompanyContext context;
    private final StatementStore store;
    private final MasterdataApi masterdata;

    GetPeriodsUseCase(CompanyContext context, StatementStore store, MasterdataApi masterdata) {
        this.context = context;
        this.store = store;
        this.masterdata = masterdata;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public PageResult<SettlementViews.PeriodView> handle(
            @Nullable UUID customerId, @Nullable SettlementPeriodStatus status, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var rows = store.listPeriods(companyId, customerId, status, page, size);
        var items = rows.items().stream()
                .map(r -> SettlementViews.toPeriodView(r, masterdata))
                .toList();
        return new PageResult<>(items, rows.page(), rows.size(), rows.total());
    }
}
