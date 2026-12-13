package vn.anlogistics.tms.reporting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RatioTest {

    @Test
    void rpt03_percentRoundsToOneDecimal() {
        assertThat(Ratio.of(2, 3).percent()).isEqualByComparingTo("66.7");
    }

    @Test
    void rpt03_zeroDenominatorHasNoPercent() {
        assertThat(Ratio.of(0, 0).percent()).isNull();
    }
}
