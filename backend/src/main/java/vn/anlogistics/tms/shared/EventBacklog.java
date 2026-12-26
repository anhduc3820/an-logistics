package vn.anlogistics.tms.shared;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Đếm sự kiện một phân hệ chưa xử lý xong. {@code event_publication} không có công ty nên số đếm là của cả hệ thống. */
@Component
public class EventBacklog {

    /** Giờ cao điểm lúc nào cũng có sự kiện vừa phát; chỉ tính bản đã chờ lâu hơn mức này, hoặc đã lỗi. */
    static final Duration GRACE = Duration.ofSeconds(30);

    private final JdbcClient jdbc;
    private final Clock clock;

    EventBacklog(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** @param listenerPackage gói gốc của phân hệ nhận, ví dụ {@code vn.anlogistics.tms.settlement} */
    public long countUnprocessed(String listenerPackage) {
        return jdbc.sql("""
                        select count(*) from shared.event_publication
                        where completion_date is null and starts_with(listener_id, :prefix)
                          and (status = 'FAILED' or publication_date < :before)""")
                .param("prefix", listenerPackage + ".")
                .param("before", Timestamp.from(Instant.now(clock).minus(GRACE)))
                .query(Long.class)
                .single();
    }
}
