package vn.anlogistics.tms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.application.AssignUserRolesUseCase;
import vn.anlogistics.tms.identity.application.ChangeRolePermissionsUseCase;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;

/**
 * Đường ghi chính sách (ADR-21, ADR-25, Đ-23): một giao dịch gồm {@code casbin_rule}, {@code authz_policy_version} và
 * nhật ký (BR-30); bộ nhớ chỉ đổi sau commit; rollback không để lại gì.
 */
@Import(PolicyWriteIT.FailingAudit.class)
class PolicyWriteIT extends IntegrationTestBase {

    /** Giả ghi nhật ký lỗi: nơi nhận đồng bộ thứ hai của AuditRecord ném lỗi khi bật cờ. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FailingAudit {
        static final AtomicBoolean FAIL = new AtomicBoolean();

        @Bean
        Listener failingAuditListener() {
            return new Listener();
        }

        static class Listener {
            @EventListener
            public void on(AuditRecord record) {
                if (FAIL.get()) {
                    throw new IllegalStateException("audit store unavailable");
                }
            }
        }
    }

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    PermissionChecker checker;

    @Autowired
    ChangeRolePermissionsUseCase changeRole;

    @Autowired
    AssignUserRolesUseCase assignRoles;

    UUID company;
    UUID admin;
    UUID driver;
    UUID driverRole;

    @BeforeEach
    void prepare() {
        company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        admin = TestAccounts.create(jdbc, reloader, company, "ADMIN");
        driver = TestAccounts.create(jdbc, reloader, company, "DRIVER");
        driverRole = jdbc.sql("select id from identity.roles where company_id = :c and code = 'DRIVER'")
                .param("c", company)
                .query(UUID.class)
                .single();
        TestAccounts.login(admin, company, "ADMIN");
    }

    /** Trả vai trò DRIVER về mặc định: các IT dùng chung một cơ sở dữ liệu. */
    @AfterEach
    void restore() {
        FailingAudit.FAIL.set(false);
        TestAccounts.login(admin, company, "ADMIN");
        setDriverPermissions(Set.of("driver.self"));
        SecurityContextHolder.clearContext();
    }

    private long roleVersion() {
        return jdbc.sql("select version from identity.roles where id = :id")
                .param("id", driverRole)
                .query(Long.class)
                .single();
    }

    private long userVersion(UUID user) {
        return jdbc.sql("select version from identity.users where id = :id")
                .param("id", user)
                .query(Long.class)
                .single();
    }

    private long policyVersion() {
        return jdbc.sql("select version from identity.authz_policy_version where id = 1")
                .query(Long.class)
                .single();
    }

    private Set<String> driverPermissions() {
        return jdbc.sql("select v2 from identity.casbin_rule where ptype = 'p' and v0 = 'DRIVER' and v1 = :c")
                .param("c", company.toString())
                .query(String.class)
                .set();
    }

    private long auditRows(UUID entity) {
        return jdbc.sql("select count(*) from audit.audit_log where action = 'AUTHZ_POLICY_CHANGED' and entity_id = :e")
                .param("e", entity)
                .query(Long.class)
                .single();
    }

    private record AuditRow(String actor, String entityType, String before, String after) {}

    private AuditRow lastAudit(UUID entity) {
        return jdbc.sql("""
                        select actor_user_id, entity_type, before::text as b, after::text as a from audit.audit_log
                        where entity_id = :e order by id desc limit 1""")
                .param("e", entity)
                .query((rs, n) -> new AuditRow(
                        rs.getString("actor_user_id"),
                        rs.getString("entity_type"),
                        rs.getString("b"),
                        rs.getString("a")))
                .single();
    }

    /** Vai trò thử, không phải vai trò hệ thống; tms_app không xoá được nên mã ngẫu nhiên. */
    private UUID insertRole(UUID companyId, String code, boolean archived) {
        return jdbc.sql("""
                        insert into identity.roles (company_id, code, name, archived_at)
                        values (:company, :code, 'Vai trò thử', case when :archived then now() end)
                        returning id""")
                .param("company", companyId)
                .param("code", code)
                .param("archived", archived)
                .query(UUID.class)
                .single();
    }

