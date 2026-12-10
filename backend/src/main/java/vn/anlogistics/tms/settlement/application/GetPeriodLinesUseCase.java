package vn.anlogistics.tms.settlement.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-01: kỳ và dòng bảng kê ({@code GET /settlement/periods/{id}/lines}). */
@Component
public class GetPeriodLinesUseCase {

    private final CompanyContext context;
    private final StatementStore store;
    private final MasterdataApi masterdata;

    GetPeriodLinesUseCase(CompanyContext context, StatementStore store, MasterdataApi masterdata) {
        this.context = context;
        this.store = store;
        this.masterdata = masterdata;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public SettlementViews.PeriodLinesView handle(UUID periodId) {
        UUID companyId = context.requireCompanyId();
        var period = store.findPeriodById(companyId, periodId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var lines = store.listLinesByPeriod(companyId, periodId).stream()
                .map(l -> SettlementViews.toLineView(l, masterdata))
                .toList();
        return new SettlementViews.PeriodLinesView(SettlementViews.toPeriodView(period, masterdata), lines);
    }
}
