package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StopIssuePolicyTest {

    @ParameterizedTest
    @CsvSource({
        "NOT_READY,PICKUP",
        "SHORT,PICKUP",
        "OVER,PICKUP",
        "WRONG_GOODS,PICKUP",
        "SHORT,DELIVERY",
        "OVER,DELIVERY",
        "DAMAGED,DELIVERY",
        "PARTIAL_REJECT,DELIVERY"
    })
    void BR13_allowsIssueTypeOfPointType(String issueType, String taskType) {
        assertThat(StopIssuePolicy.isValidIssueType(issueType, taskType)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "DAMAGED,PICKUP",
        "PARTIAL_REJECT,PICKUP",
        "NOT_READY,DELIVERY",
        "WRONG_GOODS,DELIVERY",
        "LOST,DELIVERY",
        "SHORT,UNKNOWN"
    })
    void BR13_rejectsIssueTypeInvalidForPointType(String issueType, String taskType) {
        assertThat(StopIssuePolicy.isValidIssueType(issueType, taskType)).isFalse();
    }

    @Test
    void BR13_recordsQuantitiesPerOrderItem() {
        UUID item = UUID.randomUUID();
        var parsed = StopIssuePolicy.parseItems(List.of(
                Map.of("orderItemId", item.toString(), "expectedQty", 10, "actualQty", "8.5"),
                Map.of("expectedQty", 3, "actualQty", 0)));
        assertThat(parsed).hasValueSatisfying(items -> {
            assertThat(items).hasSize(2);
            assertThat(items.getFirst().orderItemId()).isEqualTo(item);
            assertThat(items.getFirst().expectedQty()).isEqualByComparingTo(BigDecimal.TEN);
            assertThat(items.getFirst().actualQty()).isEqualByComparingTo("8.5");
            assertThat(items.get(1).orderItemId()).isNull();
        });
    }

    @Test
    void BR13_quantitiesAreOptional() {
        assertThat(StopIssuePolicy.parseItems(null)).hasValue(List.of());
    }

    @Test
    void BR13_rejectsInvalidQuantities() {
        assertThat(StopIssuePolicy.parseItems("abc")).isEmpty();
        assertThat(StopIssuePolicy.parseItems(List.of(Map.of("actualQty", 1)))).isEmpty();
        assertThat(StopIssuePolicy.parseItems(List.of(Map.of("expectedQty", 1))))
                .isEmpty();
        assertThat(StopIssuePolicy.parseItems(List.of(Map.of("expectedQty", 1, "actualQty", -1))))
                .isEmpty();
        assertThat(StopIssuePolicy.parseItems(List.of(Map.of("expectedQty", 1, "actualQty", "1.2345"))))
                .isEmpty();
        assertThat(StopIssuePolicy.parseItems(List.of(Map.of("expectedQty", 1, "actualQty", 1, "orderItemId", "x"))))
                .isEmpty();
    }
}
