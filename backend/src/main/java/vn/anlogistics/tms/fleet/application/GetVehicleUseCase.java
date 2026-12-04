package vn.anlogistics.tms.fleet.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class GetVehicleUseCase {

    private final CompanyContext context;
    private final VehicleStore store;

    GetVehicleUseCase(CompanyContext context, VehicleStore store) {
        this.context = context;
        this.store = store;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public VehicleDto handle(UUID id) {
        var companyId = context.requireCompanyId();
        var row = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return VehicleDto.from(row);
    }
}
