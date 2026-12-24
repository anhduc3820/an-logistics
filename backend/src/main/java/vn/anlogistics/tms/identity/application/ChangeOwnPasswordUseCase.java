package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.PasswordPolicy;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/**
 * PLT-01: người dùng tự đổi mật khẩu ({@code POST /me/password}), xoá cờ {@code must_change_password} và thu hồi các
 * phiên khác (Đ-67).
 */
@Component
public class ChangeOwnPasswordUseCase {

    public record Command(String currentPassword, String newPassword, String sessionPrimaryId) {}

    private final CompanyContext context;
    private final UserAuthStore authStore;
    private final UserSessionStore sessionStore;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ChangeOwnPasswordUseCase(
            CompanyContext context,
            UserAuthStore authStore,
            UserSessionStore sessionStore,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.authStore = authStore;
        this.sessionStore = sessionStore;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.events = events;
        this.clock = clock;
    }

    @AuthenticatedOnly
    @Transactional
    public void handle(Command command) {
        var actor = context.currentActor()
                .filter(a -> a.userId() != null && a.companyId() != null)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.UNAUTHENTICATED, List.of()));
        var user = authStore
                .findByIdForUpdate(actor.companyId(), actor.userId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.UNAUTHENTICATED, List.of()));
        if (command.currentPassword() == null
                || !passwordEncoder.matches(command.currentPassword(), user.passwordHash())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "currentPassword", "INVALID_CURRENT_PASSWORD", "Mật khẩu hiện tại không đúng")));
        }
        if (command.currentPassword().equals(command.newPassword())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "newPassword", "PASSWORD_UNCHANGED", "Mật khẩu mới phải khác mật khẩu hiện tại")));
        }
        passwordPolicy.validate(command.newPassword(), "newPassword");
        var hash = passwordEncoder.encode(command.newPassword());
        authStore.updatePassword(actor.companyId(), actor.userId(), hash, false, clock.instant(), actor.userId());
        sessionStore.revokeOthersForUser(actor.companyId(), actor.userId(), command.sessionPrimaryId());
        events.publishEvent(new AuditRecord(
                actor.companyId(),
                "PASSWORD_CHANGED",
                "User",
                actor.userId(),
                Map.of("mustChangePassword", user.mustChangePassword()),
                Map.of("mustChangePassword", false),
                null,
                null));
    }
}
