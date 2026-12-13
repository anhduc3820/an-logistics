package vn.anlogistics.tms.identity.application;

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

/** Việc dọn 03:00: xoá {@code identity.user_sessions} không hoạt động quá 90 ngày (tab 3, Đ-09, Đ-13). */
@Component
class UserSessionCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(UserSessionCleanupJob.class);

    static final Duration RETENTION = Duration.ofDays(90);

    private final JdbcClient jdbc;
    private final Clock clock;

    UserSessionCleanupJob(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "identity.userSessionCleanup", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void cleanup() {
        int deleted = jdbc.sql("delete from identity.user_sessions where last_seen_at < :t")
                .param("t", Timestamp.from(Instant.now(clock).minus(RETENTION)))
                .update();
        log.info("Cleanup identity: user_sessions={}", deleted);
    }
}
