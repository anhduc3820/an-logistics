package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

/** ORD-06, BR-31, BR-32: hàm lịch lặp không sinh ngoài hiệu lực, không trùng, đúng thứ, bỏ ngày bỏ qua. */
class RecurrenceSchedulePropertyTest {

    private static final LocalDate BASE = LocalDate.of(2026, 12, 1);

    record Case(RecurrenceSchedule schedule, LocalDate from, LocalDate to) {}

    @Provide
    Arbitrary<Case> cases() {
        Arbitrary<LocalDate> day = Arbitraries.integers().between(-20, 60).map(BASE::plusDays);
        Arbitrary<Set<Integer>> weekdays =
                Arbitraries.integers().between(1, 7).set().ofMinSize(1).ofMaxSize(7);
        Arbitrary<Set<LocalDate>> skips = day.set().ofMaxSize(10);
        Arbitrary<LocalDate> validTo = day.injectNull(0.3);
        return Combinators.combine(weekdays, day, validTo, skips, day, day)
                .as((w, vf, vt, sk, a, b) -> new Case(
                        new RecurrenceSchedule(w, vf, vt != null && vt.isBefore(vf) ? vf : vt, sk),
                        a.isBefore(b) ? a : b,
                        a.isBefore(b) ? b : a));
    }

    @Property
    void BR32_neverOutsideValidityRangeOrRequestedWindow(@ForAll("cases") Case c) {
        var dates = c.schedule().pickupDates(c.from(), c.to());
        for (LocalDate d : dates) {
            assertThat(d).isBetween(c.from(), c.to());
            assertThat(d).isAfterOrEqualTo(c.schedule().validFrom());
            if (c.schedule().validTo() != null) {
                assertThat(d).isBeforeOrEqualTo(c.schedule().validTo());
            }
        }
    }

    @Property
    void BR31_noDuplicateAndAscending(@ForAll("cases") Case c) {
        var dates = c.schedule().pickupDates(c.from(), c.to());
        assertThat(new HashSet<>(dates)).hasSameSizeAs(dates);
        assertThat(dates).isSorted();
    }

    @Property
    void BR32_onlyChosenWeekdaysAndNeverSkipDates(@ForAll("cases") Case c) {
        for (LocalDate d : c.schedule().pickupDates(c.from(), c.to())) {
            assertThat(c.schedule().weekdays()).contains(d.getDayOfWeek().getValue());
            assertThat(c.schedule().skipDates()).doesNotContain(d);
        }
    }

    @Test
    void BR32_returnsEveryMatchingDayInsideRange() {
        // 2026-12-14 là Thứ Hai; lặp Thứ Hai và Thứ Tư, bỏ 16/12.
        var schedule = new RecurrenceSchedule(
                Set.of(1, 3),
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 28),
                Set.of(LocalDate.of(2026, 12, 16)));
        assertThat(schedule.pickupDates(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 31)))
                .isEqualTo(List.of(
                        LocalDate.of(2026, 12, 14),
                        LocalDate.of(2026, 12, 21),
                        LocalDate.of(2026, 12, 23),
                        LocalDate.of(2026, 12, 28)));
    }

    @Test
    void BR32_emptyWhenRangeBeforeValidFrom() {
        var schedule = new RecurrenceSchedule(Set.of(1, 2, 3, 4, 5, 6, 7), LocalDate.of(2026, 12, 20), null, Set.of());
        assertThat(schedule.pickupDates(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 19)))
                .isEmpty();
    }
}
