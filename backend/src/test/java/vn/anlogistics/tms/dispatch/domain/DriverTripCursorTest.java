package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

class DriverTripCursorTest {

    private final Instant asked = Instant.parse("2026-12-07T08:00:00Z");
    private final DriverTripCursor cursor =
            DriverTripCursor.parse(DriverTripCursor.at(asked).value());

    @Test
    void returnsChangesCommittedLateWithinTheOverlap() {
        assertThat(cursor.covers(asked.minus(Duration.ofMinutes(1)))).isTrue();
        assertThat(cursor.covers(asked.plusSeconds(30))).isTrue();
    }

    @Test
    void skipsChangesOlderThanTheOverlap() {
        assertThat(cursor.covers(asked.minus(Duration.ofMinutes(3)))).isFalse();
    }

    @Test
    void rejectsUnreadableCursor() {
        assertThatThrownBy(() -> DriverTripCursor.parse("hom-qua")).isInstanceOf(BusinessRuleViolation.class);
    }
}
