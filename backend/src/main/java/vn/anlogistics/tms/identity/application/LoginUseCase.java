package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.ClientType;
import vn.anlogistics.tms.identity.domain.PhoneNormalizer;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.LoginRateLimiter;
import vn.anlogistics.tms.identity.infrastructure.SecurityProperties;
import vn.anlogistics.tms.identity.infrastructure.TmsUserPrincipal;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.identity.AccountLocked;
import vn.anlogistics.tms.shared.security.PublicEndpoint;

/**
 * PLT-01: đăng nhập bằng số điện thoại ({@code +84...}) và mật khẩu Argon2id; chống dò mật khẩu theo cặp tài khoản
 * và địa chỉ, theo tài khoản và theo địa chỉ; cùng một thông báo cho mọi trường hợp sai (tab 7, ADR-07, Đ-72).
 */
@Component
public class LoginUseCase {

    private static final Logger log = LoggerFactory.getLogger(LoginUseCase.class);

    public record Command(
            String phone,
            String password,
            ClientType client,
            @Nullable UUID deviceId,
            @Nullable String deviceName,
            String clientIp,
            @Nullable String userAgent,
            String sessionPrimaryId) {}

    public record Result(
            UUID userId,
            UUID companyId,
            String fullName,
            String phone,
            boolean mustChangePassword,
            Set<String> roles,
            Set<String> permissions,
            Duration sessionTimeout,
            ActorPrincipal principal) {}

    private final LoginRateLimiter rateLimiter;
    private final UserAuthStore authStore;
    private final CasbinRuleStore rules;
    private final UserSessionStore sessionStore;
    private final PasswordEncoder passwordEncoder;
    private final SecurityProperties properties;
    private final ApplicationEventPublisher events;
    private final IdGenerator ids;
    private final Clock clock;
    /** Băm bằng chính encoder đang dùng, để lần tính giả tốn đúng bằng lần tính thật. */
    private final String dummyHash;

    LoginUseCase(
            LoginRateLimiter rateLimiter,
            UserAuthStore authStore,
            CasbinRuleStore rules,
            UserSessionStore sessionStore,
            PasswordEncoder passwordEncoder,
            SecurityProperties properties,
            ApplicationEventPublisher events,
            IdGenerator ids,
            Clock clock) {
        this.rateLimiter = rateLimiter;
        this.authStore = authStore;
        this.rules = rules;
        this.sessionStore = sessionStore;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @PublicEndpoint
    @Transactional(noRollbackFor = BusinessRuleViolation.class)
    public Result handle(Command command) {
        rateLimiter.checkOrThrow(command.clientIp());

        String normalizedPhone;
        try {
            normalizedPhone = PhoneNormalizer.normalize(command.phone());
        } catch (BusinessRuleViolation ignored) {
            throw refuseAfterOneHash(command.password());
        }

        var userOpt = authStore.findByPhoneForUpdate(normalizedPhone);
        if (userOpt.isEmpty()) {
            throw refuseAfterOneHash(command.password());
        }

        var user = userOpt.get();
        var now = clock.instant();
        if (!user.isActive()) {
            throw refuseAfterOneHash(command.password());
        }
        if (user.lockedUntil() != null && user.lockedUntil().isAfter(now)) {
            log.warn("Blocked login for locked user {}", user.id());
            throw refuseAfterOneHash(command.password());
        }

        var source = new LoginRateLimiter.Source(user.id(), command.clientIp(), user.passwordHash());
        if (rateLimiter.isBlocked(source)) {
            log.warn("Blocked login for user {}: too many failures from one address", user.id());
            throw refuseAfterOneHash(command.password());
        }

        if (!passwordEncoder.matches(orEmpty(command.password()), user.passwordHash())) {
            boolean exhausted = rateLimiter.recordFailure(source);
            var lockedUntil = exhausted ? now.plus(properties.lockDuration()) : null;
            authStore.recordFailedLogin(user.id(), user.failedLoginCount() + 1, lockedUntil, now);
            if (lockedUntil != null) {
                announceLock(user, lockedUntil, now);
            }
            throw invalidCredentials();
        }

        rateLimiter.recordSuccess(source);
        authStore.recordSuccessfulLogin(user.id(), now);
        var roles = rules.rolesOfUser(user.companyId(), user.id());
        var permissions = authStore.implicitPermissions(user.companyId(), user.id());
        var client = command.client() == null ? ClientType.WEB : command.client();
        var timeout =
                client == ClientType.DRIVER_PWA ? properties.driverSessionTimeout() : properties.webSessionTimeout();

        sessionStore.record(
                command.sessionPrimaryId(),
                user.companyId(),
                user.id(),
                client,
                command.deviceId(),
                command.deviceName(),
                command.clientIp(),
                command.userAgent());

        return new Result(
                user.id(),
                user.companyId(),
                user.fullName(),
                user.phone(),
                user.mustChangePassword(),
                roles,
                permissions,
                timeout,
                new TmsUserPrincipal(user.id(), user.companyId(), roles, command.sessionPrimaryId()));
    }

    private void announceLock(UserAuthStore.AuthUserRow user, Instant lockedUntil, Instant now) {
        events.publishEvent(new AccountLocked(ids.newId(), now, user.companyId(), user.id(), lockedUntil));
        events.publishEvent(new AuditRecord(
                user.companyId(),
                "ACCOUNT_LOCKED",
                "User",
                user.id(),
                null,
                Map.of("lockedUntil", lockedUntil),
                null,
                null));
    }

    /** Vẫn tính băm một lần: trả lời nhanh hơn sẽ cho biết số điện thoại nào có tài khoản dùng được (Đ-67). */
    private BusinessRuleViolation refuseAfterOneHash(@Nullable String password) {
        passwordEncoder.matches(orEmpty(password), dummyHash);
        return invalidCredentials();
    }

    private static String orEmpty(@Nullable String password) {
        return password == null ? "" : password;
    }

    private static BusinessRuleViolation invalidCredentials() {
        return new BusinessRuleViolation(ErrorCode.UNAUTHENTICATED, List.of());
    }
}
