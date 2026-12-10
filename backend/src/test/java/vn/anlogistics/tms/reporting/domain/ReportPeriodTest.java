package vn.anlogistics.tms.reporting.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

class ReportPeriodTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);

    @Test
    void rpt03_missingDatesMeanCurrentMonthToDate() {
        var period = ReportPeriod.of(null, null, TODAY);

        assertThat(period.from()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(period.to()).isEqualTo(TODAY);
        assertThat(period.days()).isEqualTo(11);
    }

    @Test
    void rpt03_allowsAFullLeapYear() {
        assertThat(new ReportPeriod(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31)).days())
                .isEqualTo(366);
    }

    @Test
    void rpt03_rejectsReversedOrTooLongRange() {
        assertThatThrownBy(() -> new ReportPeriod(TODAY, TODAY.minusDays(1))).isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> new ReportPeriod(TODAY.minusDays(366), TODAY))
                .isInstanceOf(BusinessRuleViolation.class);
    }
}
