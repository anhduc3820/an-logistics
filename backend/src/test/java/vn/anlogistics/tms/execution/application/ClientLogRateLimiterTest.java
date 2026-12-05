package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClientLogRateLimiterTest {

    @Test
    void allowsTenRequestsPerMinuteThenRejectsUntilWindowSlides() {
        var limiter = new ClientLogRateLimiter();
        UUID deviceId = UUID.randomUUID();
        Instant start = Instant.parse("2026-12-06T03:00:00Z");

        for (int i = 0; i < ClientLogRateLimiter.MAX_REQUESTS_PER_MINUTE; i++) {
            assertThat(limiter.tryAcquire(deviceId, start.plusSeconds(i))).isTrue();
        }
        assertThat(limiter.tryAcquire(deviceId, start.plusSeconds(30))).isFalse();
        assertThat(limiter.tryAcquire(deviceId, start.plusSeconds(61))).isTrue();
    }
}
