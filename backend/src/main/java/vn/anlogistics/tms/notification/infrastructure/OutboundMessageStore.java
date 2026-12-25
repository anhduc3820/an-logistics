package vn.anlogistics.tms.notification.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Đọc ghi {@code notification.outbound_messages}: nhật ký tin gửi ra ngoài cho khách (PLT-07, Đ-47). */
@Repository
public class OutboundMessageStore {

    public record MessageRow(
            UUID id,
            @Nullable UUID orderId,
            @Nullable UUID periodId,
            String channel,
            String recipient,
            String status,
            @Nullable String errorCode,
            @Nullable Instant sentAt,
            Instant createdAt) {}

    private final JdbcClient jdbc;

    OutboundMessageStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Ghi tin {@code PENDING}; trả {@code false} khi {@code (event_id, recipient, channel)} đã có, tức tin này đã được
     * gửi hoặc đã thử gửi (gửi một lần, Đ-47).
     */
    public boolean insertPending(
            UUID id,
            UUID companyId,
            UUID eventId,
            @Nullable UUID orderId,
            @Nullable UUID periodId,
            String channel,
            String recipient,
            Instant now) {
        return jdbc.sql("""
                        insert into notification.outbound_messages (
                            id, company_id, created_at, updated_at, event_id, order_id, period_id, channel, recipient,
                            status)
                        values (:id, :companyId, :now, :now, :eventId, :orderId, :periodId, :channel, :recipient,
                                'PENDING')
                        on conflict (event_id, recipient, channel) do nothing""")
                        .param("id", id)
                        .param("companyId", companyId)
                        .param("eventId", eventId)
                        .param("orderId", orderId)
                        .param("periodId", periodId)
                        .param("channel", channel)
                        .param("recipient", recipient)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }

    public void markSent(UUID id, Instant now) {
        jdbc.sql("""
                        update notification.outbound_messages
                        set status = 'SENT', sent_at = :now, updated_at = :now, version = version + 1
                        where id = :id""").param("id", id).param("now", Timestamp.from(now)).update();
    }

    public void markFailed(UUID id, String errorCode, Instant now) {
        jdbc.sql("""
                        update notification.outbound_messages
                        set status = 'FAILED', error_code = :errorCode, updated_at = :now, version = version + 1
                        where id = :id""")
                .param("id", id)
                .param("errorCode", errorCode)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<MessageRow> listByOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id, order_id, period_id, channel, recipient, status, error_code, sent_at, created_at
                        from notification.outbound_messages
                        where company_id = :companyId and order_id = :orderId
                        order by created_at desc, id""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, n) -> {
                    var sent = rs.getTimestamp("sent_at");
                    return new MessageRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("order_id", UUID.class),
                            rs.getObject("period_id", UUID.class),
                            rs.getString("channel"),
                            rs.getString("recipient"),
                            rs.getString("status"),
                            rs.getString("error_code"),
                            sent == null ? null : sent.toInstant(),
                            rs.getTimestamp("created_at").toInstant());
                })
                .list();
    }

    /** Lần gửi được và lần lỗi gần nhất của một kênh, chưa có thì {@code null}. */
    public record LastOutcomes(
            @Nullable Instant lastSentAt, @Nullable Instant lastFailedAt) {}

    public LastOutcomes lastOutcomes(UUID companyId, String channel) {
        return jdbc.sql("""
                        select max(sent_at) filter (where status = 'SENT') as last_sent,
                               max(updated_at) filter (where status = 'FAILED') as last_failed
                        from notification.outbound_messages
                        where company_id = :companyId and channel = :channel""")
                .param("companyId", companyId)
                .param("channel", channel)
                .query((rs, n) -> {
                    var sent = rs.getTimestamp("last_sent");
                    var failed = rs.getTimestamp("last_failed");
                    return new LastOutcomes(
                            sent == null ? null : sent.toInstant(), failed == null ? null : failed.toInstant());
                })
                .single();
    }

    /** Xoá tin cũ hơn mốc (giữ 12 tháng, Đ-47). */
    public int deleteCreatedBefore(Instant cutoff) {
        return jdbc.sql("delete from notification.outbound_messages where created_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }
}
