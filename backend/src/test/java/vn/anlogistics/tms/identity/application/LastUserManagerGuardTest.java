package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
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
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;

class LastUserManagerGuardTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID ADMIN_ID = UUID.fromString("00000000-0000-7000-8000-000000000010");
    private static final UUID ROLE_ID = UUID.fromString("00000000-0000-7000-8000-000000000030");

    private PolicyWrite write;
    private RoleDirectory directory;
    private CasbinRuleStore rules;
    private UserAdminStore userAdminStore;
    private PolicyChangePublisher publisher;
    private Clock clock;

    @BeforeEach
    void setUp() {
        write = mock(PolicyWrite.class);
        directory = mock(RoleDirectory.class);
        rules = mock(CasbinRuleStore.class);
        userAdminStore = mock(UserAdminStore.class);
        publisher = mock(PolicyChangePublisher.class);
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        when(write.caller()).thenReturn(new PolicyWrite.Caller(ADMIN_ID, COMPANY_ID));
    }

    @Test
    void blocksRemovingUserManageFromLastActiveRole() {
        when(directory.lockRole(COMPANY_ID, ROLE_ID)).thenReturn(Optional.of(new RoleDirectory.Locked("ADMIN", 0)));
        when(directory.knownPermissions(Set.of("order.read"))).thenReturn(Set.of("order.read"));
        when(rules.permissionsOfRole(COMPANY_ID, "ADMIN")).thenReturn(Set.of("user.manage", "order.read"));
        when(userAdminStore.countActiveUsersWithPermission(COMPANY_ID, Permission.USER_MANAGE.code(), null, null))
                .thenReturn(1L);
        when(userAdminStore.countActiveUsersWithPermission(COMPANY_ID, Permission.USER_MANAGE.code(), null, "ADMIN"))
                .thenReturn(0L);

        var useCase = new ChangeRolePermissionsUseCase(write, directory, rules, userAdminStore, publisher, clock);

        assertThatThrownBy(() ->
                        useCase.handle(new ChangeRolePermissionsUseCase.Command(ROLE_ID, Set.of("order.read"), 0)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.LAST_USER_MANAGER);
    }

    @Test
    void blocksUnassigningLastUserManagerRoleFromUser() {
        when(directory.lockUser(COMPANY_ID, ADMIN_ID)).thenReturn(Optional.of(new RoleDirectory.Locked("", 0)));
        when(directory.activeRoleCodes(COMPANY_ID, Set.of("DRIVER"))).thenReturn(Set.of("DRIVER"));
        when(rules.rolesOfUser(COMPANY_ID, ADMIN_ID)).thenReturn(Set.of("ADMIN"));
        when(rules.permissionsOfRole(COMPANY_ID, "ADMIN")).thenReturn(Set.of("user.manage"));
        when(rules.permissionsOfRole(COMPANY_ID, "DRIVER")).thenReturn(Set.of("driver.self"));
        when(userAdminStore.countActiveUsersWithPermission(COMPANY_ID, Permission.USER_MANAGE.code(), ADMIN_ID, null))
                .thenReturn(0L);

        var useCase = new AssignUserRolesUseCase(write, directory, rules, userAdminStore, publisher, clock);

        assertThatThrownBy(() -> useCase.handle(new AssignUserRolesUseCase.Command(ADMIN_ID, Set.of("DRIVER"), 0)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.LAST_USER_MANAGER);
    }

    @Test
    void blocksArchivingSystemRole() {
        when(directory.findRole(COMPANY_ID, ROLE_ID))
                .thenReturn(Optional.of(new RoleDirectory.RoleRow(ROLE_ID, "ADMIN", "Quản trị", true, null, 0)));

        var useCase = new ArchiveRoleUseCase(
                write, directory, rules, userAdminStore, mock(ApplicationEventPublisher.class), clock);

        assertThatThrownBy(() -> useCase.handle(ROLE_ID, 0))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }
}
