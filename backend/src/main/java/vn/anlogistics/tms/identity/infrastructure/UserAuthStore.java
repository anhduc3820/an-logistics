package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Truy vấn và cập nhật thông tin xác thực trên {@code identity.users} cùng quyền từ Casbin (PLT-01, PLT-02). */
@Component
public class UserAuthStore {

    public record AuthUserRow(
            UUID id,
            UUID companyId,
            String phone,
            String fullName,
            String passwordHash,
            boolean mustChangePassword,
            String status,
            int failedLoginCount,
            @Nullable Instant lockedUntil,
            long version) {

        public boolean isActive() {
            return "ACTIVE".equals(status);
        }
    }

    private final JdbcClient jdbc;
    private final SyncedEnforcer enforcer;

    public UserAuthStore(JdbcClient jdbc, SyncedEnforcer enforcer) {
        this.jdbc = jdbc;
        this.enforcer = enforcer;
    }

    public Optional<AuthUserRow> findByPhoneForUpdate(String phone) {
        return jdbc.sql("""
                        select id, company_id, phone, full_name, password_hash, must_change_password,
                               status, failed_login_count, locked_until, version
                        from identity.users
                        where phone = :phone
                        for update""").param("phone", phone).query(UserAuthStore::mapRow).optional();
    }

    public Optional<AuthUserRow> findById(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select id, company_id, phone, full_name, password_hash, must_change_password,
                               status, failed_login_count, locked_until, version
                        from identity.users
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", userId)
                .query(UserAuthStore::mapRow)
                .optional();
    }

    public Optional<AuthUserRow> findByIdForUpdate(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select id, company_id, phone, full_name, password_hash, must_change_password,
                               status, failed_login_count, locked_until, version
                        from identity.users
                        where company_id = :companyId and id = :id
                        for update""")
                .param("companyId", companyId)
                .param("id", userId)
                .query(UserAuthStore::mapRow)
                .optional();
    }

    public void recordFailedLogin(UUID userId, int newCount, @Nullable Instant lockedUntil, Instant now) {
        jdbc.sql("""
                        update identity.users
                        set failed_login_count = :count,
                            locked_until = :lockedUntil,
                            updated_at = :now
                        where id = :id""")
                .param("count", newCount)
                .param("lockedUntil", lockedUntil == null ? null : Timestamp.from(lockedUntil))
                .param("now", Timestamp.from(now))
                .param("id", userId)
                .update();
    }

    public void recordSuccessfulLogin(UUID userId, Instant now) {
        jdbc.sql("""
                        update identity.users
                        set failed_login_count = 0,
                            locked_until = null,
                            last_login_at = :now,
                            updated_at = :now
                        where id = :id""").param("now", Timestamp.from(now)).param("id", userId).update();
    }

    public void updatePassword(
            UUID companyId,
            UUID userId,
            String passwordHash,
            boolean mustChangePassword,
            Instant now,
            UUID actorUserId) {
        jdbc.sql("""
                        update identity.users
                        set password_hash = :hash,
                            must_change_password = :mustChange,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("hash", passwordHash)
                .param("mustChange", mustChangePassword)
                .param("now", Timestamp.from(now))
                .param("actor", actorUserId)
                .param("companyId", companyId)
                .param("id", userId)
                .update();
    }

    /** Trả tập mã quyền hiệu lực của người dùng qua {@code getImplicitPermissionsForUser} (PLT-02, P04-T01). */
    public Set<String> implicitPermissions(UUID companyId, UUID userId) {
        var rows = enforcer.getImplicitPermissionsForUser(userId.toString(), companyId.toString());
        var perms = new TreeSet<String>();
        for (var row : rows) {
            if (row.size() >= 3) {
                perms.add(row.get(2));
            }
        }
        return Set.copyOf(perms);
    }

    private static AuthUserRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new AuthUserRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("phone"),
                rs.getString("full_name"),
                rs.getString("password_hash"),
                rs.getBoolean("must_change_password"),
                rs.getString("status"),
                rs.getInt("failed_login_count"),
                Optional.ofNullable(rs.getTimestamp("locked_until"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}
