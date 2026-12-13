package vn.anlogistics.tms.execution.application;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc dọn 03:00: xoá phân vùng {@code execution.event_locations} cũ hơn {@code retention.photo_months} (Đ-29). Phân
 * vùng dùng chung mọi công ty nên lấy hạn dài nhất; {@code driver_events} không bị sửa.
 */
@Component
class EventLocationRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(EventLocationRetentionJob.class);

    private final JdbcClient jdbc;
    private final SettingsApi settings;
    private final Clock clock;
    private final MeterRegistry meters;

    EventLocationRetentionJob(JdbcClient jdbc, SettingsApi settings, Clock clock, MeterRegistry meters) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.clock = clock;
        this.meters = meters;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "execution.eventLocationRetention", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    void cleanup() {
        int months = SettingKey.RETENTION_PHOTO_MONTHS.defaultValue();
        for (UUID company :
                jdbc.sql("select id from shared.companies").query(UUID.class).list()) {
            months = Math.max(months, settings.get(company, SettingKey.RETENTION_PHOTO_MONTHS));
        }
        var cutoff = BusinessTime.today(clock).withDayOfMonth(1).minusMonths(months);
        int dropped = jdbc.sql("select execution.drop_event_location_partition(:c)")
                .param("c", java.sql.Date.valueOf(cutoff))
                .query(Integer.class)
                .single();
        meters.counter("tms.cleanup.runs", "job", "event_locations").increment();
        log.info("Cleanup execution: event_locations partitions dropped={}", dropped);
    }
}
