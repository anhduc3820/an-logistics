package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.DriverLeaveStore;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class ListDriverLeavesUseCase {

    private final CompanyContext context;
    private final DriverStore drivers;
    private final DriverLeaveStore leaves;

    ListDriverLeavesUseCase(CompanyContext context, DriverStore drivers, DriverLeaveStore leaves) {
        this.context = context;
        this.drivers = drivers;
        this.leaves = leaves;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(Permission.FLEET_READ)
    public List<DriverLeaveDto> handle(UUID driverId) {
        var companyId = context.requireCompanyId();
        if (drivers.findById(companyId, driverId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        return leaves.listByDriver(companyId, driverId).stream()
                .map(DriverLeaveDto::from)
                .toList();
    }
}
