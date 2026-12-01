package vn.anlogistics.tms.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.shared.security.Permission;

/** Enum {@link Permission} khớp đúng bảng {@code identity.permissions} (báo cáo công nghệ § 3.4). */
class PermissionEnumMatchesTableIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Test
    void enumCodesEqualPermissionTable() {
        var table = jdbc.sql("select code from identity.permissions")
                .query(String.class)
                .list();
        assertThat(Arrays.stream(Permission.values()).map(Permission::code)).containsExactlyInAnyOrderElementsOf(table);
    }
}
