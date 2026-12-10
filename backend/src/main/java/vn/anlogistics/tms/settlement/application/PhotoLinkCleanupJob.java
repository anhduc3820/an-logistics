package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Instant;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settlement.infrastructure.PhotoLinkStore;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Dọn đường dẫn ảnh hết hạn trong việc 03:00 hằng ngày (tab 1 § Việc chạy nền, Đ-09). */
@Component
class PhotoLinkCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(PhotoLinkCleanupJob.class);

    private final PhotoLinkStore store;
    private final Clock clock;

    PhotoLinkCleanupJob(PhotoLinkStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @SystemOnly
    @Transactional
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "settlement.photoLinkCleanup", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    int deleteExpired() {
        int deleted = store.deleteExpired(Instant.now(clock));
        if (deleted > 0) {
            log.info("Deleted {} expired photo link(s)", deleted);
        }
        return deleted;
    }
}
