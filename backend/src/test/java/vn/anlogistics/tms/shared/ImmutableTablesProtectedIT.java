package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** P17-T01a: việc dọn không bao giờ động tới bảng bất biến (tab 3 § Quyền cơ sở dữ liệu, CLAUDE.md § DB). */
class ImmutableTablesProtectedIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Test
    void P17_neverTouchesDriverEventsAuditLogStatementVersions() {
        for (String table :
                new String[] {"execution.driver_events", "audit.audit_log", "settlement.statement_versions"}) {
            for (String privilege : new String[] {"DELETE", "UPDATE", "TRUNCATE"}) {
                assertThat(jdbc.sql("select has_table_privilege('tms_app', :t, :p)")
                                .param("t", table)
                                .param("p", privilege)
                                .query(Boolean.class)
                                .single())
                        .as("%s on %s", privilege, table)
                        .isFalse();
            }
        }
    }
}
