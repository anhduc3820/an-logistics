package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReturnCargoPolicyTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    private static ReturnCargoPolicy.Line line(UUID item, String expected, String actual) {
        return new ReturnCargoPolicy.Line(item, new BigDecimal(expected), new BigDecimal(actual));
    }

    @Test
    void BR06_goodsStayOnBoardAfterFailedPartialRejectOrShortDelivery() {
        assertThat(ReturnCargoPolicy.goodsOnBoard("DELIVERY", null)).isTrue();
        assertThat(ReturnCargoPolicy.goodsOnBoard("DELIVERY", "PARTIAL_REJECT")).isTrue();
        assertThat(ReturnCargoPolicy.goodsOnBoard("DELIVERY", "SHORT")).isTrue();
    }

    @Test
    void BR06_noGoodsOnBoardForPickupOrOtherIssues() {
        assertThat(ReturnCargoPolicy.goodsOnBoard("PICKUP", null)).isFalse();
        assertThat(ReturnCargoPolicy.goodsOnBoard("PICKUP", "SHORT")).isFalse();
        assertThat(ReturnCargoPolicy.goodsOnBoard("DELIVERY", "DAMAGED")).isFalse();
        assertThat(ReturnCargoPolicy.goodsOnBoard("DELIVERY", "OVER")).isFalse();
    }

    @Test
    void BR06_attachReturnUsesShortfallQty() {
        var quantities = ReturnCargoPolicy.shortfall(List.of(line(A, "10", "7"), line(B, "5", "5")));
        assertThat(quantities).containsOnlyKeys(A);
        assertThat(quantities.get(A)).isEqualByComparingTo("3");
    }

    @Test
    void BR06_wholeLoadIsPlannedMinusPickupShortfall() {
        var quantities = ReturnCargoPolicy.loaded(
                Map.of(A, new BigDecimal("10"), B, new BigDecimal("4")),
                List.of(line(A, "10", "8"), line(B, "4", "5")));
        assertThat(quantities.get(A)).isEqualByComparingTo("8");
        assertThat(quantities.get(B)).isEqualByComparingTo("5");
    }

    @Test
    void BR06_nothingLeftWhenPickupWasZero() {
        assertThat(ReturnCargoPolicy.loaded(Map.of(A, BigDecimal.ONE), List.of(line(A, "1", "0"))))
                .isEmpty();
    }
}
