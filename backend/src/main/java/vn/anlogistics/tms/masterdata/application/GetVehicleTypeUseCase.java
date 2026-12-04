package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.VehicleTypeStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-01: chi tiết loại xe ({@code GET /vehicle-types/{id}}). */
@Component
public class GetVehicleTypeUseCase {

    private final CompanyContext context;
    private final VehicleTypeStore store;

    GetVehicleTypeUseCase(CompanyContext context, VehicleTypeStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public ListVehicleTypesUseCase.VehicleTypeView handle(UUID id) {
        return store.findById(context.requireCompanyId(), id)
                .map(ListVehicleTypesUseCase.VehicleTypeView::from)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
    }
}
