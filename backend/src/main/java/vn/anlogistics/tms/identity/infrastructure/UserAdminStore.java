package vn.anlogistics.tms.identity.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.LikePattern;
import vn.anlogistics.tms.shared.PageResult;

/** Truy vấn và ghi quản trị tài khoản trên {@code identity.users} và {@code identity.user_branches} (PLT-01, Đ-34). */
@Component
public class UserAdminStore {

    public record UserRecord(
            UUID id,
            UUID companyId,
            String phone,
            String fullName,
            String status,
            boolean mustChangePassword,
            @Nullable Instant lastLoginAt,
            Instant createdAt,
            long version) {}

    private final JdbcClient jdbc;

    public UserAdminStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResult<UserRecord> list(
            UUID companyId, @Nullable String search, @Nullable String status, int page, int size) {
        int clampedSize = Math.min(Math.max(size, 1), 200);
        int clampedPage = Math.max(page, 0);
        var where = new StringBuilder("where company_id = :companyId");
        if (status != null && !status.isBlank()) {
            where.append(" and status = :status");
        }
        if (search != null && !search.isBlank()) {
            where.append(" and (full_name ilike :q or phone ilike :q)");
        }

        var countSpec = jdbc.sql("select count(*) from identity.users " + where).param("companyId", companyId);
        var itemsSpec = jdbc.sql("""
                        select id, company_id, phone, full_name, status, must_change_password,
                               last_login_at, created_at, version
                        from identity.users
                        """ + " " + where + " order by created_at desc limit :limit offset :offset")
                .param("companyId", companyId)
                .param("limit", clampedSize)
                .param("offset", (long) clampedPage * clampedSize);

        if (status != null && !status.isBlank()) {
            countSpec = countSpec.param("status", status);
            itemsSpec = itemsSpec.param("status", status);
        }
        if (search != null && !search.isBlank()) {
            var pattern = LikePattern.contains(search);
            countSpec = countSpec.param("q", pattern);
            itemsSpec = itemsSpec.param("q", pattern);
        }

        long total = countSpec.query(Long.class).single();
        var items = itemsSpec.query(UserAdminStore::mapRow).list();
        return new PageResult<>(items, clampedPage, clampedSize, total);
    }

    public Optional<UserRecord> findById(UUID companyId, UUID userId) {
        return jdbc.sql("""
                        select id, company_id, phone, full_name, status, must_change_password,
                               last_login_at, created_at, version
                        from identity.users
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", userId)
                .query(UserAdminStore::mapRow)
                .optional();
    }

    public boolean phoneExists(String normalizedPhone, @Nullable UUID excludingUserId) {
        if (excludingUserId == null) {
            return jdbc.sql("select exists(select 1 from identity.users where phone = :phone)")
                    .param("phone", normalizedPhone)
                    .query(Boolean.class)
                    .single();
        }
        return jdbc.sql("select exists(select 1 from identity.users where phone = :phone and id <> :exclude)")
                .param("phone", normalizedPhone)
                .param("exclude", excludingUserId)
                .query(Boolean.class)
                .single();
    }

    public void insert(
            UUID id,
            UUID companyId,
            String phone,
            String fullName,
            String passwordHash,
            Instant now,
            UUID actorUserId) {
        jdbc.sql("""
                        insert into identity.users
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             phone, full_name, password_hash, must_change_password, status)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :phone, :fullName, :hash, true, 'ACTIVE')""")
                .param("id", id)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actor", actorUserId)
                .param("phone", phone)
                .param("fullName", fullName)
                .param("hash", passwordHash)
                .update();
    }

    public int update(
            UUID companyId,
            UUID userId,
            String phone,
            String fullName,
            String status,
            long expectedVersion,
            Instant now,
            UUID actorUserId) {
        return jdbc.sql("""
                        update identity.users
                        set phone = :phone,
                            full_name = :fullName,
                            status = :status,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("phone", phone)
                .param("fullName", fullName)
                .param("status", status)
                .param("now", Timestamp.from(now))
                .param("actor", actorUserId)
                .param("companyId", companyId)
                .param("id", userId)
                .param("version", expectedVersion)
                .update();
    }

    public Set<UUID> branchesOfUser(UUID companyId, UUID userId) {
        var list = jdbc.sql("""
                        select branch_id from identity.user_branches
                        where company_id = :companyId and user_id = :userId
                        order by branch_id""")
                .param("companyId", companyId)
                .param("userId", userId)
                .query(UUID.class)
                .list();
        return Set.copyOf(new LinkedHashSet<>(list));
    }

    public void replaceBranches(UUID companyId, UUID userId, Set<UUID> branchIds) {
        jdbc.sql("delete from identity.user_branches where company_id = :companyId and user_id = :userId")
                .param("companyId", companyId)
                .param("userId", userId)
                .update();
        for (var branchId : branchIds) {
            jdbc.sql("""
                            insert into identity.user_branches (user_id, branch_id, company_id)
                            values (:userId, :branchId, :companyId)""")
                    .param("userId", userId)
                    .param("branchId", branchId)
                    .param("companyId", companyId)
                    .update();
        }
    }

    /**
     * Đếm số người dùng {@code ACTIVE} trong công ty đang có quyền {@code permissionCode} (có thể loại trừ một người
     * hoặc một vai trò đang sắp bị sửa) để bảo vệ {@code LAST_USER_MANAGER} (Đ-34).
     */
    public long countActiveUsersWithPermission(
            UUID companyId, String permissionCode, @Nullable UUID excludingUserId, @Nullable String excludingRoleCode) {
        var sql = new StringBuilder("""
                select count(distinct u.id)
                from identity.users u
                join identity.casbin_rule g
                  on g.ptype = 'g' and g.v0 = u.id::text and g.v2 = :companyText
                join identity.casbin_rule p
                  on p.ptype = 'p' and p.v0 = g.v1 and p.v1 = :companyText and p.v2 = :perm
                where u.company_id = :companyId
                  and u.status = 'ACTIVE'""");
        if (excludingUserId != null) {
            sql.append(" and u.id <> :excludeUser");
        }
        if (excludingRoleCode != null) {
            sql.append(" and g.v1 <> :excludeRole");
        }
        var spec = jdbc.sql(sql.toString())
                .param("companyText", companyId.toString())
                .param("companyId", companyId)
                .param("perm", permissionCode);
        if (excludingUserId != null) {
            spec = spec.param("excludeUser", excludingUserId);
        }
        if (excludingRoleCode != null) {
            spec = spec.param("excludeRole", excludingRoleCode);
        }
        return spec.query(Long.class).single();
    }

    public List<UUID> activeUserIdsWithPermission(UUID companyId, String permissionCode) {
        return jdbc.sql("""
                        select distinct u.id
                        from identity.users u
                        join identity.casbin_rule g
                          on g.ptype = 'g' and g.v0 = u.id::text and g.v2 = :companyText
                        join identity.casbin_rule p
                          on p.ptype = 'p' and p.v0 = g.v1 and p.v1 = :companyText and p.v2 = :perm
                        where u.company_id = :companyId and u.status = 'ACTIVE'""")
                .param("companyText", companyId.toString())
                .param("companyId", companyId)
                .param("perm", permissionCode)
                .query(UUID.class)
                .list();
    }

    private static UserRecord mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new UserRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("phone"),
                rs.getString("full_name"),
                rs.getString("status"),
                rs.getBoolean("must_change_password"),
                Optional.ofNullable(rs.getTimestamp("last_login_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getTimestamp("created_at").toInstant(),
                rs.getLong("version"));
    }
}
