package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Giờ nhập bù là giờ cũ, không phải đồng hồ máy lệch (BR-17, BR-18, Đ-42). */
class BackfillClockSkewTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    void BR18_backfillSkipsClockSkewFlag() {
        assertThat(ClockSkewPolicy.isSkewed(NOW.minus(Duration.ofDays(2)), NOW, ClockSkewPolicy.NO_CHECK))
                .isFalse();
        assertThat(ClockSkewPolicy.isSkewed(NOW.minus(Duration.ofDays(2)), NOW, 10))
                .isTrue();
    }
}
