package vn.anlogistics.tms.notification.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Đọc ghi {@code notification.notifications}. Mọi câu đọc lọc theo chủ nhân. */
@Repository
public class NotificationStore {

    public record NotificationRow(
            UUID id,
            String type,
            String priority,
            String title,
            @Nullable String refType,
            @Nullable UUID refId,
            Instant createdAt,
            @Nullable Instant readAt) {}

    private static final String COLUMNS = "id, type, priority, title, ref_type, ref_id, created_at, read_at";
    private static final String OWNED =
            " from notification.notifications where company_id = :companyId" + " and user_id = :userId";

    private final JdbcClient jdbc;

    NotificationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(
            UUID id,
            UUID companyId,
            UUID userId,
            String type,
            String priority,
            String title,
            String refType,
            UUID refId,
            Instant now) {
        jdbc.sql("""
                        insert into notification.notifications (
                            id, company_id, user_id, type, priority, title, ref_type, ref_id, created_at)
                        values (:id, :companyId, :userId, :type, :priority, :title, :refType, :refId, :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("userId", userId)
                .param("type", type)
                .param("priority", priority)
                .param("title", title)
                .param("refType", refType)
                .param("refId", refId)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<NotificationRow> find(UUID companyId, UUID userId, boolean unreadOnly, int page, int size) {
        return jdbc.sql("select " + COLUMNS + OWNED + unread(unreadOnly)
                        + " order by created_at desc, id desc limit :size offset :offset")
                .param("companyId", companyId)
                .param("userId", userId)
                .param("size", size)
                .param("offset", (long) page * size)
                .query(NotificationStore::map)
                .list();
    }

    public long count(UUID companyId, UUID userId, boolean unreadOnly) {
        return jdbc.sql("select count(*)" + OWNED + unread(unreadOnly))
                .param("companyId", companyId)
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    public Optional<NotificationRow> findById(UUID companyId, UUID userId, UUID id) {
        return jdbc.sql("select " + COLUMNS + OWNED + " and id = :id")
                .param("companyId", companyId)
                .param("userId", userId)
                .param("id", id)
                .query(NotificationStore::map)
                .optional();
    }

    public void markRead(UUID companyId, UUID userId, UUID id, Instant now) {
        jdbc.sql("""
                        update notification.notifications set read_at = :now
                        where company_id = :companyId and user_id = :userId and id = :id and read_at is null""")
                .param("companyId", companyId)
                .param("userId", userId)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static String unread(boolean unreadOnly) {
        return unreadOnly ? " and read_at is null" : "";
    }

    private static NotificationRow map(ResultSet rs, int rowNum) throws SQLException {
        var readAt = rs.getTimestamp("read_at");
        return new NotificationRow(
                rs.getObject("id", UUID.class),
                rs.getString("type"),
                rs.getString("priority"),
                rs.getString("title"),
                rs.getString("ref_type"),
                rs.getObject("ref_id", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                readAt == null ? null : readAt.toInstant());
    }
}
