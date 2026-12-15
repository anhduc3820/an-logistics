package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PalletCountsTest {

    @Test
    void BR33_acceptsNonNegativeIntegers() {
        assertThat(PalletCounts.count(0)).isEqualTo(0);
        assertThat(PalletCounts.count(12L)).isEqualTo(12);
        assertThat(PalletCounts.count(7.0)).isEqualTo(7);
    }

    @Test
    void BR33_treatsInvalidAsMissing() {
        assertThat(PalletCounts.count(-1)).isNull();
        assertThat(PalletCounts.count(1.5)).isNull();
        assertThat(PalletCounts.count("3")).isNull();
        assertThat(PalletCounts.count(null)).isNull();
        assertThat(PalletCounts.count(Long.MAX_VALUE)).isNull();
    }
}
