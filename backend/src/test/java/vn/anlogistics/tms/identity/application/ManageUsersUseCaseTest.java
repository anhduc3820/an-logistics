package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.domain.PasswordPolicy;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.events.identity.UserDisabled;
import vn.anlogistics.tms.shared.security.Permission;

class ManageUsersUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID ADMIN_ID = UUID.fromString("00000000-0000-7000-8000-000000000010");
    private static final UUID TARGET_ID = UUID.fromString("00000000-0000-7000-8000-000000000020");

    private PolicyWrite write;
    private UserAdminStore store;
    private UserAuthStore authStore;
    private RoleDirectory directory;
    private CasbinRuleStore rules;
    private PolicyChangePublisher publisher;
    private UserSessionStore sessionStore;
    private PasswordEncoder encoder;
    private ApplicationEventPublisher events;
    private Clock clock;

    @BeforeEach
    void setUp() {
        write = mock(PolicyWrite.class);
        store = mock(UserAdminStore.class);
        authStore = mock(UserAuthStore.class);
        directory = mock(RoleDirectory.class);
        rules = mock(CasbinRuleStore.class);
        publisher = mock(PolicyChangePublisher.class);
        sessionStore = mock(UserSessionStore.class);
        encoder = mock(PasswordEncoder.class);
        events = mock(ApplicationEventPublisher.class);
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        when(write.caller()).thenReturn(new PolicyWrite.Caller(ADMIN_ID, COMPANY_ID));
    }

    @Test
    void createUserRejectsDuplicatePhone() {
        when(store.phoneExists("+84901234567", null)).thenReturn(true);
        var useCase = new CreateUserUseCase(
                write,
                store,
                directory,
                rules,
                publisher,
                PasswordPolicy.defaultPolicy(),
                encoder,
                () -> TARGET_ID,
                events,
                clock);

        assertThatThrownBy(() -> useCase.handle(
                        new CreateUserUseCase.Command("0901234567", "Nguyễn A", "AnLog!2026#Safe", Set.of(), Set.of())))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.DUPLICATE);
    }

    @Test
    void updateUserBlocksDisablingLastUserManager() {
        when(store.findById(COMPANY_ID, TARGET_ID))
                .thenReturn(Optional.of(new UserAdminStore.UserRecord(
                        TARGET_ID, COMPANY_ID, "+84901234567", "Admin", "ACTIVE", false, null, NOW, 1)));
        when(store.phoneExists("+84901234567", TARGET_ID)).thenReturn(false);
        when(rules.rolesOfUser(COMPANY_ID, TARGET_ID)).thenReturn(Set.of("ADMIN"));
        when(store.countActiveUsersWithPermission(COMPANY_ID, Permission.USER_MANAGE.code(), TARGET_ID, null))
                .thenReturn(0L);

        var useCase = new UpdateUserUseCase(
                write, store, directory, rules, publisher, sessionStore, events, clock, UUID::randomUUID);

        assertThatThrownBy(() -> useCase.handle(
                        new UpdateUserUseCase.Command(TARGET_ID, "0901234567", "Admin", "DISABLED", null, null, 1)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.LAST_USER_MANAGER);
    }

    @Test
    void updateUserDisablingNonLastUserRevokesAllSessionsAndAudits() {
        when(store.findById(COMPANY_ID, TARGET_ID))
                .thenReturn(Optional.of(new UserAdminStore.UserRecord(
                        TARGET_ID, COMPANY_ID, "+84901234567", "NV", "ACTIVE", false, null, NOW, 1)));
        when(store.phoneExists("+84901234567", TARGET_ID)).thenReturn(false);
        when(rules.rolesOfUser(COMPANY_ID, TARGET_ID)).thenReturn(Set.of("DRIVER"));
        when(store.countActiveUsersWithPermission(COMPANY_ID, Permission.USER_MANAGE.code(), TARGET_ID, null))
                .thenReturn(1L);
        when(store.update(COMPANY_ID, TARGET_ID, "+84901234567", "NV", "DISABLED", 1, NOW, ADMIN_ID))
                .thenReturn(1);
        when(store.branchesOfUser(COMPANY_ID, TARGET_ID)).thenReturn(Set.of());

        var useCase = new UpdateUserUseCase(
                write, store, directory, rules, publisher, sessionStore, events, clock, UUID::randomUUID);
        var updated =
                useCase.handle(new UpdateUserUseCase.Command(TARGET_ID, "0901234567", "NV", "DISABLED", null, null, 1));

        assertThat(updated.status()).isEqualTo("DISABLED");
        verify(sessionStore).revokeAllForUser(COMPANY_ID, TARGET_ID, ADMIN_ID);
        verify(events).publishEvent(any(AuditRecord.class));
        verify(events).publishEvent(any(UserDisabled.class));
    }

    /** TC-304-U1: lưu lại người dùng đã khoá từ trước thì không báo điều phối lần nữa. */
    @Test
    void BR08_savingAnAlreadyDisabledUserPublishesNoUserDisabled() {
        when(store.findById(COMPANY_ID, TARGET_ID))
                .thenReturn(Optional.of(new UserAdminStore.UserRecord(
                        TARGET_ID, COMPANY_ID, "+84901234567", "NV", "DISABLED", false, null, NOW, 1)));
        when(rules.rolesOfUser(COMPANY_ID, TARGET_ID)).thenReturn(Set.of("DRIVER"));
        when(store.update(COMPANY_ID, TARGET_ID, "+84901234567", "NV", "DISABLED", 1, NOW, ADMIN_ID))
                .thenReturn(1);
        when(store.branchesOfUser(COMPANY_ID, TARGET_ID)).thenReturn(Set.of());

        new UpdateUserUseCase(write, store, directory, rules, publisher, sessionStore, events, clock, UUID::randomUUID)
                .handle(new UpdateUserUseCase.Command(TARGET_ID, "0901234567", "NV", "DISABLED", null, null, 1));

        verify(events, never()).publishEvent(any(UserDisabled.class));
    }

    @Test
    void resetPasswordSetsMustChangeAndRevokesSessions() {
        when(authStore.findById(COMPANY_ID, TARGET_ID))
                .thenReturn(Optional.of(new UserAuthStore.AuthUserRow(
                        TARGET_ID, COMPANY_ID, "+84901234567", "NV", "old", false, "ACTIVE", 0, null, 0)));
        when(encoder.encode("AnLog!2026#Reset")).thenReturn("new-hash");

        var useCase = new ResetUserPasswordUseCase(
                write, authStore, sessionStore, PasswordPolicy.defaultPolicy(), encoder, events, clock);
        useCase.handle(new ResetUserPasswordUseCase.Command(TARGET_ID, "AnLog!2026#Reset"));

        verify(authStore).updatePassword(COMPANY_ID, TARGET_ID, "new-hash", true, NOW, ADMIN_ID);
        verify(sessionStore).revokeAllForUser(COMPANY_ID, TARGET_ID, ADMIN_ID);
        verify(events).publishEvent(any(AuditRecord.class));
    }
}
