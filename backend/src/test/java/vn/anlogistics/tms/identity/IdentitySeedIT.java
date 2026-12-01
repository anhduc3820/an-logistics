package vn.anlogistics.tms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.yaml.snakeyaml.Yaml;
import vn.anlogistics.tms.IntegrationTestBase;

/**
 * Dữ liệu khởi tạo phân quyền (tab 7, Đ-11, Đ-13, Đ-23): 32 mã quyền, 5 vai trò hệ thống và các dòng {@code p}. Hai
 * kiểu {@code R__} (tab 3 § Migration): danh mục quyền ghi đè, vai trò mặc định chỉ thêm khi chưa có.
 */
class IdentitySeedIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc; // tms_app

    @Test
    void all32PermissionsSeeded() {
        assertThat(count("select count(*) from identity.permissions")).isEqualTo(32);
    }

    @Test
    void fiveSystemRolesPerCompany() {
        var roles = jdbc.sql("select code from identity.roles where company_id = :company and is_system")
                .param("company", companyId())
                .query(String.class)
                .list();
        assertThat(roles).containsExactlyInAnyOrder("ADMIN", "DISPATCHER", "ACCOUNTANT", "DIRECTOR", "DRIVER");
    }

    @Test
    void defaultGrantCountsFollowTab7() {
        var counts = jdbc
                .sql("select v0, count(*) from identity.casbin_rule where ptype = 'p' and v1 = :company group by v0")
                .param("company", companyId().toString())
                .query((rs, row) -> Map.entry(rs.getString(1), rs.getLong(2)))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(counts)
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of("ADMIN", 18L, "DISPATCHER", 16L, "ACCOUNTANT", 16L, "DIRECTOR", 13L, "DRIVER", 1L));
    }

    /** Dữ liệu thật trong DB khớp bảng tab 7 chép tay ở permission-matrix.yaml (PermissionMatrixTest đọc file SQL). */
    @Test
    void databaseSeedMatchesMatrix() throws IOException {
        Map<String, List<String>> matrix;
        try (var in = new ClassPathResource("authz/permission-matrix.yaml").getInputStream()) {
            matrix = new Yaml().load(in);
        }
        var expected = matrix.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream().map(role -> role + " " + entry.getKey()))
                .toList();
        var actual = jdbc.sql("select v0 || ' ' || v2 from identity.casbin_rule where ptype = 'p' and v1 = :company")
                .param("company", companyId().toString())
                .query(String.class)
                .list();
        assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void rerunningSeedDoesNotDuplicate() throws Exception {
        var before = snapshot();
        rerunSeeds();
        rerunSeeds();
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void rerunningSeedDoesNotRestoreRemovedPermission() throws Exception {
        var company = companyId().toString();
        assertThat(jdbc.sql("""
                        delete from identity.casbin_rule
                        where ptype = 'p' and v0 = 'ADMIN' and v1 = :company and v2 = 'order.write'""").param("company", company).update()).isEqualTo(1);
        try {
            rerunSeeds();
            assertThat(jdbc.sql("""
                            select count(*) from identity.casbin_rule
                            where ptype = 'p' and v0 = 'ADMIN' and v1 = :company and v2 = 'order.write'""").param("company", company).query(Long.class).single())
                    .isZero();
        } finally {
            jdbc.sql(
                            "insert into identity.casbin_rule (ptype, v0, v1, v2) values ('p', 'ADMIN', :company, 'order.write')")
                    .param("company", company)
                    .update();
        }
    }

    @Test
    void rerunningSeedRestoresSystemOwnedPermissionText() throws Exception {
        jdbc.sql("update identity.permissions set description = 'changed' where code = 'user.manage'")
                .update();
        rerunSeeds();
        assertThat(jdbc.sql("select description from identity.permissions where code = 'user.manage'")
                        .query(String.class)
                        .single())
                .isEqualTo("Tài khoản, vai trò, phiên");
    }

    @Test
    void duplicateRuleIsRejectedEvenWithNullColumns() {
        assertThatThrownBy(() ->
                        jdbc.sql("""
                        insert into identity.casbin_rule (ptype, v0, v1, v2)
                        values ('p', 'DRIVER', :company, 'driver.self')""").param("company", companyId().toString()).update())
                .rootCause()
                .hasMessageContaining("duplicate key");
    }

    @Test
    void seedBumpedThePolicyVersion() {
        assertThat(count("select version from identity.authz_policy_version where id = 1"))
                .isPositive();
    }

    @Test
    void noRolePermissionTables() {
        assertThat(count("""
                        select count(*) from (values (to_regclass('identity.role_permissions')),
                                                     (to_regclass('identity.user_roles'))) as t (name)
                        where name is not null""")).isZero();
    }

    @Test
    void appRoleMayDeleteCasbinRulesButNotUsers() {
        assertThat(privilege("identity.casbin_rule")).isTrue();
        assertThat(privilege("identity.users")).isFalse();
    }

    private boolean privilege(String table) {
        return jdbc.sql("select has_table_privilege('tms_app', :table, 'DELETE')")
                .param("table", table)
                .query(Boolean.class)
                .single();
    }

    private long count(String sql) {
        return jdbc.sql(sql).query(Long.class).single();
    }

    private UUID companyId() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private List<Long> snapshot() {
        return List.of(
                count("select count(*) from identity.permissions"),
                count("select count(*) from identity.roles"),
                count("select count(*) from identity.casbin_rule"),
                count("select version from identity.authz_policy_version where id = 1"));
    }

    /** Chạy lại hai file R__ như Flyway làm khi nội dung đổi: bằng tms_owner. */
    private void rerunSeeds() throws SQLException, IOException {
        try (var connection = DriverManager.getConnection(POSTGIS.getJdbcUrl(), "tms_owner", "owner");
                var statement = connection.createStatement()) {
            for (var file : List.of("R__identity_permissions.sql", "R__zz_identity_default_roles.sql")) {
                statement.execute(
                        new ClassPathResource("db/migration/" + file).getContentAsString(StandardCharsets.UTF_8));
            }
        }
    }
}
