package vn.anlogistics.tms.reporting.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.reporting.domain.ConsistencyCheck;

/** Đọc các view {@code reporting.v_check_*} của mọi công ty. */
@Repository
public class ConsistencyQueries {

    private final JdbcClient jdbc;

    ConsistencyQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Hết hạn thì PostgreSQL huỷ câu lệnh, không để việc ban đêm kéo dài sang giờ làm. */
    public void limitDuration() {
        jdbc.sql("select set_config('statement_timeout', '60s', true)")
                .query(String.class)
                .single();
    }

    /** @param relatedId bản ghi liên quan, ví dụ chuyến của việc còn chờ */
    public record Violation(
            UUID companyId, UUID itemId, @Nullable UUID relatedId) {}

    /**
     * Các bản ghi vi phạm, cũ trước.
     *
     * @param changedAfter chỉ dùng cho kiểm tra {@link ConsistencyCheck#recentOnly()}
     */
    public List<Violation> find(ConsistencyCheck check, Instant changedAfter, Instant changedBefore) {
        return jdbc.sql("select company_id, item_id, related_id from " + check.view()
                        + " where changed_at < :before and (not :recentOnly or changed_at >= :after)"
                        + " order by changed_at, item_id")
                .param("before", Timestamp.from(changedBefore))
                .param("recentOnly", check.recentOnly())
                .param("after", Timestamp.from(changedAfter))
                .query((rs, rowNum) -> new Violation(
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("item_id", UUID.class),
                        rs.getObject("related_id", UUID.class)))
                .list();
    }
}
