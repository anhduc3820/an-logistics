package vn.anlogistics.tms.shared.application;

import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc dọn 03:00 hằng ngày các bảng kỹ thuật của {@code shared} (tab 1 § Việc chạy nền, tab 3 § Khối lượng, phân vùng
 * và thời hạn lưu, Đ-09, Đ-31). Chỉ xoá bảng kỹ thuật mà {@code tms_app} được {@code DELETE}; không chạm
 * {@code audit_log}, {@code driver_events}, {@code statement_versions}.
 */
@Component
class TechnicalTablesCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(TechnicalTablesCleanupJob.class);

    static final Duration IDEMPOTENCY_KEYS = Duration.ofHours(24);
    static final Duration EXPORT_JOBS = Duration.ofDays(7);
    static final Duration EVENT_PUBLICATION = Duration.ofDays(30);
    static final Duration PROCESSED_EVENTS = Duration.ofDays(30);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final MeterRegistry meters;

    TechnicalTablesCleanupJob(JdbcClient jdbc, Clock clock, MeterRegistry meters) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.meters = meters;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "shared.technicalTablesCleanup", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void cleanup() {
        var now = Instant.now(clock);
        int keys =
                deleteOlder("delete from shared.idempotency_keys where created_at < :t", now.minus(IDEMPOTENCY_KEYS));
        int exports = deleteOlder("delete from shared.export_jobs where created_at < :t", now.minus(EXPORT_JOBS));
        int published = deleteOlder(
                "delete from shared.event_publication where completion_date is not null and completion_date < :t",
                now.minus(EVENT_PUBLICATION));
        int processed =
                deleteOlder("delete from shared.processed_events where processed_at < :t", now.minus(PROCESSED_EVENTS));
        // Bucket4j không lưu thời điểm; bộ đếm đầy lại sau tối đa 1 phút nên xoá hết là vô hại (Đ-13).
        int buckets = jdbc.sql("delete from shared.rate_limit_buckets").update();
        // cảnh báo "việc dọn không chạy 48 giờ" (tab 7, tab 8) dựa vào số đo này
        meters.counter("tms.cleanup.runs", "job", "technical").increment();
        log.info(
                "Cleanup shared: idempotency_keys={}, export_jobs={}, event_publication={}, processed_events={}, rate_limit_buckets={}",
                keys,
                exports,
                published,
                processed,
                buckets);
    }

    private int deleteOlder(String sql, Instant threshold) {
        return jdbc.sql(sql).param("t", Timestamp.from(threshold)).update();
    }
}
