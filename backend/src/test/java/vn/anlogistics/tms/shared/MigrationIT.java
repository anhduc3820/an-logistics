package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** Migration nền chạy trên DB trống; ứng dụng chạy bằng tms_app (tab 3 § Quyền cơ sở dữ liệu, § Migration). */
class MigrationIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc; // kết nối của ứng dụng = tms_app

    @Test
    void allFourteenSchemasExist() {
        var schemas = jdbc.sql("select schema_name from information_schema.schemata")
                .query(String.class)
                .set();
        assertThat(schemas)
                .contains(
                        "shared",
                        "settings",
                        "identity",
                        "audit",
                        "notification",
                        "masterdata",
                        "fleet",
                        "ordering",
                        "dispatch",
                        "execution",
                        "tracking",
                        "documents",
                        "settlement",
                        "reporting");
    }

    @Test
    void applicationRunsAsTmsApp() {
        assertThat(jdbc.sql("select current_user").query(String.class).single()).isEqualTo("tms_app");
    }

    @Test
    void appRoleCannotCreateTables() {
        // Spring bọc lỗi PostgreSQL (BadSqlGrammarException); thông điệp của PostgreSQL nằm ở nguyên nhân gốc
        assertThatThrownBy(() -> jdbc.sql("create table shared.probe (id int)").update())
                .rootCause()
                .hasMessageContaining("permission denied");
    }

    @Test
    void seedCompanyAndBranchExist() {
        assertThat(jdbc.sql("select count(*) from shared.companies")
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        assertThat(jdbc.sql("select count(*) from shared.branches")
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        assertThat(jdbc.sql("""
                        select b.code from shared.branches b
                        join shared.companies c on c.id = b.company_id where c.code = 'ANL'""").query(String.class).single()).isEqualTo("HCM");
    }

    @Test
    void readonlyRoleCanReadReportingOnly() {
        assertThat(jdbc.sql("select has_schema_privilege('tms_readonly', 'reporting', 'USAGE')")
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void appRoleCanUpdateButNotDeleteBusinessTables() {
        assertThat(jdbc.sql("update shared.branches set name = name").update()).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.sql("delete from shared.branches").update())
                .rootCause()
                .hasMessageContaining("permission denied");
    }

    @Test
    void readonlyRoleHasNoAccessToOperationalSchemas() {
        var privileges = jdbc.sql("select has_schema_privilege('tms_readonly', 'shared', 'USAGE')")
                .query(Boolean.class)
                .single();
        assertThat(privileges).isFalse();
    }
}
