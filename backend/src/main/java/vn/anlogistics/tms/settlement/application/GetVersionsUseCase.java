package vn.anlogistics.tms.settlement.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02: lịch sử các phiên bản đã chốt của một kỳ ({@code GET /settlement/periods/{id}/versions}). */
@Component
public class GetVersionsUseCase {

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;

    GetVersionsUseCase(CompanyContext context, StatementStore store, StatementVersionStore versions) {
        this.context = context;
        this.store = store;
        this.versions = versions;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public List<SettlementViews.VersionSummaryView> handle(UUID periodId) {
        UUID companyId = context.requireCompanyId();
        store.findPeriodById(companyId, periodId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return versions.listVersions(companyId, periodId).stream()
                .map(SettlementViews.VersionSummaryView::of)
                .toList();
    }
}
