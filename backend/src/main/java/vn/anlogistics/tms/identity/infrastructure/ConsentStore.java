package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Lưu và tra cứu đồng ý xử lý dữ liệu vị trí trên {@code identity.consents} (Đ-05, PLT-06). */
@Component
public class ConsentStore {

    public record ConsentRow(
            UUID id,
            UUID companyId,
            UUID userId,
            String policyVersion,
            Instant grantedAt,
            @Nullable Instant withdrawnAt,
            @Nullable UUID deviceId,
            @Nullable String ip) {}

    private final JdbcClient jdbc;

    public ConsentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ConsentRow> findActive(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select id, company_id, user_id, policy_version, granted_at, withdrawn_at,
                               device_id, host(ip) as ip
                        from identity.consents
                        where company_id = :companyId and user_id = :userId and withdrawn_at is null""")
                .param("companyId", companyId)
                .param("userId", userId)
                .query((rs, rowNum) -> new ConsentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("policy_version"),
                        rs.getTimestamp("granted_at").toInstant(),
                        Optional.ofNullable(rs.getTimestamp("withdrawn_at"))
                                .map(Timestamp::toInstant)
                                .orElse(null),
                        rs.getObject("device_id", UUID.class),
                        rs.getString("ip")))
                .optional();
    }

    public void insertGrant(
            UUID id,
            UUID companyId,
            UUID userId,
            String policyVersion,
            Instant grantedAt,
            @Nullable UUID deviceId,
            @Nullable String ip) {
        jdbc.sql("""
                        insert into identity.consents
                            (id, company_id, user_id, policy_version, granted_at, device_id, ip, created_at)
                        values (:id, :companyId, :userId, :policyVersion, :grantedAt, :deviceId,
                                cast(:ip as inet), :grantedAt)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("policyVersion", policyVersion)
                .param("grantedAt", Timestamp.from(grantedAt))
                .param("deviceId", deviceId)
                .param("ip", ip)
                .update();
    }

    public int withdrawActive(UUID companyId, UUID userId, Instant withdrawnAt) {
        return jdbc.sql("""
                        update identity.consents
                        set withdrawn_at = :withdrawnAt
                        where company_id = :companyId and user_id = :userId and withdrawn_at is null""")
                .param("withdrawnAt", Timestamp.from(withdrawnAt))
                .param("companyId", companyId)
                .param("userId", userId)
                .update();
    }
}
