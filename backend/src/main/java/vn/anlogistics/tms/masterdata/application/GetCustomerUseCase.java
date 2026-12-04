package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: chi tiết khách hàng ({@code GET /customers/{id}}). */
@Component
public class GetCustomerUseCase {

    private final CompanyContext context;
    private final CustomerStore store;

    GetCustomerUseCase(CompanyContext context, CustomerStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public ListCustomersUseCase.CustomerView handle(UUID id) {
        return store.findCustomer(context.requireCompanyId(), id)
                .map(ListCustomersUseCase.CustomerView::from)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
    }
}
