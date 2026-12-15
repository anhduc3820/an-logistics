package vn.anlogistics.tms.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;

/** Khi nào gửi và gửi cho ai (PLT-07, Đ-47, Đ-54). */
class MessagePolicyTest {

    private static final Instant T = Instant.parse("2026-12-15T01:00:00Z");
    private final UUID p1 = UUID.randomUUID();
    private final UUID p2 = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    private TrackedOrder order(String type) {
        return TrackedOrder.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "DH-1",
                type,
                List.of(
                        Point.planned(p1, "PICKUP", 1, null, null, null),
                        Point.planned(p2, "PICKUP", 2, null, null, null),
                        Point.planned(d, "DELIVERY", 3, null, null, null)));
    }

    @Test
    void PLT07_firstPickupIsAnnounced() {
        assertThat(MessagePolicy.announcesPickup(order("STANDARD"), p1)).isTrue();
    }

    @Test
    void PLT07_secondPickupOfSameOrderIsNotAnnounced() {
        var afterFirst = order("STANDARD").withPointCompleted(p1, "DONE", T, T, List.of());

        assertThat(MessagePolicy.announcesPickup(afterFirst, p2)).isFalse();
    }

    @Test
    void PLT07_returnOrderPickupNotSent() {
        assertThat(MessagePolicy.announcesPickup(order("RETURN"), p1)).isFalse();
    }

    @Test
    void PLT07_deliveryPointIsNotAPickup() {
        assertThat(MessagePolicy.announcesPickup(order("STANDARD"), d)).isFalse();
        assertThat(MessagePolicy.announcesPickup(order("STANDARD"), UUID.randomUUID()))
                .isFalse();
    }

    @Test
    void PLT07_finalStatusSelectsMessage() {
        assertThat(MessageKind.forOrderStatus("DONE")).contains(MessageKind.DELIVERED);
        assertThat(MessageKind.forOrderStatus("DONE_WITH_ISSUES")).contains(MessageKind.DELIVERED);
        assertThat(MessageKind.forOrderStatus("FAILED")).contains(MessageKind.DELIVERY_FAILED);
        assertThat(MessageKind.forOrderStatus("CANCELLED")).isEmpty();
        assertThat(MessageKind.forOrderStatus("IN_TRANSIT")).isEmpty();
    }

    @Test
    void PLT07_disabledCustomerGetsNothing() {
        var off = new CustomerNotificationSettings(
                UUID.randomUUID(), UUID.randomUUID(), false, List.of("a@b.vn"), Set.of(MessageKind.DELIVERED));

        assertThat(off.emailRecipients(MessageKind.DELIVERED)).isEmpty();
    }

    @Test
    void PLT07_eventNotSelectedGetsNothing() {
        var on = new CustomerNotificationSettings(
                UUID.randomUUID(), UUID.randomUUID(), true, List.of("a@b.vn"), Set.of(MessageKind.DELIVERED));

        assertThat(on.emailRecipients(MessageKind.PICKED_UP)).isEmpty();
        assertThat(on.emailRecipients(MessageKind.DELIVERED)).containsExactly("a@b.vn");
    }

    @Test
    void PLT07_emailIsMaskedForLogs() {
        assertThat(EmailMask.mask("nguyen.van@example.com")).isEqualTo("n***@example.com");
        assertThat(EmailMask.mask("khong-co-a-cong")).isEqualTo("***");
        assertThat(EmailMask.mask("@x.vn")).isEqualTo("***");
    }
}
