package vn.anlogistics.tms.fleet.application;

import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.AuditActions;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-03: xem hồ sơ tài xế; ghi nhật ký {@code PERSONAL_DATA_VIEWED} theo tab 7 § Dữ liệu cá nhân. */
@Component
public class GetDriverUseCase {

    private final CompanyContext context;
    private final IdentityApi identity;
    private final DriverStore store;
    private final ApplicationEventPublisher events;

    GetDriverUseCase(
            CompanyContext context, IdentityApi identity, DriverStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.identity = identity;
        this.store = store;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_READ)
    public DriverDto handle(UUID id) {
        var companyId = context.requireCompanyId();
        var row = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var profile = identity.findUserProfile(companyId, row.userId()).orElse(null);
        events.publishEvent(new AuditRecord(
                companyId,
                AuditActions.PERSONAL_DATA_VIEWED,
                "Driver",
                row.id(),
                null,
                Map.of("driverId", row.id().toString(), "userId", row.userId().toString()),
                null,
                null));
        return DriverDto.from(row, profile);
    }
}
