package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.domain.ClientType;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.LoginRateLimiter;
import vn.anlogistics.tms.identity.infrastructure.SecurityProperties;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.events.identity.AccountLocked;

class LoginUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID USER_ID = UUID.fromString("00000000-0000-7000-8000-000000000010");

    private static final LoginRateLimiter.Source SOURCE = new LoginRateLimiter.Source(USER_ID, "127.0.0.1", "hash");

    private LoginRateLimiter rateLimiter;
    private UserAuthStore authStore;
    private CasbinRuleStore rules;
    private UserSessionStore sessionStore;
    private PasswordEncoder passwordEncoder;
    private ApplicationEventPublisher events;
    private LoginUseCase useCase;

    @BeforeEach
    void setUp() {
        rateLimiter = mock(LoginRateLimiter.class);
        authStore = mock(UserAuthStore.class);
        rules = mock(CasbinRuleStore.class);
        sessionStore = mock(UserSessionStore.class);
        passwordEncoder = mock(PasswordEncoder.class);
        events = mock(ApplicationEventPublisher.class);
        var props = new SecurityProperties(
                5, 50, Duration.ofMinutes(15), 20, Duration.ofHours(8), Duration.ofDays(30), Duration.ofMinutes(5));
        useCase = new LoginUseCase(
                rateLimiter,
                authStore,
                rules,
                sessionStore,
                passwordEncoder,
                props,
                events,
                UUID::randomUUID,
                Clock.fixed(NOW, ZoneOffset.UTC));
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

    /** TC-503-U1: hết lượt của một địa chỉ chỉ chặn địa chỉ đó, kể cả khi mật khẩu đúng; tài khoản không bị khoá. */
    @Test
    void blockedAddressIsRefusedWithoutLockingTheAccount() {
        when(authStore.findByPhoneForUpdate("+84901234568")).thenReturn(Optional.of(activeUser(4, null)));
        when(passwordEncoder.matches("good", "hash")).thenReturn(true);
        when(rateLimiter.isBlocked(SOURCE)).thenReturn(true);

        assertThatThrownBy(() -> useCase.handle(command("0901234568", "good")))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verify(passwordEncoder, times(1)).matches(any(), any());
        verify(rateLimiter, never()).recordFailure(any());
        verify(authStore, never()).recordFailedLogin(any(), anyInt(), any(), any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    /** TC-503-U1: hết lượt chung của tài khoản thì khoá 15 phút, ghi nhật ký và báo quản trị (Đ-72). */
    @Test
    void exhaustedAccountIsLockedFor15MinutesAndAnnounced() {
        when(authStore.findByPhoneForUpdate("+84901234568")).thenReturn(Optional.of(activeUser(49, null)));
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);
        when(rateLimiter.recordFailure(SOURCE)).thenReturn(true);
        var until = NOW.plus(Duration.ofMinutes(15));

        assertThatThrownBy(() -> useCase.handle(command("0901234568", "bad")))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verify(authStore).recordFailedLogin(USER_ID, 50, until, NOW);
        var published = ArgumentCaptor.forClass(Object.class);
        verify(events, times(2)).publishEvent(published.capture());
        assertThat(published.getAllValues())
                .anySatisfy(e -> assertThat(e).isInstanceOfSatisfying(AccountLocked.class, locked -> {
                    assertThat(locked.userId()).isEqualTo(USER_ID);
                    assertThat(locked.lockedUntil()).isEqualTo(until);
                }))
                .anySatisfy(e -> assertThat(e)
                        .isInstanceOfSatisfying(
                                AuditRecord.class,
                                audit -> assertThat(audit.action()).isEqualTo("ACCOUNT_LOCKED")));
    }

    @Test
    void lockedAccountIsRejectedEvenWithCorrectPassword() {
        when(authStore.findByPhoneForUpdate("+84901234568"))
                .thenReturn(Optional.of(activeUser(5, NOW.plus(Duration.ofMinutes(10)))));

        assertThatThrownBy(() -> useCase.handle(command("0901234568", "good")))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verify(passwordEncoder, times(1)).matches(any(), any());
    }

    static Stream<Arguments> refusedLogins() {
        var locked = NOW.plus(Duration.ofMinutes(10));
        return Stream.of(
                arguments("sai định dạng số", "12", null, "x"),
                arguments("không có tài khoản", "0901234567", null, "x"),
                arguments("ngừng hoạt động", "0901234568", user("INACTIVE", 0, null), "good"),
                arguments("đang khoá", "0901234568", user("ACTIVE", 5, locked), "good"),
                arguments("sai mật khẩu", "0901234568", user("ACTIVE", 0, null), "bad"),
                arguments("không có mật khẩu", "0901234567", null, null),
                arguments("tài khoản có thật, không có mật khẩu", "0901234568", user("ACTIVE", 0, null), null));
    }

    /** Thời gian trả lời không được cho biết số điện thoại nào có tài khoản (ENG-502). */
    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedLogins")
    void tc502u1_everyRefusedLoginRunsExactlyOneHash(
            String name, String phone, UserAuthStore.AuthUserRow user, String password) {
        when(authStore.findByPhoneForUpdate("+84901234568")).thenReturn(Optional.ofNullable(user));
        when(passwordEncoder.matches("good", "hash")).thenReturn(true);

        assertThatThrownBy(() -> useCase.handle(command(phone, password)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verify(passwordEncoder, times(1)).matches(any(), any());
        verify(authStore, never()).recordSuccessfulLogin(any(), any());
        // Chỉ sai mật khẩu của tài khoản dùng được mới tăng bộ đếm
        var counted = user != null && user.isActive() && user.lockedUntil() == null;
        verify(authStore, times(counted ? 1 : 0)).recordFailedLogin(any(), anyInt(), any(), any());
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
        verify(rateLimiter).recordSuccess(SOURCE);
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

    private static UserAuthStore.AuthUserRow user(String status, int failedCount, Instant lockedUntil) {
        return new UserAuthStore.AuthUserRow(
                USER_ID, COMPANY_ID, "+84901234568", "Tài xế A", "hash", false, status, failedCount, lockedUntil, 0);
    }

    private static UserAuthStore.AuthUserRow activeUser(int failedCount, Instant lockedUntil) {
        return new UserAuthStore.AuthUserRow(
                USER_ID, COMPANY_ID, "+84901234568", "Tài xế A", "hash", false, "ACTIVE", failedCount, lockedUntil, 0);
    }
}
