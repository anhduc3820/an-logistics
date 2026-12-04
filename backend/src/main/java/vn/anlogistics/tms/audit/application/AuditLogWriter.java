package vn.anlogistics.tms.audit.application;

import java.sql.Timestamp;
import java.time.Clock;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.RequestIds;
import vn.anlogistics.tms.shared.RequestMetadata;

/**
 * Ghi {@code audit.audit_log} (PLT-04, BR-30). Nhận {@link AuditRecord} <b>đồng bộ</b> trong giao dịch của use case
 * phát ra: ghi lỗi thì ngoại lệ đi lên và cả thay đổi bị huỷ; phát ngoài giao dịch là lỗi lập trình
 * ({@code MANDATORY}). Không phân hệ nào gọi thẳng audit (báo cáo công nghệ § 5, tab 1 bảng phụ thuộc). Bảng chỉ ghi
 * thêm: DB thu hồi UPDATE của tms_app, trigger chặn sửa xoá (tab 3).
 */
@Component
class AuditLogWriter {

    private final JdbcClient jdbc;
    private final CompanyContext context;
    private final JsonMapper json;
    private final Clock clock;

    AuditLogWriter(JdbcClient jdbc, CompanyContext context, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.context = context;
        this.json = json;
        this.clock = clock;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(AuditRecord record) {
        // không có phiên đăng nhập = việc nền hoặc nơi nhận sự kiện, chạy dưới vai trò SYSTEM (tab 1 § Việc chạy nền)
        var actor = context.currentActor().orElseGet(Actor::system);
        jdbc.sql("""
                        insert into audit.audit_log (company_id, occurred_at, actor_user_id, actor_roles, action,
                                                     entity_type, entity_id, before, after, reason_code, reason_text,
                                                     ip, user_agent, request_id)
                        values (:companyId, :occurredAt, :actorUserId, :actorRoles, :action, :entityType, :entityId,
                                cast(:before as jsonb), cast(:after as jsonb), :reasonCode, :reasonText,
                                cast(:ip as inet), :userAgent, :requestId)""")
                .param("companyId", record.companyId())
                .param("occurredAt", Timestamp.from(clock.instant()))
                .param("actorUserId", actor.userId())
                .param("actorRoles", actor.roles().stream().sorted().toArray(String[]::new))
                .param("action", record.action())
                .param("entityType", record.entityType())
                .param("entityId", record.entityId())
                .param("before", toJson(record.before()))
                .param("after", toJson(record.after()))
                .param("reasonCode", record.reasonCode())
                .param("reasonText", record.reasonText())
                .param("ip", RequestMetadata.clientIp())
                .param("userAgent", RequestMetadata.userAgent())
                .param("requestId", RequestIds.current())
                .update();
    }

    private @Nullable String toJson(@Nullable Object value) {
        return value == null ? null : json.writeValueAsString(value);
    }
}
