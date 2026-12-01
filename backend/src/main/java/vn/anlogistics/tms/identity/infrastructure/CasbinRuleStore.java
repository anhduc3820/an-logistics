package vn.anlogistics.tms.identity.infrastructure;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Đọc và ghi {@code identity.casbin_rule}, {@code identity.authz_policy_version} bằng {@link JdbcClient}, nên tham gia
 * giao dịch đang chạy (ADR-25). Chỉ use case của {@code identity} gọi các hàm ghi (ADR-21); ghi ngoài giao dịch là lỗi
 * lập trình. Dòng {@code p}: vai trò, công ty, quyền; dòng {@code g}: người, vai trò, công ty (Đ-23).
 */
@Component
public class CasbinRuleStore implements PolicySource {

    private final JdbcClient jdbc;

    /** Một truy vấn treo không được giữ khoá nạp chính sách mãi (độ trễ tối đa 60 giây của ADR-21). */
    private static final int QUERY_TIMEOUT_SECONDS = 5;

    CasbinRuleStore(DataSource dataSource) {
        var template = new JdbcTemplate(dataSource);
        template.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
        this.jdbc = JdbcClient.create(template);
    }

    @Override
    public long currentVersion() {
        return jdbc.sql("select version from identity.authz_policy_version where id = 1")
                .query(Long.class)
                .single();
    }

    @Override
    public List<PolicyRow> fetch() {
        return jdbc.sql("select ptype, v0, v1, v2, v3, v4, v5 from identity.casbin_rule")
                .query((rs, row) -> {
                    var values = new ArrayList<String>();
                    for (int column = 2; column <= 7; column++) {
                        var value = rs.getString(column);
                        if (value == null) {
                            break;
                        }
                        values.add(value);
                    }
                    return new PolicyRow(rs.getString(1), List.copyOf(values));
                })
                .list();
    }

    /** Khoá dòng phiên bản: mọi lần ghi chính sách xếp hàng, nên đọc rồi ghi phần chênh lệch không bị chen. */
    public void lockVersion() {
        requireTransaction();
        jdbc.sql("select version from identity.authz_policy_version where id = 1 for update")
                .query(Long.class)
                .single();
    }

    /** Tăng phiên bản chính sách và trả số mới (Đ-23). */
    public long bumpVersion(java.time.Instant at) {
        requireTransaction();
        return jdbc.sql("""
                        update identity.authz_policy_version set version = version + 1, updated_at = :at
                        where id = 1 returning version""")
                .param("at", java.sql.Timestamp.from(at))
                .query(Long.class)
                .single();
    }

    public Set<String> permissionsOfRole(UUID companyId, String roleCode) {
        return jdbc.sql("select v2 from identity.casbin_rule where ptype = 'p' and v0 = :role and v1 = :company")
                .param("role", roleCode)
                .param("company", companyId.toString())
                .query(String.class)
                .set();
    }

    public Set<String> rolesOfUser(UUID companyId, UUID userId) {
        return jdbc.sql("select v1 from identity.casbin_rule where ptype = 'g' and v0 = :user and v2 = :company")
                .param("user", userId.toString())
                .param("company", companyId.toString())
                .query(String.class)
                .set();
    }

    public void grant(UUID companyId, String roleCode, String permission) {
        insert("p", roleCode, companyId.toString(), permission);
    }

    public void revoke(UUID companyId, String roleCode, String permission) {
        delete("p", roleCode, companyId.toString(), permission);
    }

    public void assign(UUID companyId, UUID userId, String roleCode) {
        insert("g", userId.toString(), roleCode, companyId.toString());
    }

    public void unassign(UUID companyId, UUID userId, String roleCode) {
        delete("g", userId.toString(), roleCode, companyId.toString());
    }

    private void insert(String ptype, String v0, String v1, String v2) {
        requireTransaction();
        jdbc.sql("insert into identity.casbin_rule (ptype, v0, v1, v2) values (:ptype, :v0, :v1, :v2)")
                .param("ptype", ptype)
                .param("v0", v0)
                .param("v1", v1)
                .param("v2", v2)
                .update();
    }

    private void delete(String ptype, String v0, String v1, String v2) {
        requireTransaction();
        jdbc.sql("""
                        delete from identity.casbin_rule
                        where ptype = :ptype and v0 = :v0 and v1 = :v1 and v2 = :v2 and v3 is null""")
                .param("ptype", ptype)
                .param("v0", v0)
                .param("v1", v1)
                .param("v2", v2)
                .update();
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Authorization policy is written inside a use case transaction only");
        }
    }
}
