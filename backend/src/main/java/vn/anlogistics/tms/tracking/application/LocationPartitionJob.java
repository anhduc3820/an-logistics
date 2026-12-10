package vn.anlogistics.tms.tracking.application;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Việc nền 02:00 giờ Việt Nam tạo trước 2 tháng phân vùng {@code tracking.location_points} (Đ-09). */
@Component
class LocationPartitionJob {

    private static final Logger log = LoggerFactory.getLogger(LocationPartitionJob.class);

    private final JdbcClient jdbc;

    LocationPartitionJob(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "tracking_ensure_location_partitions", lockAtMostFor = "PT10M")
    void ensurePartitions() {
        var created = jdbc.sql("select tracking.ensure_location_partitions(2)")
                .query(Integer.class)
                .single();
        // phản hồi gốc của nguồn thiết bị chỉ giữ 7 ngày (tab 6, Đ-09)
        jdbc.sql("delete from tracking.provider_raw_samples where received_at < now() - interval '7 days'")
                .update();
        if (created > 0) {
            log.info("Created {} monthly partition(s) for tracking.location_points", created);
        }
    }
}
