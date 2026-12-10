package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BillableFactsCalculatorTest {

    private static final Instant START = Instant.parse("2026-12-10T15:00:00Z");

    private final UUID order = UUID.randomUUID();
    private final UUID stop = UUID.randomUUID();
    private final UUID point = UUID.randomUUID();

    private BillableFactsCalculator.Trip trip(String endKm, BillableFactsCalculator.Order... orders) {
        return new BillableFactsCalculator.Trip(
                new BigDecimal("1000"),
                endKm == null ? null : new BigDecimal(endKm),
                null,
                START,
                START.plusSeconds(3 * 3600),
                List.of(new BillableFactsCalculator.Stop(
                        stop,
                        START.plusSeconds(600),
                        START.plusSeconds(1200),
                        null,
                        List.of(new BillableFactsCalculator.Task(order, point, START.plusSeconds(1290))))),
                List.of(orders));
    }

    private static BillableFactsCalculator.Distance device(String km) {
        return new BillableFactsCalculator.Distance(km == null ? null : new BigDecimal(km), null, null);
    }

    private static BillableFactsCalculator.Fact fact(
            List<BillableFactsCalculator.Fact> facts, String type, UUID orderId) {
        return facts.stream()
                .filter(f -> f.type().equals(type) && Objects.equals(f.orderId(), orderId))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void BR14_flagsDeviationOver15Pct() {
        var facts = BillableFactsCalculator.calculate(trip("1116"), device("100"), 15);

        assertThat(fact(facts, "TOTAL_KM", null).flags()).containsExactly("odometer_anomaly");
        assertThat(BillableFactsCalculator.isAnomaly(facts)).isTrue();
    }

    @Test
    void BR14_noFlagWithinThreshold() {
        var facts = BillableFactsCalculator.calculate(trip("1115"), device("100"), 15);

        assertThat(fact(facts, "TOTAL_KM", null).number()).isEqualByComparingTo("115");
        assertThat(BillableFactsCalculator.isAnomaly(facts)).isFalse();
    }

    @Test
    void BR14_brokenOdometerUsesDeviceKm() {
        var facts = BillableFactsCalculator.calculate(trip(null), device("98.5"), 15);

        assertThat(fact(facts, "TOTAL_KM", null).number()).isEqualByComparingTo("98.5");
        assertThat(fact(facts, "TOTAL_KM", null).flags()).containsExactly("odometer_from_device");
    }

    @Test
    void missingDistanceLeavesKmEmptyWithFlag() {
        var facts = BillableFactsCalculator.calculate(trip(null), device(null), 15);

        assertThat(fact(facts, "TOTAL_KM", null).number()).isNull();
        assertThat(fact(facts, "LOADED_KM", null).number()).isNull();
        assertThat(fact(facts, "EMPTY_KM", null).flags()).containsExactly("distance_unavailable");
    }

    @Test
    void recordsStopTimesAndDefaultHandler() {
        var facts = BillableFactsCalculator.calculate(trip("1100"), device(null), 15);

        assertThat(fact(facts, "WAIT_MIN", null).number()).isEqualByComparingTo("10");
        assertThat(fact(facts, "HANDLING_MIN", null).number()).isEqualByComparingTo("1.5");
        assertThat(fact(facts, "HANDLED_BY", null).text()).isEqualTo("WAREHOUSE");
    }

    @Test
    void countsVietnamMidnights() {
        // 22:00 đến 01:00 giờ Việt Nam
        var facts = BillableFactsCalculator.calculate(trip("1100"), device(null), 15);

        assertThat(fact(facts, "OVERNIGHT_COUNT", null).number()).isEqualByComparingTo("1");
    }

    @Test
    void recordsOrderFacts() {
        var input = new BillableFactsCalculator.Order(
                order, new BigDecimal("500"), null, 12, null, true, true, Map.of(point, "CUSTOMER"));

        var facts = BillableFactsCalculator.calculate(trip("1100", input), device(null), 15);

        assertThat(fact(facts, "WEIGHT_KG", order).number()).isEqualByComparingTo("500");
        assertThat(fact(facts, "PACKAGES", order).number()).isEqualByComparingTo("12");
        assertThat(fact(facts, "RETURN", order).number()).isEqualByComparingTo("1");
        assertThat(fact(facts, "LATE_CANCEL", order).number()).isEqualByComparingTo("100");
        assertThat(fact(facts, "REDELIVERY_COUNT", order).text()).isEqualTo("CUSTOMER");
        assertThat(fact(facts, "STOP_COUNT", order).number()).isEqualByComparingTo("1");
        assertThat(facts).noneMatch(f -> f.type().equals("VOLUME_M3"));
    }
}
