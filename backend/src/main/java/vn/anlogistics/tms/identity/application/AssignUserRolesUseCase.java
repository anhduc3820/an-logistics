package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-02: đặt tập vai trò của một người dùng, một giao dịch với nhật ký và phiên bản chính sách (Đ-23, BR-30). */
@Component
public class AssignUserRolesUseCase {

    public record Command(UUID userId, Set<String> roleCodes, long expectedVersion) {
        public Command {
            roleCodes = Set.copyOf(roleCodes);
        }
    }

    private final PolicyWrite write;
    private final RoleDirectory directory;
    private final CasbinRuleStore rules;
    private final PolicyChangePublisher publisher;
    private final Clock clock;

    AssignUserRolesUseCase(
            PolicyWrite write,
            RoleDirectory directory,
            CasbinRuleStore rules,
            PolicyChangePublisher publisher,
            Clock clock) {
        this.write = write;
        this.directory = directory;
        this.rules = rules;
        this.publisher = publisher;
        this.clock = clock;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public void handle(Command command) {
        var caller = write.caller();
        var user = directory
                .lockUser(caller.companyId(), command.userId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        PolicyWrite.requireVersion(user.version(), command.expectedVersion());
        // khoá phiên bản trước khi kiểm mã: mọi lần ghi chính sách (kể cả lưu trữ vai trò ở P04) xếp hàng
        rules.lockVersion();
        PolicyWrite.requireKnown(
                command.roleCodes(),
                directory.activeRoleCodes(caller.companyId(), command.roleCodes()),
                "roleCodes",
                "UNKNOWN_ROLE");
        var before = rules.rolesOfUser(caller.companyId(), command.userId());
        if (before.equals(command.roleCodes())) {
            return;
        }
        before.stream()
                .filter(code -> !command.roleCodes().contains(code))
                .forEach(code -> rules.unassign(caller.companyId(), command.userId(), code));
        command.roleCodes().stream()
                .filter(code -> !before.contains(code))
                .forEach(code -> rules.assign(caller.companyId(), command.userId(), code));
        var now = clock.instant();
        directory.touchUser(caller.companyId(), command.userId(), now, caller.userId());
        long version = rules.bumpVersion(now);
        write.audit(caller.companyId(), "User", command.userId(), "roles", before, command.roleCodes());
        publisher.afterCommit(version);
    }
}
