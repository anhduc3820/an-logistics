package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** BR-29: lúc báo điều phối (Đ-74). */
class TripAlertPolicyTest {

    private static final Instant START = Instant.parse("2026-12-26T01:00:00Z");
    private static final Instant SENT_EARLY = START.minus(Duration.ofHours(12));

    /** TC-302-U1 */
    @Test
    void BR29_notAcceptedFromSixtyMinutesBeforeTheStart() {
        assertThat(notAccepted(SENT_EARLY, minutes(-61))).isFalse();
        assertThat(notAccepted(SENT_EARLY, minutes(-60))).isTrue();
        assertThat(notAccepted(SENT_EARLY, minutes(-59))).isTrue();
    }

    @Test
    void BR29_tripSentShortlyBeforeTheStartGetsTimeToBeSeenFirst() {
        Instant sent = minutes(-20);
        assertThat(notAccepted(sent, minutes(-6))).isFalse();
        assertThat(notAccepted(sent, minutes(-5))).isTrue();
        assertThat(TripAlertPolicy.notStarted(START, minutes(10), 15, 15, minutes(24)))
                .isFalse();
        assertThat(TripAlertPolicy.notStarted(START, minutes(10), 15, 15, minutes(25)))
                .isTrue();
    }

    @Test
    void BR29_notStartedFromFifteenMinutesAfterTheStart() {
        assertThat(TripAlertPolicy.notStarted(START, SENT_EARLY, 15, 15, minutes(14)))
                .isFalse();
        assertThat(TripAlertPolicy.notStarted(START, SENT_EARLY, 15, 15, minutes(15)))
                .isTrue();
    }

    /** TC-303-U1: khung giờ qua nửa đêm, không có khung giờ, nhiều đơn ở một điểm. */
    @Test
    void BR29_stopIsLateWhenLessThanThirtyMinutesOfTheEarliestWindowAreLeft() {
        Instant afterMidnight = Instant.parse("2026-12-26T17:10:00Z"); // 00:10 ngày 27 giờ Việt Nam
        var windows = Arrays.asList(afterMidnight.plus(Duration.ofHours(3)), null, afterMidnight);

        assertThat(TripAlertPolicy.stopLate(windows, 30, afterMidnight.minus(Duration.ofMinutes(30))))
                .isFalse();
        assertThat(TripAlertPolicy.stopLate(windows, 30, afterMidnight.minus(Duration.ofMinutes(29))))
                .isTrue();
        assertThat(TripAlertPolicy.stopLate(windows, 30, afterMidnight.plus(Duration.ofHours(1))))
                .isTrue();
        assertThat(TripAlertPolicy.stopLate(windows, 0, afterMidnight)).isFalse();
        assertThat(TripAlertPolicy.stopLate(Arrays.asList(null, null), 30, afterMidnight))
                .isFalse();
        assertThat(TripAlertPolicy.stopLate(List.of(), 30, afterMidnight)).isFalse();
    }

    private static boolean notAccepted(Instant sent, Instant now) {
        return TripAlertPolicy.notAccepted(START, sent, 60, 15, now);
    }

    private static Instant minutes(int fromStart) {
        return START.plus(Duration.ofMinutes(fromStart));
    }
}
