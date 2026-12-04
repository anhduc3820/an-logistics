package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.CarrierStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-07: chi tiết nhà xe thuê ngoài ({@code GET /carriers/{id}}). */
@Component
public class GetCarrierUseCase {

    private final CompanyContext context;
    private final CarrierStore store;
    private final ListCarriersUseCase mapper;

    GetCarrierUseCase(CompanyContext context, CarrierStore store, ListCarriersUseCase mapper) {
        this.context = context;
        this.store = store;
        this.mapper = mapper;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public ListCarriersUseCase.CarrierView handle(UUID id) {
        var companyId = context.requireCompanyId();
        var row = store.findById(companyId, id)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        return mapper.toView(companyId, row);
    }
}
