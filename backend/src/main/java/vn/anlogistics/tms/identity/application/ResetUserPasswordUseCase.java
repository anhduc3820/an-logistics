package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.PasswordPolicy;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * PLT-01: quản trị đặt lại mật khẩu ({@code POST /users/{id}/reset-password}); đặt {@code must_change_password = true}
 * và thu hồi mọi phiên hiện có (tab 7).
 */
@Component
public class ResetUserPasswordUseCase {

    public record Command(UUID userId, String newPassword) {}

    private final PolicyWrite write;
    private final UserAuthStore authStore;
    private final UserSessionStore sessionStore;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ResetUserPasswordUseCase(
            PolicyWrite write,
            UserAuthStore authStore,
            UserSessionStore sessionStore,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher events,
            Clock clock) {
        this.write = write;
        this.authStore = authStore;
        this.sessionStore = sessionStore;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public void handle(Command command) {
        var caller = write.caller();
        var user = authStore
                .findById(caller.companyId(), command.userId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        passwordPolicy.validate(command.newPassword(), "newPassword");
        var hash = passwordEncoder.encode(command.newPassword());
        authStore.updatePassword(caller.companyId(), user.id(), hash, true, clock.instant(), caller.userId());
        sessionStore.revokeAllForUser(caller.companyId(), user.id(), caller.userId());
        events.publishEvent(new AuditRecord(
                caller.companyId(),
                "PASSWORD_RESET",
                "User",
                user.id(),
                null,
                Map.of("mustChangePassword", true),
                null,
                null));
    }
}
