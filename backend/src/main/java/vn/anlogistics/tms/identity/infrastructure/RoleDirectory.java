package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Vai trò, người dùng và danh mục mã quyền mà use case ghi chính sách cần ({@code casbin_rule} không có khoá ngoại). */
@Component
public class RoleDirectory {

    private final JdbcClient jdbc;

    RoleDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Dòng đang được sửa: mã vai trò (rỗng với người dùng) và {@code version} để khoá lạc quan. */
    public record Locked(String code, long version) {}

    /** Khoá vai trò chưa lưu trữ của công ty. */
    public Optional<Locked> lockRole(UUID companyId, UUID roleId) {
        return jdbc.sql("""
                        select code, version from identity.roles
                        where id = :id and company_id = :company and archived_at is null for update""")
                .param("id", roleId)
                .param("company", companyId)
                .query((rs, row) -> new Locked(rs.getString("code"), rs.getLong("version")))
                .optional();
    }

    public Optional<Locked> lockUser(UUID companyId, UUID userId) {
        return jdbc.sql("select version from identity.users where id = :id and company_id = :company for update")
                .param("id", userId)
                .param("company", companyId)
                .query((rs, row) -> new Locked("", rs.getLong("version")))
                .optional();
    }

    /** Mã nào trong tập đã cho có trong {@code identity.permissions}. */
    public Set<String> knownPermissions(Set<String> codes) {
        if (codes.isEmpty()) {
            return Set.of();
        }
        return jdbc.sql("select code from identity.permissions where code in (:codes)")
                .param("codes", codes)
                .query(String.class)
                .set();
    }

    /** Mã nào trong tập đã cho là vai trò chưa lưu trữ của công ty. */
    public Set<String> activeRoleCodes(UUID companyId, Set<String> codes) {
        if (codes.isEmpty()) {
            return Set.of();
        }
        return jdbc.sql("""
                        select code from identity.roles
                        where company_id = :company and archived_at is null and code in (:codes)""")
                .param("company", companyId)
                .param("codes", codes)
                .query(String.class)
                .set();
    }

    public void touchRole(UUID companyId, UUID roleId, Instant at, UUID by) {
        touch("identity.roles", companyId, roleId, at, by);
    }

    public void touchUser(UUID companyId, UUID userId, Instant at, UUID by) {
        touch("identity.users", companyId, userId, at, by);
    }

    private void touch(String table, UUID companyId, UUID id, Instant at, UUID by) {
        jdbc.sql("update " + table + " set version = version + 1, updated_at = :at, updated_by = :by"
                        + " where id = :id and company_id = :company")
                .param("at", Timestamp.from(at))
                .param("by", by)
                .param("id", id)
                .param("company", companyId)
                .update();
    }
}
