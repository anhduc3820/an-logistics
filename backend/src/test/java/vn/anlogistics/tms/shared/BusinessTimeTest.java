package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class BusinessTimeTest {

    private static final LocalTime CUTOFF = LocalTime.of(4, 0);

    @Test
    void BR23_businessDateChangesAtCutoff() {
        assertThat(BusinessTime.businessDate(Instant.parse("2026-12-10T20:59:59Z"), CUTOFF))
                .isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(BusinessTime.businessDate(Instant.parse("2026-12-10T21:00:00Z"), CUTOFF))
                .isEqualTo(LocalDate.of(2026, 12, 11));
    }

    @Test
    void BR23_midnightCutoffKeepsCalendarDay() {
        assertThat(BusinessTime.businessDate(Instant.parse("2026-12-10T17:00:00Z"), LocalTime.MIDNIGHT))
                .isEqualTo(LocalDate.of(2026, 12, 11));
    }
}
