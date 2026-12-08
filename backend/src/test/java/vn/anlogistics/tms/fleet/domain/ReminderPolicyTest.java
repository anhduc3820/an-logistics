package vn.anlogistics.tms.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReminderPolicyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    private static final List<Integer> DAYS = List.of(30, 15, 7);

    @Test
    void BR21_remindsAt30_15_7Days() {
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(31), DAYS, null)).isEmpty();
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(30), DAYS, null)).hasValue(30);
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(15), DAYS, 30)).hasValue(15);
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(7), DAYS, 15)).hasValue(7);
    }

    @Test
    void BR21_noDuplicateReminder() {
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(29), DAYS, 30)).isEmpty();
        assertThat(ReminderPolicy.due(TODAY, TODAY, DAYS, 7)).isEmpty();
        assertThat(ReminderPolicy.due(TODAY, TODAY.minusDays(3), DAYS, 0)).isEmpty();
    }

    @Test
    void BR21_catchesUpOnceAfterMissedDays() {
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(5), DAYS, null)).hasValue(7);
        assertThat(ReminderPolicy.due(TODAY, TODAY.plusDays(4), DAYS, 7)).isEmpty();
    }

    @Test
    void BR21_expiredAfterExpiryDay() {
        assertThat(ReminderPolicy.due(TODAY, TODAY, DAYS, null)).hasValue(7);
        assertThat(ReminderPolicy.due(TODAY, TODAY.minusDays(1), DAYS, 7)).hasValue(0);
    }
}
