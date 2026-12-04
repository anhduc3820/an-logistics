package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * PLT-02: lưu trữ vai trò tuỳ chỉnh; vai trò hệ thống ({@code is_system = true}) không lưu trữ được (tab 7); chặn lưu
 * trữ nếu khiến công ty mất quản trị viên giữ {@code user.manage} cuối cùng (Đ-34).
 */
@Component
public class ArchiveRoleUseCase {

    private final PolicyWrite write;
    private final RoleDirectory directory;
    private final CasbinRuleStore rules;
    private final UserAdminStore userAdminStore;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ArchiveRoleUseCase(
            PolicyWrite write,
            RoleDirectory directory,
            CasbinRuleStore rules,
            UserAdminStore userAdminStore,
            ApplicationEventPublisher events,
            Clock clock) {
        this.write = write;
        this.directory = directory;
        this.rules = rules;
        this.userAdminStore = userAdminStore;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public void handle(UUID roleId, long expectedVersion) {
        var caller = write.caller();
        var role = directory
                .findRole(caller.companyId(), roleId)
                .filter(r -> r.archivedAt() == null)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        PolicyWrite.requireVersion(role.version(), expectedVersion);
        if (role.isSystem()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "roleId", "SYSTEM_ROLE_IMMUTABLE", "Không thể lưu trữ vai trò hệ thống")));
        }
        rules.lockVersion();
        if (rules.permissionsOfRole(caller.companyId(), role.code()).contains(Permission.USER_MANAGE.code())) {
            long totalManagers = userAdminStore.countActiveUsersWithPermission(
                    caller.companyId(), Permission.USER_MANAGE.code(), null, null);
            long remainingManagers = userAdminStore.countActiveUsersWithPermission(
                    caller.companyId(), Permission.USER_MANAGE.code(), null, role.code());
            if (totalManagers > 0 && remainingManagers == 0) {
                throw new BusinessRuleViolation(
                        ErrorCode.LAST_USER_MANAGER,
                        List.of(new FieldViolation(
                                "roleId",
                                "LAST_USER_MANAGER",
                                "Không thể lưu trữ vai trò cuối cùng đang giữ quyền user.manage")));
            }
        }
        var now = clock.instant();
        directory.archiveRole(caller.companyId(), roleId, now, caller.userId());
        events.publishEvent(new AuditRecord(
                caller.companyId(),
                "ROLE_ARCHIVED",
                "Role",
                roleId,
                Map.of("code", role.code()),
                Map.of("archivedAt", now.toString()),
                null,
                null));
    }
}
