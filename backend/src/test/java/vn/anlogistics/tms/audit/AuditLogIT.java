package vn.anlogistics.tms.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.RequestIds;

/**
 * BR-30: mọi thay đổi ghi nhật ký trong cùng giao dịch (ai, khi nào, đối tượng, trước và sau, lý do); nhật ký không
 * sửa, không xoá được, kể cả chủ sở hữu bảng (tab 2 BR-30, tab 3 § Nhật ký thao tác, § Quyền cơ sở dữ liệu).
 */
class AuditLogIT extends IntegrationTestBase {

    record TestPrincipal(Actor actor) implements ActorPrincipal {}

    /** Giá trị không chuyển được sang JSON: ép bước ghi nhật ký lỗi. */
    record Exploding(String value) {
        @Override
        public String value() {
            throw new IllegalStateException("cannot serialize");
        }
    }

    @Autowired
    JdbcClient jdbc; // tms_app

    @Autowired
    TransactionTemplate tx;

    @Autowired
    ApplicationEventPublisher events;

    UUID companyId;
    UUID branchId;
    String originalName;

    @BeforeEach
    void loadSeedBranch() {
        var row = jdbc.sql("select id, company_id, name from shared.branches where code = 'HCM'")
                .query((rs, n) ->
                        new Object[] {rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3)})
                .single();
        branchId = (UUID) row[0];
        companyId = (UUID) row[1];
        originalName = (String) row[2];
    }

    @AfterEach
    void restore() {
        SecurityContextHolder.clearContext();
        MDC.remove(RequestIds.MDC_KEY);
        jdbc.sql("update shared.branches set name = :name where id = :id")
                .param("name", originalName)
                .param("id", branchId)
                .update();
    }

    /** Use case kiểm thử: đổi tên chi nhánh và phát {@link AuditRecord} trong cùng giao dịch. */
    private void renameBranch(String newName, Object before) {
        tx.executeWithoutResult(status -> {
            jdbc.sql("update shared.branches set name = :name where id = :id")
                    .param("name", newName)
                    .param("id", branchId)
                    .update();
            events.publishEvent(new AuditRecord(
                    companyId,
                    "BRANCH_RENAMED",
                    "Branch",
                    branchId,
                    before,
                    Map.of("name", newName),
                    null,
                    "đổi tên thử"));
        });
    }

    private String branchName() {
        return jdbc.sql("select name from shared.branches where id = :id")
                .param("id", branchId)
                .query(String.class)
                .single();
    }

    @Test
    void BR30_recordsBeforeAndAfter() {
        var user = UUID.randomUUID();
        var requestId = UUID.randomUUID().toString();
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        new TestPrincipal(new Actor(user, companyId, Set.of("DISPATCHER"))), null, List.of()));
        MDC.put(RequestIds.MDC_KEY, requestId);

        renameBranch("Trụ sở mới", Map.of("name", originalName));

        var row = jdbc.sql("""
                        select company_id, actor_user_id, array_to_string(actor_roles, ',') as roles, action,
                               entity_type, entity_id, before->>'name' as before_name, after->>'name' as after_name,
                               reason_text, occurred_at
                        from audit.audit_log where request_id = :requestId""").param("requestId", requestId).query().singleRow();
        assertThat(row.get("company_id")).isEqualTo(companyId);
        assertThat(row.get("actor_user_id")).isEqualTo(user);
        assertThat(row.get("roles")).isEqualTo("DISPATCHER");
        assertThat(row.get("action")).isEqualTo("BRANCH_RENAMED");
        assertThat(row.get("entity_type")).isEqualTo("Branch");
        assertThat(row.get("entity_id")).isEqualTo(branchId);
        assertThat(row.get("before_name")).isEqualTo(originalName);
        assertThat(row.get("after_name")).isEqualTo("Trụ sở mới");
        assertThat(row.get("reason_text")).isEqualTo("đổi tên thử");
        assertThat(row.get("occurred_at")).isNotNull();
        assertThat(branchName()).isEqualTo("Trụ sở mới");
    }

    @Test
    void BR30_auditWriteFailureRollsBackChange() {
        long before = countForBranch();

        assertThatThrownBy(() -> renameBranch("Không được lưu", new Exploding("x")))
                .isInstanceOf(RuntimeException.class);

        assertThat(branchName()).isEqualTo(originalName);
        assertThat(countForBranch()).isEqualTo(before);
    }

    @Test
    void BR30_systemActorRecordedAsSystemRole() {
        var entityId = UUID.randomUUID();
        tx.executeWithoutResult(status -> events.publishEvent(new AuditRecord(
                companyId, "TEST_SYSTEM_JOB", "Branch", entityId, null, Map.of("ran", true), "SYSTEM_JOB", null)));

        var row = jdbc.sql("""
                        select actor_user_id, array_to_string(actor_roles, ',') as roles
                        from audit.audit_log where entity_id = :id""").param("id", entityId).query().singleRow();
        assertThat(row.get("actor_user_id")).isNull();
        assertThat(row.get("roles")).isEqualTo(Actor.SYSTEM_ROLE);
    }

    @Test
    void BR30_auditRecordOutsideTransactionRejected() {
        // nhật ký chỉ ghi trong giao dịch của thay đổi; phát ngoài giao dịch là lỗi lập trình
        assertThatThrownBy(() -> events.publishEvent(
                        new AuditRecord(companyId, "TEST_NO_TX", "Branch", UUID.randomUUID(), null, null, null, null)))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void BR30_updateAuditLogRejectedByDatabase() {
        insertRowAsOwner();
        assertThatThrownBy(() -> jdbc.sql("update audit.audit_log set action = 'CHANGED'")
                        .update())
                .rootCause()
                .hasMessageContaining("permission denied");
    }

    @Test
    void BR30_deleteAuditLogRejectedByDatabase() throws Exception {
        insertRowAsOwner();
        assertThatThrownBy(() -> jdbc.sql("delete from audit.audit_log").update())
                .rootCause()
                .hasMessageContaining("permission denied");
        // kể cả chủ sở hữu bảng: trigger chặn
        try (var owner = DriverManager.getConnection(POSTGIS.getJdbcUrl(), "tms_owner", "owner");
                var statement = owner.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate("delete from audit.audit_log"))
                    .hasMessageContaining("audit_log is append-only");
            assertThatThrownBy(() -> statement.executeUpdate("update audit.audit_log set action = 'CHANGED'"))
                    .hasMessageContaining("audit_log is append-only");
        }
    }

    private void insertRowAsOwner() {
        tx.executeWithoutResult(status -> events.publishEvent(
                new AuditRecord(companyId, "TEST_IMMUTABLE", "Branch", UUID.randomUUID(), null, null, null, null)));
    }

    private long countForBranch() {
        return jdbc.sql("select count(*) from audit.audit_log where entity_id = :id")
                .param("id", branchId)
                .query(Long.class)
                .single();
    }
}
