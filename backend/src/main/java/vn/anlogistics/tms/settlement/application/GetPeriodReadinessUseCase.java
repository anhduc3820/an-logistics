package vn.anlogistics.tms.settlement.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02, BR-24: việc còn dở của kỳ trước khi chốt ({@code GET /settlement/periods/{id}/readiness}; Đ-71). */
@Component
public class GetPeriodReadinessUseCase {

    private final CompanyContext context;
    private final StatementStore store;
    private final PeriodReadinessReader readiness;

    GetPeriodReadinessUseCase(CompanyContext context, StatementStore store, PeriodReadinessReader readiness) {
        this.context = context;
        this.store = store;
        this.readiness = readiness;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public PeriodReadiness handle(UUID periodId) {
        return readiness.read(store.findPeriodById(context.requireCompanyId(), periodId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND)));
    }
}
