package vn.anlogistics.tms.settlement.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.domain.VersionDiff;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-02: so sánh hai phiên bản bảng kê theo từng {@code orderId} ({@code GET /settlement/periods/{id}/versions/{a}/diff/{b}}). */
@Component
public class DiffVersionsUseCase {

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;

    DiffVersionsUseCase(CompanyContext context, StatementStore store, StatementVersionStore versions) {
        this.context = context;
        this.store = store;
        this.versions = versions;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public VersionDiff.StatementVersionDiff handle(UUID periodId, String versionRefA, String versionRefB) {
        UUID companyId = context.requireCompanyId();
        store.findPeriodById(companyId, periodId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var verA = resolve(companyId, periodId, versionRefA)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var verB = resolve(companyId, periodId, versionRefB)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return VersionDiff.compare(verA.versionNo(), verA.lines(), verB.versionNo(), verB.lines());
    }

    private Optional<StatementVersionStore.VersionFullRow> resolve(UUID companyId, UUID periodId, String ref) {
        try {
            int versionNo = Integer.parseInt(ref);
            return versions.findVersionByNo(companyId, periodId, versionNo);
        } catch (NumberFormatException ignored) {
            try {
                UUID versionId = UUID.fromString(ref);
                return versions.findVersionById(companyId, periodId, versionId);
            } catch (IllegalArgumentException ex) {
                throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
            }
        }
    }
}
