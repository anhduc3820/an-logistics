package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.PasswordPolicy;
import vn.anlogistics.tms.identity.domain.PhoneNormalizer;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-01: quản trị tạo tài khoản mới ({@code POST /users}), đặt {@code must_change_password = true}. */
@Component
public class CreateUserUseCase {

    public record Command(String phone, String fullName, String password, Set<String> roleCodes, Set<UUID> branchIds) {
        public Command {
            roleCodes = roleCodes == null ? Set.of() : Set.copyOf(roleCodes);
            branchIds = branchIds == null ? Set.of() : Set.copyOf(branchIds);
        }
    }

    private final PolicyWrite write;
    private final UserAdminStore store;
    private final RoleDirectory directory;
    private final CasbinRuleStore rules;
    private final PolicyChangePublisher publisher;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateUserUseCase(
            PolicyWrite write,
            UserAdminStore store,
            RoleDirectory directory,
            CasbinRuleStore rules,
            PolicyChangePublisher publisher,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.write = write;
        this.store = store;
        this.directory = directory;
        this.rules = rules;
        this.publisher = publisher;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public ListUsersUseCase.UserView handle(Command command) {
        var caller = write.caller();
        var normalizedPhone = PhoneNormalizer.normalize(command.phone());
        passwordPolicy.validate(command.password(), "password");
        if (store.phoneExists(normalizedPhone, null)) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("phone", "DUPLICATE_PHONE", "Số điện thoại đã tồn tại")));
        }

        rules.lockVersion();
        if (!command.roleCodes().isEmpty()) {
            PolicyWrite.requireKnown(
                    command.roleCodes(),
                    directory.activeRoleCodes(caller.companyId(), command.roleCodes()),
                    "roleCodes",
                    "UNKNOWN_ROLE");
        }

        var id = ids.newId();
        var now = clock.instant();
        var hash = passwordEncoder.encode(command.password());
        store.insert(id, caller.companyId(), normalizedPhone, command.fullName().trim(), hash, now, caller.userId());
        if (!command.branchIds().isEmpty()) {
            store.replaceBranches(caller.companyId(), id, command.branchIds());
        }
        if (!command.roleCodes().isEmpty()) {
            command.roleCodes().forEach(code -> rules.assign(caller.companyId(), id, code));
            long version = rules.bumpVersion(now);
            publisher.afterCommit(version);
        }

        events.publishEvent(new AuditRecord(
                caller.companyId(),
                "USER_CREATED",
                "User",
                id,
                null,
                Map.of(
                        "fullName",
                        command.fullName().trim(),
                        "status",
                        "ACTIVE",
                        "roles",
                        command.roleCodes().stream().sorted().toList(),
                        "branchIds",
                        command.branchIds().stream().sorted().toList()),
                null,
                null));

        return new ListUsersUseCase.UserView(
                id,
                normalizedPhone,
                command.fullName().trim(),
                "ACTIVE",
                true,
                command.roleCodes(),
                command.branchIds(),
                0);
    }
}
