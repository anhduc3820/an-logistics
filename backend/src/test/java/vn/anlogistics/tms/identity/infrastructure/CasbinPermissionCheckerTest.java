package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.security.Permission;

/** Quyền theo vai trò trong đúng công ty (tab 7 § Quyền, miền = company_id); {@code SYSTEM} không có quyền (Đ-25). */
class CasbinPermissionCheckerTest {

    static final UUID COMPANY = UUID.randomUUID();
    static final UUID DISPATCHER = UUID.randomUUID();

    static final CasbinPermissionChecker CHECKER = checker();

    private static CasbinPermissionChecker checker() {
        var adapter = new CasbinPolicyAdapter();
        var enforcer = CasbinConfig.newEnforcer(adapter);
        var reloader = new PolicyReloader(
                new PolicySource() {
                    @Override
                    public long currentVersion() {
                        return 1;
                    }

                    @Override
                    public List<PolicyRow> fetch() {
                        return List.of(
                                new PolicyRow("p", List.of("DISPATCHER", COMPANY.toString(), "trip.dispatch")),
                                new PolicyRow("g", List.of(DISPATCHER.toString(), "DISPATCHER", COMPANY.toString())));
                    }
                },
                adapter,
                enforcer);
        reloader.reload();
        return new CasbinPermissionChecker(enforcer, reloader);
    }

    private static Actor actor(UUID user, UUID company) {
        return new Actor(user, company, Set.of("DISPATCHER"));
    }

    @Test
    void allowsPermissionOfOwnRoleInOwnCompany() {
        assertThat(CHECKER.isAllowed(actor(DISPATCHER, COMPANY), Permission.TRIP_DISPATCH))
                .isTrue();
    }

    @Test
    void deniesSameUserInAnotherCompany() {
        assertThat(CHECKER.isAllowed(actor(DISPATCHER, UUID.randomUUID()), Permission.TRIP_DISPATCH))
                .isFalse();
    }

    @Test
    void deniesPermissionTheRoleDoesNotHave() {
        assertThat(CHECKER.isAllowed(actor(DISPATCHER, COMPANY), Permission.PERIOD_CLOSE))
                .isFalse();
    }

    @Test
    void deniesUserWithoutRoleEvenIfSessionClaimsOne() {
        assertThat(CHECKER.isAllowed(actor(UUID.randomUUID(), COMPANY), Permission.TRIP_DISPATCH))
                .isFalse();
    }

    @Test
    void deniesSystemActor() {
        assertThat(CHECKER.isAllowed(Actor.system(), Permission.TRIP_DISPATCH)).isFalse();
    }
}
