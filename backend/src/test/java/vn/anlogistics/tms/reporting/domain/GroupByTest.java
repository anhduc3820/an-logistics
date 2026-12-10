package vn.anlogistics.tms.reporting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GroupByTest {

    /** Giá trị là hợp đồng API của {@code groupBy} (tab 4 § Báo cáo, Đ-44). */
    @Test
    void rpt03_groupByValuesAreTheFourDimensions() {
        assertThat(GroupBy.values()).extracting(Enum::name).containsExactly("DAY", "VEHICLE", "DRIVER", "CUSTOMER");
    }
}
