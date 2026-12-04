package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.ContractStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-05: chi tiết hợp đồng ({@code GET /contracts/{id}}). */
@Component
public class GetContractUseCase {

    private final CompanyContext context;
    private final ContractStore store;
    private final Clock clock;

    GetContractUseCase(CompanyContext context, ContractStore store, Clock clock) {
        this.context = context;
        this.store = store;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public ListContractsUseCase.ContractView handle(UUID id) {
        var today = BusinessTime.today(clock);
        return store.findById(context.requireCompanyId(), id)
                .map(c -> ListContractsUseCase.ContractView.from(c, today))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
    }
}
