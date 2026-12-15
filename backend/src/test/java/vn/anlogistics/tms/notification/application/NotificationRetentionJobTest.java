package vn.anlogistics.tms.notification.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;

/** Việc dọn 03:00: tin giữ 12 tháng, đường dẫn hết hạn quá 90 ngày thì xoá cùng bản chiếu (Đ-47). */
class NotificationRetentionJobTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final OutboundMessageStore messages = mock(OutboundMessageStore.class);
    private final TrackingLinkStore links = mock(TrackingLinkStore.class);
    private final TrackedOrderStore orders = mock(TrackedOrderStore.class);

    @Test
    void PLT07_cleanupUsesTwelveMonthsAndNinetyDays() {
        new NotificationRetentionJob(messages, links, orders, Clock.fixed(NOW, ZoneOffset.UTC)).cleanup();

        verify(messages).deleteCreatedBefore(Instant.parse("2025-12-15T03:00:00Z"));
        Instant ninety = Instant.parse("2026-09-16T03:00:00Z");
        verify(links).deleteExpiredBefore(ninety);
        verify(orders).deleteFinishedBeforeWithoutLink(ninety);
    }
}
