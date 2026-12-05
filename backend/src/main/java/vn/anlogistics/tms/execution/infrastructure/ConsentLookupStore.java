package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bảng tra cứu đồng ý vị trí của phân hệ {@code execution} (Đ-24, BR-28). */
@Repository
public class ConsentLookupStore {

    public record Row(
            UUID companyId,
            UUID userId,
            String policyVersion,
            Instant grantedAt,
            @Nullable Instant withdrawnAt) {

        public boolean isActive() {
            return withdrawnAt == null;
        }
    }

    private final JdbcClient jdbc;
    private final Clock clock;

    public ConsentLookupStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void recordGranted(UUID companyId, UUID userId, String policyVersion, Instant grantedAt) {
        jdbc.sql("""
                        insert into execution.consent_lookup (
                            company_id, user_id, policy_version, granted_at, withdrawn_at, updated_at
                        ) values (:companyId, :userId, :policyVersion, :grantedAt, null, :now)
                        on conflict (company_id, user_id) do update set
                            policy_version = excluded.policy_version,
                            granted_at = excluded.granted_at,
                            withdrawn_at = null,
                            updated_at = excluded.updated_at
                        """)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("policyVersion", policyVersion)
                .param("grantedAt", Timestamp.from(grantedAt))
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    public void recordWithdrawn(UUID companyId, UUID userId, String policyVersion, Instant withdrawnAt) {
        jdbc.sql("""
                        insert into execution.consent_lookup (
                            company_id, user_id, policy_version, granted_at, withdrawn_at, updated_at
                        ) values (:companyId, :userId, :policyVersion, :withdrawnAt, :withdrawnAt, :now)
                        on conflict (company_id, user_id) do update set
                            withdrawn_at = excluded.withdrawn_at,
                            updated_at = excluded.updated_at
                        """)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("policyVersion", policyVersion)
                .param("withdrawnAt", Timestamp.from(withdrawnAt))
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    public Optional<Row> find(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select company_id, user_id, policy_version, granted_at, withdrawn_at
                        from execution.consent_lookup
                        where company_id = :companyId and user_id = :userId
                        """)
                .param("companyId", companyId)
                .param("userId", userId)
                .query((rs, rowNum) -> {
                    var withdrawn = rs.getTimestamp("withdrawn_at");
                    return new Row(
                            rs.getObject("company_id", UUID.class),
                            rs.getObject("user_id", UUID.class),
                            rs.getString("policy_version"),
                            rs.getTimestamp("granted_at").toInstant(),
                            withdrawn == null ? null : withdrawn.toInstant());
                })
                .optional();
    }

    public boolean hasActiveConsent(UUID companyId, UUID userId) {
        return find(companyId, userId).map(Row::isActive).orElse(false);
    }
}