    private static String randomCode() {
        return "TEST_" + UUID.randomUUID().toString().substring(0, 8);
    }

    private void setDriverPermissions(Set<String> codes) {
        changeRole.handle(new ChangeRolePermissionsUseCase.Command(driverRole, codes, roleVersion()));
    }

    private boolean driverCan(Permission permission) {
        return checker.isAllowed(new Actor(driver, company, Set.of("DRIVER")), permission);
    }

    private Set<String> withMapView() {
        return new HashSet<>(Set.of("driver.self", "map.view"));
    }

    private static void assertRejected(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void BR30_policyChangeIsAudited() {
        long version = policyVersion();
        long auditBefore = auditRows(driverRole);

        setDriverPermissions(withMapView());

        assertThat(driverPermissions()).containsExactlyInAnyOrder("driver.self", "map.view");
        assertThat(policyVersion()).isEqualTo(version + 1);
        assertThat(auditRows(driverRole)).isEqualTo(auditBefore + 1);
        var row = lastAudit(driverRole);
        assertThat(row.actor()).isEqualTo(admin.toString());
        assertThat(row.entityType()).isEqualTo("Role");
        assertThat(row.before()).contains("driver.self").doesNotContain("map.view");
        assertThat(row.after()).contains("map.view");
        assertThat(driverCan(Permission.MAP_VIEW)).isTrue(); // có hiệu lực ngay, không cần đăng nhập lại
    }

    @Test
    void BR30_roleAssignmentIsAudited() {
        long auditBefore = auditRows(driver);
        assertThat(driverCan(Permission.TRIP_DISPATCH)).isFalse();

        assignRoles.handle(
                new AssignUserRolesUseCase.Command(driver, Set.of("DRIVER", "DISPATCHER"), userVersion(driver)));

        assertThat(auditRows(driver)).isEqualTo(auditBefore + 1);
        var row = lastAudit(driver);
        assertThat(row.actor()).isEqualTo(admin.toString());
        assertThat(row.entityType()).isEqualTo("User");
        assertThat(row.before()).contains("DRIVER").doesNotContain("DISPATCHER");
        assertThat(row.after()).contains("DRIVER", "DISPATCHER");
        assertThat(driverCan(Permission.TRIP_DISPATCH)).isTrue();

        assignRoles.handle(new AssignUserRolesUseCase.Command(driver, Set.of(), userVersion(driver)));
        assertThat(driverCan(Permission.DRIVER_SELF)).isFalse();
    }

    @Test
    void unchangedPermissionsWriteNothing() {
        long version = policyVersion();
        long roleBefore = roleVersion();
        long auditBefore = auditRows(driverRole);

        setDriverPermissions(Set.of("driver.self"));

        assertThat(policyVersion()).isEqualTo(version);
        assertThat(roleVersion()).isEqualTo(roleBefore);
        assertThat(auditRows(driverRole)).isEqualTo(auditBefore);
    }

    @Test
    void unknownPermissionIsRejectedAndNothingChanges() {
        long version = policyVersion();
        assertRejected(() -> setDriverPermissions(Set.of("driver.self", "no.such")), ErrorCode.VALIDATION_FAILED);
        assertThat(driverPermissions()).containsExactly("driver.self");
        assertThat(policyVersion()).isEqualTo(version);
    }

    @Test
    void unknownRoleIsRejected() {
        assertRejected(
                () -> assignRoles.handle(
                        new AssignUserRolesUseCase.Command(driver, Set.of("NO_SUCH"), userVersion(driver))),
                ErrorCode.VALIDATION_FAILED);
        assertThat(driverCan(Permission.DRIVER_SELF)).isTrue();
    }

    @Test
    void unknownRoleIdIsNotFoundAndOtherCompanyAdminIsForbidden() {
        assertRejected(
                () -> changeRole.handle(new ChangeRolePermissionsUseCase.Command(UUID.randomUUID(), Set.of(), 0)),
                ErrorCode.NOT_FOUND);
        var otherCompanyAdmin = UUID.randomUUID();
        TestAccounts.login(otherCompanyAdmin, UUID.randomUUID(), "ADMIN");
        // người của công ty khác không có quyền user.manage trong công ty đó nên bị chặn trước
        assertThatThrownBy(() -> setDriverPermissions(Set.of())).isInstanceOf(AccessDeniedException.class);
        assertThat(driverPermissions()).containsExactly("driver.self");
    }

    @Test
    void userOfAnotherCompanyIsNotFound() {
        // identity.users không có khoá ngoại sang shared.companies nên chỉ cần một company_id khác
        var outsider = TestAccounts.create(jdbc, reloader, UUID.randomUUID());
        long version = policyVersion();
        assertRejected(
                () -> assignRoles.handle(
                        new AssignUserRolesUseCase.Command(outsider, Set.of("ADMIN"), userVersion(outsider))),
                ErrorCode.NOT_FOUND);
        assertThat(policyVersion()).isEqualTo(version);
    }

    @Test
    void roleOfAnotherCompanyIsNotFoundAndItsCodeIsUnknown() {
        var code = randomCode();
        var foreign = insertRole(UUID.randomUUID(), code, false);
        long version = policyVersion();

        assertRejected(
                () -> changeRole.handle(new ChangeRolePermissionsUseCase.Command(foreign, Set.of("driver.self"), 0)),
                ErrorCode.NOT_FOUND);
        assertRejected(
                () -> assignRoles.handle(new AssignUserRolesUseCase.Command(driver, Set.of(code), userVersion(driver))),
                ErrorCode.VALIDATION_FAILED);
        assertThat(policyVersion()).isEqualTo(version);
    }

    @Test
    void archivedRoleCannotBeChangedOrAssigned() {
        var code = randomCode();
        var archived = insertRole(company, code, true);
        long version = policyVersion();

        assertRejected(
                () -> changeRole.handle(new ChangeRolePermissionsUseCase.Command(archived, Set.of("driver.self"), 0)),
                ErrorCode.NOT_FOUND);
        assertRejected(
                () -> assignRoles.handle(new AssignUserRolesUseCase.Command(driver, Set.of(code), userVersion(driver))),
                ErrorCode.VALIDATION_FAILED);
        assertThat(policyVersion()).isEqualTo(version);
    }

    @Test
    void systemActorIsForbidden() {
        long roleBefore = roleVersion();
        TestAccounts.loginAsSystem();
        assertThatThrownBy(() ->
                        changeRole.handle(new ChangeRolePermissionsUseCase.Command(driverRole, Set.of(), roleBefore)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(driverPermissions()).containsExactly("driver.self");
    }

    @Test
    void staleVersionIsConflict() {
        long stale = roleVersion();
        setDriverPermissions(withMapView());
        assertRejected(
                () -> changeRole.handle(
                        new ChangeRolePermissionsUseCase.Command(driverRole, Set.of("driver.self"), stale)),
                ErrorCode.VERSION_CONFLICT);
        assertThat(driverPermissions()).contains("map.view");
    }

    @Test
    void callerWithoutUserManageIsForbidden() {
        TestAccounts.login(driver, company, "DRIVER");
        assertThatThrownBy(() -> setDriverPermissions(withMapView())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> assignRoles.handle(
                        new AssignUserRolesUseCase.Command(driver, Set.of("ADMIN"), userVersion(driver))))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(driverPermissions()).containsExactly("driver.self");
    }

    @Test
    void rollbackLeavesNoTrace() {
        long version = policyVersion();
        long auditBefore = auditRows(driverRole);

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    setDriverPermissions(withMapView());
                    throw new IllegalStateException("later step failed");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(driverPermissions()).containsExactly("driver.self");
        assertThat(policyVersion()).isEqualTo(version);
        assertThat(auditRows(driverRole)).isEqualTo(auditBefore);
        assertThat(driverCan(Permission.MAP_VIEW)).isFalse();
    }

    @Test
    void BR30_auditFailureRollsBackPolicy() {
        long version = policyVersion();
        FailingAudit.FAIL.set(true);

        assertThatThrownBy(() -> setDriverPermissions(withMapView())).isInstanceOf(IllegalStateException.class);

        assertThat(driverPermissions()).containsExactly("driver.self");
        assertThat(policyVersion()).isEqualTo(version);
        assertThat(driverCan(Permission.MAP_VIEW)).isFalse();
    }
}
