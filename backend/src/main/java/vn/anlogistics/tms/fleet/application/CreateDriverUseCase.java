package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class CreateDriverUseCase {

    public record Command(
            @Nullable UUID branchId,
            UUID userId,
            @Nullable String employeeCode,
            @Nullable UUID defaultVehicleId) {}

    private final CompanyContext context;
    private final IdentityApi identity;
    private final DriverStore store;
    private final ApplicationEventPublisher events;

    CreateDriverUseCase(
            CompanyContext context, IdentityApi identity, DriverStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.identity = identity;
        this.store = store;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public DriverDto handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var profile = identity.findUserProfile(companyId, cmd.userId())
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("userId", "USER_NOT_FOUND", "Tài khoản người dùng không tồn tại"))));
        if (!identity.userIdsWithPermission(companyId, Permission.DRIVER_SELF).contains(cmd.userId())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "userId",
                            "NOT_A_DRIVER_ACCOUNT",
                            "Tài khoản đang khoá hoặc không có vai trò dùng ứng dụng tài xế")));
        }
        var row = store.create(
                companyId,
                actorId,
                new DriverStore.CreateInput(cmd.branchId(), cmd.userId(), cmd.employeeCode(), cmd.defaultVehicleId()));
        events.publishEvent(new AuditRecord(
                companyId,
                "DRIVER_CREATED",
                "Driver",
                row.id(),
                null,
                Map.of("userId", row.userId().toString(), "status", row.status()),
                null,
                null));
        return DriverDto.from(row, profile);
    }
}
