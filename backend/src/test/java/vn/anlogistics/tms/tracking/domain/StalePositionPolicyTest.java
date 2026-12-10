package vn.anlogistics.tms.tracking.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.tracking.domain.StalePositionPolicy.Decision;

class StalePositionPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");
    private static final Duration LIMIT = Duration.ofMinutes(10);
    private static final Instant STARTED = NOW.minus(Duration.ofHours(1));

    @Test
    void freshPositionRaisesNothing() {
        assertThat(StalePositionPolicy.decide(STARTED, NOW.minusSeconds(540), null, LIMIT, NOW))
                .isEqualTo(Decision.NONE);
    }

    @Test
    void notifiesOncePerOutageAndClearsWhenSignalReturns() {
        Instant old = NOW.minusSeconds(660);
        assertThat(StalePositionPolicy.decide(STARTED, old, null, LIMIT, NOW)).isEqualTo(Decision.NOTIFY);
        assertThat(StalePositionPolicy.decide(STARTED, old, NOW, LIMIT, NOW)).isEqualTo(Decision.NONE);
        assertThat(StalePositionPolicy.decide(STARTED, NOW, NOW, LIMIT, NOW)).isEqualTo(Decision.CLEAR);
    }

    @Test
    void countsFromTripStartWhenThereIsNoNewerPosition() {
        assertThat(StalePositionPolicy.decide(NOW.minusSeconds(60), STARTED, null, LIMIT, NOW))
                .isEqualTo(Decision.NONE);
        assertThat(StalePositionPolicy.decide(STARTED, null, null, LIMIT, NOW)).isEqualTo(Decision.NOTIFY);
    }
}
