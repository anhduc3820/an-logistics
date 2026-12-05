package vn.anlogistics.tms.execution.application;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Việc nền hằng ngày 02:00 giờ Việt Nam tạo trước 2 tháng phân vùng {@code execution.event_locations} (Đ-09, Đ-29). */
@Component
class EventLocationPartitionJob {

    private static final Logger log = LoggerFactory.getLogger(EventLocationPartitionJob.class);

    private final JdbcClient jdbc;

    EventLocationPartitionJob(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "execution_ensure_event_location_partitions", lockAtMostFor = "PT10M")
    void ensurePartitions() {
        var created = jdbc.sql("select execution.ensure_event_location_partitions(2)")
                .query(Integer.class)
                .single();
        if (created > 0) {
            log.info("Created {} monthly partition(s) for execution.event_locations", created);
        }
    }
}
