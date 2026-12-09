package vn.anlogistics.tms.tracking.infrastructure;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bảng tra cứu đồng ý vị trí của riêng {@code tracking} (Đ-24, BR-28): không gọi {@code identity}. */
@Repository
public class TrackingConsentStore {

    private final JdbcClient jdbc;
    private final Clock clock;

    public TrackingConsentStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void recordGranted(UUID companyId, UUID userId, String policyVersion, Instant grantedAt) {
        jdbc.sql("""
                        insert into tracking.consent_lookup (
                            company_id, user_id, policy_version, granted_at, withdrawn_at, updated_at)
                        values (:companyId, :userId, :policyVersion, :grantedAt, null, :now)
                        on conflict (company_id, user_id) do update set
                            policy_version = excluded.policy_version,
                            granted_at = excluded.granted_at,
                            withdrawn_at = null,
                            updated_at = excluded.updated_at""")
                .param("companyId", companyId)
                .param("userId", userId)
                .param("policyVersion", policyVersion)
                .param("grantedAt", Timestamp.from(grantedAt))
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    public void recordWithdrawn(UUID companyId, UUID userId, String policyVersion, Instant withdrawnAt) {
        jdbc.sql("""
                        insert into tracking.consent_lookup (
                            company_id, user_id, policy_version, granted_at, withdrawn_at, updated_at)
                        values (:companyId, :userId, :policyVersion, :withdrawnAt, :withdrawnAt, :now)
                        on conflict (company_id, user_id) do update set
                            withdrawn_at = excluded.withdrawn_at,
                            updated_at = excluded.updated_at""")
                .param("companyId", companyId)
                .param("userId", userId)
                .param("policyVersion", policyVersion)
                .param("withdrawnAt", Timestamp.from(withdrawnAt))
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    /** Có đồng ý còn hiệu lực: đã đồng ý và chưa rút. */
    public boolean hasActiveConsent(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select exists (select 1 from tracking.consent_lookup
                                       where company_id = :companyId and user_id = :userId
                                         and withdrawn_at is null)""")
                .param("companyId", companyId)
                .param("userId", userId)
                .query(Boolean.class)
                .single();
    }
}
