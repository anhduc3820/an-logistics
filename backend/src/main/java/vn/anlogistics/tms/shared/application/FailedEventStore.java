package vn.anlogistics.tms.shared.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Đọc các bản ghi {@code shared.event_publication} đã phát lại đủ lượt mà vẫn lỗi. Không bao giờ đọc nội dung sự kiện:
 * nó có thể chứa dữ liệu nghiệp vụ.
 */
@Component
class FailedEventStore {

    record Row(UUID id, String listenerId, String eventType, String status, int attempts, Instant publishedAt) {}

    private static final String COLUMNS =
            "select id, listener_id, event_type, coalesce(status, '') as status, coalesce(completion_attempts, 0) as attempts, publication_date from shared.event_publication";

    private final JdbcClient jdbc;

    FailedEventStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Row> findExhausted(int limit) {
        return jdbc.sql(COLUMNS + """
                         where status = 'FAILED' and completion_attempts >= :max
                        order by publication_date, id
                        limit :limit""")
                .param("max", EventRepublisher.MAX_COMPLETION_ATTEMPTS)
                .param("limit", limit)
                .query(FailedEventStore::map)
                .list();
    }

    long countExhausted() {
        return jdbc.sql("""
                        select count(*) from shared.event_publication
                        where status = 'FAILED' and completion_attempts >= :max""")
                .param("max", EventRepublisher.MAX_COMPLETION_ATTEMPTS)
                .query(Long.class)
                .single();
    }

    long countFailed() {
        return jdbc.sql("select count(*) from shared.event_publication where status = 'FAILED'")
                .query(Long.class)
                .single();
    }

    Optional<Row> find(UUID id) {
        return jdbc.sql(COLUMNS + " where id = :id")
                .param("id", id)
                .query(FailedEventStore::map)
                .optional();
    }

    private static Row map(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getString("listener_id"),
                rs.getString("event_type"),
                rs.getString("status"),
                rs.getInt("attempts"),
                rs.getTimestamp("publication_date").toInstant());
    }
}
