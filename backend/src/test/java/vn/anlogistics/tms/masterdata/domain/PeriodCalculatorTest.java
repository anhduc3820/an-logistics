package vn.anlogistics.tms.masterdata.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Kiểm thử tính chất jqwik cho PeriodCalculator (MDM-05, BR-23, P05-T03). */
class PeriodCalculatorTest {

    @Provide
    Arbitrary<LocalDate> dates() {
        return Arbitraries.longs()
                .between(
                        LocalDate.of(2020, 1, 1).toEpochDay(),
                        LocalDate.of(2035, 12, 31).toEpochDay())
                .map(LocalDate::ofEpochDay);
    }

    @Property(tries = 120)
    void BR23_consecutivePeriodsHaveNoGapsOrOverlaps(
            @ForAll("dates") LocalDate date, @ForAll PeriodType type, @ForAll @IntRange(min = 1, max = 28) int rawDay) {
        int anchor = type == PeriodType.WEEK ? ((rawDay - 1) % 7) + 1 : rawDay;
        var periods = PeriodCalculator.nextPeriods(date, type, anchor, 6);
        assertThat(periods).hasSize(6);
        assertThat(date)
                .isBetween(periods.getFirst().start(), periods.getFirst().end());
        for (int i = 1; i < periods.size(); i++) {
            assertThat(periods.get(i).start())
                    .isEqualTo(periods.get(i - 1).end().plusDays(1));
            assertThat(periods.get(i).end()).isAfterOrEqualTo(periods.get(i).start());
        }
    }

    @Test
    void BR23_monthAnchor26EndsOn25AndHandlesLeapYearFebruary() {
        var cut26 = PeriodCalculator.periodContaining(LocalDate.of(2026, 2, 10), PeriodType.MONTH, 26);
        assertThat(cut26.start()).isEqualTo(LocalDate.of(2026, 1, 26));
        assertThat(cut26.end()).isEqualTo(LocalDate.of(2026, 2, 25));

        var leapFeb = PeriodCalculator.periodContaining(LocalDate.of(2024, 2, 20), PeriodType.SEMI_MONTH, 1);
        assertThat(leapFeb.start()).isEqualTo(LocalDate.of(2024, 2, 16));
        assertThat(leapFeb.end()).isEqualTo(LocalDate.of(2024, 2, 29));

        var nonLeapFeb = PeriodCalculator.periodContaining(LocalDate.of(2025, 2, 20), PeriodType.SEMI_MONTH, 1);
        assertThat(nonLeapFeb.end()).isEqualTo(LocalDate.of(2025, 2, 28));
    }

    @Test
    void validatesEnumsAndAnchorBounds() {
        assertThat(PeriodType.parse("SEMI_MONTH")).isEqualTo(PeriodType.SEMI_MONTH);
        assertThat(AssignmentRule.parse("PAPERWORK_RECEIVED")).isEqualTo(AssignmentRule.PAPERWORK_RECEIVED);
        assertThatThrownBy(() -> PeriodType.parse("BAD"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> AssignmentRule.parse("BAD"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> PeriodCalculator.validateAnchorDay(PeriodType.MONTH, 29))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> PeriodCalculator.validateAnchorDay(PeriodType.WEEK, 8))
                .isInstanceOf(BusinessRuleViolation.class);
    }
}
