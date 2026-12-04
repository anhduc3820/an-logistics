package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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

    public record RoleRow(
            UUID id,
            String code,
            String name,
            boolean isSystem,
            @Nullable Instant archivedAt,
            long version) {}

    public List<RoleRow> listRoles(UUID companyId) {
        return jdbc.sql("""
                        select id, code, name, is_system, archived_at, version
                        from identity.roles
                        where company_id = :company
                        order by is_system desc, code asc""")
                .param("company", companyId)
                .query(RoleDirectory::mapRole)
                .list();
    }

    public Optional<RoleRow> findRole(UUID companyId, UUID roleId) {
        return jdbc.sql("""
                        select id, code, name, is_system, archived_at, version
                        from identity.roles
                        where company_id = :company and id = :id""")
                .param("company", companyId)
                .param("id", roleId)
                .query(RoleDirectory::mapRole)
                .optional();
    }

    public void archiveRole(UUID companyId, UUID roleId, Instant at, UUID by) {
        jdbc.sql("""
                        update identity.roles
                        set archived_at = :at, updated_at = :at, updated_by = :by, version = version + 1
                        where company_id = :company and id = :id""")
                .param("at", Timestamp.from(at))
                .param("by", by)
                .param("company", companyId)
                .param("id", roleId)
                .update();
    }

    private static RoleRow mapRole(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new RoleRow(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getBoolean("is_system"),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }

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
