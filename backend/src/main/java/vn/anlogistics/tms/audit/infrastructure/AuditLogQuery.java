package vn.anlogistics.tms.audit.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.audit.application.AuditEntry;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.PageResult;

/**
 * Đọc {@code audit.audit_log} cho tra cứu (PLT-04). Phạm vi người gọi áp ngay trong SQL ({@link AccessScope}); bộ lọc
 * của người dùng chỉ thu hẹp thêm. Mọi giá trị đi qua tham số; phần ghép chuỗi chỉ gồm hằng.
 */
@Component
public class AuditLogQuery {

    /** Bộ lọc theo đối tượng, người, thời gian; trường {@code null} là không lọc. */
    public record Filter(
            @Nullable String entityType,
            @Nullable UUID entityId,
            @Nullable UUID actorUserId,
            @Nullable String action,
            @Nullable Instant from,
            @Nullable Instant to) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLogQuery(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public PageResult<AuditEntry> search(AccessScope scope, Filter filter, int page, int size, boolean ascending) {
        var where = new StringBuilder(" where company_id = :company");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("company", scope.companyId());
        var allowed = scope.auditEntityTypes();
        if (allowed != null) {
            where.append(" and entity_type in (:allowed)");
            params.put("allowed", allowed);
        }
        if (filter.entityType() != null) {
            where.append(" and entity_type = :entityType");
            params.put("entityType", filter.entityType());
        }
        if (filter.entityId() != null) {
            where.append(" and entity_id = :entityId");
            params.put("entityId", filter.entityId());
        }
        if (filter.actorUserId() != null) {
            where.append(" and actor_user_id = :actor");
            params.put("actor", filter.actorUserId());
        }
        if (filter.action() != null) {
            where.append(" and action = :action");
            params.put("action", filter.action());
        }
        if (filter.from() != null) {
            where.append(" and occurred_at >= :from");
            params.put("from", Timestamp.from(filter.from()));
        }
        if (filter.to() != null) {
            where.append(" and occurred_at < :to");
            params.put("to", Timestamp.from(filter.to()));
        }
        long total = jdbc.sql("select count(*) from audit.audit_log" + where)
                .params(params)
                .query(Long.class)
                .single();
        var direction = ascending ? "asc" : "desc";
        var items = jdbc.sql("""
                        select id, occurred_at, actor_user_id, actor_roles, action, entity_type, entity_id,
                               before::text as before_json, after::text as after_json, reason_code, reason_text,
                               request_id
                        from audit.audit_log""" + where + " order by occurred_at " + direction + ", id " + direction
                        + " limit :limit offset :offset")
                .params(params)
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, row) -> map(rs))
                .list();
        return new PageResult<>(items, page, size, total);
    }

    private AuditEntry map(ResultSet rs) throws SQLException {
        var roles = rs.getArray("actor_roles");
        return new AuditEntry(
                rs.getLong("id"),
                rs.getTimestamp("occurred_at").toInstant(),
                rs.getObject("actor_user_id", UUID.class),
                roles == null ? List.of() : Arrays.asList((String[]) roles.getArray()),
                rs.getString("action"),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                parse(rs.getString("before_json")),
                parse(rs.getString("after_json")),
                rs.getString("reason_code"),
                rs.getString("reason_text"),
                rs.getString("request_id"));
    }

    private @Nullable JsonNode parse(@Nullable String text) {
        return text == null ? null : json.readTree(text);
    }
}
