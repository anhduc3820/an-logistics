package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.PhoneNormalizer;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.identity.UserDisabled;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * PLT-01: cập nhật tài khoản, gán vai trò, chi nhánh, khoá/mở tài khoản ({@code PUT /users/{id}}).
 * Khoá tài khoản sẽ thu hồi mọi phiên ngay lập tức; chặn khoá hoặc gỡ quyền của quản trị viên giữ
 * {@code user.manage} cuối cùng (Đ-34).
 */
@Component
public class UpdateUserUseCase {

    public record Command(
            UUID userId,
            String phone,
            String fullName,
            String status,
            @Nullable Set<String> roleCodes,
            @Nullable Set<UUID> branchIds,
            long expectedVersion) {}

    private final PolicyWrite write;
    private final UserAdminStore store;
    private final RoleDirectory directory;
    private final CasbinRuleStore rules;
    private final PolicyChangePublisher publisher;
    private final UserSessionStore sessionStore;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final IdGenerator ids;

    UpdateUserUseCase(
            PolicyWrite write,
            UserAdminStore store,
            RoleDirectory directory,
            CasbinRuleStore rules,
            PolicyChangePublisher publisher,
            UserSessionStore sessionStore,
            ApplicationEventPublisher events,
            Clock clock,
            IdGenerator ids) {
        this.write = write;
        this.store = store;
        this.directory = directory;
        this.rules = rules;
        this.publisher = publisher;
        this.sessionStore = sessionStore;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public ListUsersUseCase.UserView handle(Command command) {
        var caller = write.caller();
        var existing = store.findById(caller.companyId(), command.userId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        PolicyWrite.requireVersion(existing.version(), command.expectedVersion());

        if (!"ACTIVE".equals(command.status()) && !"DISABLED".equals(command.status())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "status", "INVALID_STATUS", "Trạng thái chỉ nhận ACTIVE hoặc DISABLED")));
        }

        var normalizedPhone = PhoneNormalizer.normalize(command.phone());
        if (store.phoneExists(normalizedPhone, command.userId())) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("phone", "DUPLICATE_PHONE", "Số điện thoại đã tồn tại")));
        }

        rules.lockVersion();
        var beforeRoles = rules.rolesOfUser(caller.companyId(), command.userId());
        var targetRoles = command.roleCodes() == null ? beforeRoles : Set.copyOf(command.roleCodes());
        if (command.roleCodes() != null && !targetRoles.isEmpty()) {
            PolicyWrite.requireKnown(
                    targetRoles,
                    directory.activeRoleCodes(caller.companyId(), targetRoles),
                    "roleCodes",
                    "UNKNOWN_ROLE");
        }

        // Đ-34: chặn khoá tài khoản hoặc gỡ vai trò giữ user.manage của quản trị viên cuối cùng
        boolean becomingDisabled = "ACTIVE".equals(existing.status()) && "DISABLED".equals(command.status());
        boolean rolesChanged = !beforeRoles.equals(targetRoles);
        if (becomingDisabled || rolesChanged) {
            long otherManagers = store.countActiveUsersWithPermission(
                    caller.companyId(), Permission.USER_MANAGE.code(), command.userId(), null);
            boolean targetKeepsManage = "ACTIVE".equals(command.status())
                    && targetRoles.stream()
                            .anyMatch(r -> rules.permissionsOfRole(caller.companyId(), r)
                                    .contains(Permission.USER_MANAGE.code()));
            if (otherManagers == 0 && !targetKeepsManage) {
                throw new BusinessRuleViolation(
                        ErrorCode.LAST_USER_MANAGER,
                        List.of(new FieldViolation(
                                "status",
                                "LAST_USER_MANAGER",
                                "Không thể gỡ quyền user.manage hoặc khoá quản trị viên cuối cùng")));
            }
        }

        var now = clock.instant();
        int updated = store.update(
                caller.companyId(),
                command.userId(),
                normalizedPhone,
                command.fullName().trim(),
                command.status(),
                command.expectedVersion(),
                now,
                caller.userId());
        if (updated == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }

        if (rolesChanged) {
            beforeRoles.stream()
                    .filter(code -> !targetRoles.contains(code))
                    .forEach(code -> rules.unassign(caller.companyId(), command.userId(), code));
            targetRoles.stream()
                    .filter(code -> !beforeRoles.contains(code))
                    .forEach(code -> rules.assign(caller.companyId(), command.userId(), code));
            long policyVersion = rules.bumpVersion(now);
            publisher.afterCommit(policyVersion);
        }

        var beforeBranches = store.branchesOfUser(caller.companyId(), command.userId());
        var targetBranches = command.branchIds() == null ? beforeBranches : Set.copyOf(command.branchIds());
        if (command.branchIds() != null && !beforeBranches.equals(targetBranches)) {
            store.replaceBranches(caller.companyId(), command.userId(), targetBranches);
        }

        if (becomingDisabled) {
            sessionStore.revokeAllForUser(caller.companyId(), command.userId(), caller.userId());
            events.publishEvent(new UserDisabled(ids.newId(), now, caller.companyId(), command.userId()));
        }

        events.publishEvent(new AuditRecord(
                caller.companyId(),
                "USER_UPDATED",
                "User",
                command.userId(),
                Map.of(
                        "fullName",
                        existing.fullName(),
                        "status",
                        existing.status(),
                        "roles",
                        beforeRoles.stream().sorted().toList(),
                        "branchIds",
                        beforeBranches.stream().sorted().toList()),
                Map.of(
                        "fullName",
                        command.fullName().trim(),
                        "status",
                        command.status(),
                        "roles",
                        targetRoles.stream().sorted().toList(),
                        "branchIds",
                        targetBranches.stream().sorted().toList()),
                null,
                null));

        return new ListUsersUseCase.UserView(
                command.userId(),
                normalizedPhone,
                command.fullName().trim(),
                command.status(),
                existing.mustChangePassword(),
                targetRoles,
                targetBranches,
                existing.version() + 1);
    }
}
