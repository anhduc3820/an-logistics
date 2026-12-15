package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc dọn 03:00: tin gửi ra ngoài giữ 12 tháng; đường dẫn đã hết hạn hơn 90 ngày và bản chiếu đơn đi kèm bị xoá
 * (Đ-47, tab 1 § Việc chạy nền).
 */
@Component
class NotificationRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(NotificationRetentionJob.class);

    static final Duration LINK_GRACE = Duration.ofDays(90);
    static final int MESSAGE_MONTHS = 12;
    private static final ZoneId UTC = ZoneId.of("UTC");

    private final OutboundMessageStore messages;
    private final TrackingLinkStore links;
    private final TrackedOrderStore orders;
    private final Clock clock;

    NotificationRetentionJob(
            OutboundMessageStore messages, TrackingLinkStore links, TrackedOrderStore orders, Clock clock) {
        this.messages = messages;
        this.links = links;
        this.orders = orders;
        this.clock = clock;
    }

    @SystemOnly
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "notification.retention", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    @Transactional
    void cleanup() {
        Instant now = Instant.now(clock);
        int sent = messages.deleteCreatedBefore(
                now.atZone(UTC).minusMonths(MESSAGE_MONTHS).toInstant());
        Instant cutoff = now.minus(LINK_GRACE);
        int expired = links.deleteExpiredBefore(cutoff);
        int tracked = orders.deleteFinishedBeforeWithoutLink(cutoff);
        log.info(
                "Cleanup notification: outbound_messages={}, tracking_links={}, tracked_orders={}",
                sent,
                expired,
                tracked);
    }
}
