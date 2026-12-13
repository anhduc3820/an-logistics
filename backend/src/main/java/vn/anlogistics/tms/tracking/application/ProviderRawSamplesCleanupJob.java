package vn.anlogistics.tms.tracking.application;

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

/** Việc dọn 03:00: phản hồi gốc của nguồn thiết bị chỉ giữ 7 ngày (tab 1, tab 6, Đ-09). */
@Component
class ProviderRawSamplesCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(ProviderRawSamplesCleanupJob.class);

    static final Duration RETENTION = Duration.ofDays(7);

    private final JdbcClient jdbc;
    private final Clock clock;

    ProviderRawSamplesCleanupJob(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "tracking.providerRawSamplesCleanup", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void cleanup() {
        int deleted = jdbc.sql("delete from tracking.provider_raw_samples where received_at < :t")
                .param("t", Timestamp.from(Instant.now(clock).minus(RETENTION)))
                .update();
        log.info("Cleanup tracking: provider_raw_samples={}", deleted);
    }
}
