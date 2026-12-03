package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.domain.ClientType;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.LoginRateLimiter;
import vn.anlogistics.tms.identity.infrastructure.SecurityProperties;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class LoginUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID USER_ID = UUID.fromString("00000000-0000-7000-8000-000000000010");

    private LoginRateLimiter rateLimiter;
    private UserAuthStore authStore;
    private CasbinRuleStore rules;
    private UserSessionStore sessionStore;
    private PasswordEncoder passwordEncoder;
    private LoginUseCase useCase;

    @BeforeEach
    void setUp() {
        rateLimiter = mock(LoginRateLimiter.class);
        authStore = mock(UserAuthStore.class);
        rules = mock(CasbinRuleStore.class);
        sessionStore = mock(UserSessionStore.class);
        passwordEncoder = mock(PasswordEncoder.class);
        var props = new SecurityProperties(
                5, Duration.ofMinutes(15), 20, Duration.ofHours(8), Duration.ofDays(30), Duration.ofMinutes(5));
        useCase = new LoginUseCase(
                rateLimiter, authStore, rules, sessionStore, passwordEncoder, props, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void wrongPhoneAndWrongPasswordReturnSameErrorCode() {
        when(authStore.findByPhoneForUpdate("+84901234567")).thenReturn(Optional.empty());
        when(authStore.findByPhoneForUpdate("+84901234568")).thenReturn(Optional.of(activeUser(0, null)));
        when(passwordEncoder.matches("bad-pass", "hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.handle(command("0901234567", "any")))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var v = (BusinessRuleViolation) ex;
                    assertThat(v.code()).isEqualTo(ErrorCode.UNAUTHENTICATED);
                    assertThat(v.details()).isEmpty();
                });

        assertThatThrownBy(() -> useCase.handle(command("0901234568", "bad-pass")))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var v = (BusinessRuleViolation) ex;
                    assertThat(v.code()).isEqualTo(ErrorCode.UNAUTHENTICATED);
                    assertThat(v.details()).isEmpty();
                });

        verify(authStore).recordFailedLogin(USER_ID, 1, null, NOW);
    }

    @Test
    void fifthFailedLoginLocksAccountFor15Minutes() {
        when(authStore.findByPhoneForUpdate("+84901234568")).thenReturn(Optional.of(activeUser(4, null)));
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.handle(command("0901234568", "bad")))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verify(authStore).recordFailedLogin(USER_ID, 5, NOW.plus(Duration.ofMinutes(15)), NOW);
    }

    @Test
    void lockedAccountIsRejectedEvenWithCorrectPassword() {
        when(authStore.findByPhoneForUpdate("+84901234568"))
                .thenReturn(Optional.of(activeUser(5, NOW.plus(Duration.ofMinutes(10)))));

        assertThatThrownBy(() -> useCase.handle(command("0901234568", "good")))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void successfulLoginResetsFailuresAndAppliesClientTimeout() {
        when(authStore.findByPhoneForUpdate("+84901234568")).thenReturn(Optional.of(activeUser(2, null)));
        when(passwordEncoder.matches("AnLog!2026#Safe", "hash")).thenReturn(true);
        when(rules.rolesOfUser(COMPANY_ID, USER_ID)).thenReturn(Set.of("DRIVER"));
        when(authStore.implicitPermissions(COMPANY_ID, USER_ID)).thenReturn(Set.of("driver.self"));

        var result = useCase.handle(new LoginUseCase.Command(
                "0901234568", "AnLog!2026#Safe", ClientType.DRIVER_PWA, null, "Pixel", "127.0.0.1", "UA", "sess-1"));

        assertThat(result.sessionTimeout()).isEqualTo(Duration.ofDays(30));
        assertThat(result.roles()).containsExactly("DRIVER");
        assertThat(result.permissions()).containsExactly("driver.self");
        verify(authStore).recordSuccessfulLogin(USER_ID, NOW);
        verify(sessionStore)
                .record(
                        eq("sess-1"),
                        eq(COMPANY_ID),
                        eq(USER_ID),
                        eq(ClientType.DRIVER_PWA),
                        isNull(),
                        eq("Pixel"),
                        eq("127.0.0.1"),
                        eq("UA"));
    }

    private static LoginUseCase.Command command(String phone, String password) {
        return new LoginUseCase.Command(phone, password, ClientType.WEB, null, null, "127.0.0.1", null, "sess-1");
    }

    private static UserAuthStore.AuthUserRow activeUser(int failedCount, Instant lockedUntil) {
        return new UserAuthStore.AuthUserRow(
                USER_ID, COMPANY_ID, "+84901234568", "Tài xế A", "hash", false, "ACTIVE", failedCount, lockedUntil, 0);
    }
}
