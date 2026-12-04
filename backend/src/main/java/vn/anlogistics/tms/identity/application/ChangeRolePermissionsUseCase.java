package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-02: đổi tập quyền của một vai trò, một giao dịch với nhật ký và phiên bản chính sách (Đ-23, BR-30). */
@Component
public class ChangeRolePermissionsUseCase {

    public record Command(UUID roleId, Set<String> permissionCodes, long expectedVersion) {
        public Command {
            permissionCodes = Set.copyOf(permissionCodes);
        }
    }

    private final PolicyWrite write;
    private final RoleDirectory directory;
    private final CasbinRuleStore rules;
    private final UserAdminStore userAdminStore;
    private final PolicyChangePublisher publisher;
    private final Clock clock;

    ChangeRolePermissionsUseCase(
            PolicyWrite write,
            RoleDirectory directory,
            CasbinRuleStore rules,
            UserAdminStore userAdminStore,
            PolicyChangePublisher publisher,
            Clock clock) {
        this.write = write;
        this.directory = directory;
        this.rules = rules;
        this.userAdminStore = userAdminStore;
        this.publisher = publisher;
        this.clock = clock;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public void handle(Command command) {
        var caller = write.caller();
        var role = directory
                .lockRole(caller.companyId(), command.roleId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        PolicyWrite.requireVersion(role.version(), command.expectedVersion());
        // khoá phiên bản trước khi kiểm mã: mọi lần ghi chính sách (kể cả lưu trữ vai trò ở P04) xếp hàng
        rules.lockVersion();
        PolicyWrite.requireKnown(
                command.permissionCodes(),
                directory.knownPermissions(command.permissionCodes()),
                "permissionCodes",
                "UNKNOWN_PERMISSION");
        var before = rules.permissionsOfRole(caller.companyId(), role.code());
        if (before.equals(command.permissionCodes())) {
            return;
        }
        // Đ-34: chặn bỏ user.manage khỏi vai trò cuối cùng đang có người dùng ACTIVE giữ
        boolean removingManage = before.contains(Permission.USER_MANAGE.code())
                && !command.permissionCodes().contains(Permission.USER_MANAGE.code());
        if (removingManage) {
            long totalManagers = userAdminStore.countActiveUsersWithPermission(
                    caller.companyId(), Permission.USER_MANAGE.code(), null, null);
            long remainingManagers = userAdminStore.countActiveUsersWithPermission(
                    caller.companyId(), Permission.USER_MANAGE.code(), null, role.code());
            if (totalManagers > 0 && remainingManagers == 0) {
                throw new BusinessRuleViolation(
                        ErrorCode.LAST_USER_MANAGER,
                        List.of(new FieldViolation(
                                "permissionCodes",
                                "LAST_USER_MANAGER",
                                "Không thể bỏ quyền user.manage khỏi vai trò cuối cùng đang có quản trị viên")));
            }
        }
        before.stream()
                .filter(code -> !command.permissionCodes().contains(code))
                .forEach(code -> rules.revoke(caller.companyId(), role.code(), code));
        command.permissionCodes().stream()
                .filter(code -> !before.contains(code))
                .forEach(code -> rules.grant(caller.companyId(), role.code(), code));
        var now = clock.instant();
        directory.touchRole(caller.companyId(), command.roleId(), now, caller.userId());
        long version = rules.bumpVersion(now);
        write.audit(caller.companyId(), "Role", command.roleId(), "permissions", before, command.permissionCodes());
        publisher.afterCommit(version);
    }
}
