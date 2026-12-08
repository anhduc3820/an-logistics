package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

class TripLoadTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void BR07_peakCountsSecondPickupBeforeFirstDelivery() {
        var peak = TripLoad.peak(
                List.of(pickup(1, a), pickup(2, b), delivery(3, a), delivery(4, b)),
                Map.of(a, kg("3000"), b, kg("2500")));

        assertThat(peak.weightKg()).isEqualByComparingTo("5500");
    }

    @Test
    void BR07_unloadBeforeNextPickupLowersPeak() {
        var peak = TripLoad.peak(
                List.of(pickup(1, a), delivery(2, a), pickup(3, b), delivery(4, b)),
                Map.of(a, kg("3000"), b, kg("2500")));

        assertThat(peak.weightKg()).isEqualByComparingTo("3000");
    }

    @Test
    void BR07_sameStopUnloadsBeforeLoading() {
        var peak = TripLoad.peak(
                List.of(pickup(1, a), delivery(2, a), pickup(2, b), delivery(3, b)),
                Map.of(a, kg("3000"), b, kg("2500")));

        assertThat(peak.weightKg()).isEqualByComparingTo("3000");
    }

    @Test
    void BR07_orderWithTwoDeliveriesStaysUntilTheLast() {
        var peak = TripLoad.peak(
                List.of(pickup(1, a), delivery(2, a), pickup(3, b), delivery(4, a), delivery(5, b)),
                Map.of(a, kg("3000"), b, kg("2500")));

        assertThat(peak.weightKg()).isEqualByComparingTo("5500");
    }

    @Test
    void BR07_orderWithoutPickupInTripIsOnBoardFromStart() {
        var peak = TripLoad.peak(
                List.of(pickup(1, b), delivery(2, a), delivery(3, b)), Map.of(a, kg("3000"), b, kg("2500")));

        assertThat(peak.weightKg()).isEqualByComparingTo("5500");
    }

    @Test
    void BR07_deliveryPlannedBeforePickupNeverUnloads() {
        var peak = TripLoad.peak(
                List.of(delivery(1, a), pickup(2, a), pickup(3, b)), Map.of(a, kg("3000"), b, kg("2500")));

        assertThat(peak.weightKg()).isEqualByComparingTo("5500");
    }

    @Test
    void BR07_missingFiguresCountAsZero() {
        var peak = TripLoad.peak(List.of(pickup(1, a), pickup(2, b)), Map.of(a, new TripLoad.Cargo(null, null, null)));

        assertThat(peak).isEqualTo(new TripLoad(BigDecimal.ZERO, BigDecimal.ZERO, 0));
    }

    @Test
    void BR07_tracksVolumeAndPalletsSeparately() {
        var peak = TripLoad.peak(
                List.of(pickup(1, a), delivery(2, a), pickup(3, b)),
                Map.of(
                        a, new TripLoad.Cargo(new BigDecimal("100"), new BigDecimal("9.5"), 2),
                        b, new TripLoad.Cargo(new BigDecimal("900"), new BigDecimal("1.0"), 8)));

        assertThat(peak.weightKg()).isEqualByComparingTo("900");
        assertThat(peak.volumeM3()).isEqualByComparingTo("9.5");
        assertThat(peak.pallets()).isEqualTo(8);
    }

    @Property
    void BR07_peakBetweenHeaviestOrderAndTotal(@ForAll("trips") List<int[]> orders) {
        var visits = new ArrayList<TripLoad.Visit>();
        var cargo = new java.util.HashMap<UUID, TripLoad.Cargo>();
        for (int i = 0; i < orders.size(); i++) {
            var order = orders.get(i);
            var id = new UUID(0, i);
            cargo.put(id, kg(String.valueOf(order[0])));
            visits.add(pickup(order[1], id));
            visits.add(delivery(order[2], id));
        }
        int heaviest = orders.stream().mapToInt(o -> o[0]).max().orElse(0);
        int total = orders.stream().collect(Collectors.summingInt(o -> o[0]));

        var peak = TripLoad.peak(visits, cargo).weightKg().intValueExact();

        assertThat(peak).isBetween(heaviest, total);
    }

    @Provide
    Arbitrary<List<int[]>> trips() {
        Arbitrary<Integer> seq = Arbitraries.integers().between(1, 12);
        return net.jqwik.api.Combinators.combine(Arbitraries.integers().between(0, 5000), seq, seq)
                .as((kg, from, to) -> new int[] {kg, from, to})
                .list()
                .ofMaxSize(8);
    }

    private static TripLoad.Cargo kg(String weight) {
        return new TripLoad.Cargo(new BigDecimal(weight), null, null);
    }

    @Test
    void BR07_failedDeliveryKeepsGoodsOnBoard() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        var cargo = Map.of(
                first, new TripLoad.Cargo(BigDecimal.valueOf(1000), null, null),
                second, new TripLoad.Cargo(BigDecimal.valueOf(500), null, null));

        var peak = TripLoad.peak(
                List.of(
                        pickup(1, first),
                        new TripLoad.Visit(2, first, false, true),
                        pickup(3, second),
                        delivery(4, second)),
                cargo);

        assertThat(peak.weightKg()).isEqualByComparingTo("1500");
    }

    private static TripLoad.Visit pickup(int seq, UUID orderId) {
        return new TripLoad.Visit(seq, orderId, true);
    }

    private static TripLoad.Visit delivery(int seq, UUID orderId) {
        return new TripLoad.Visit(seq, orderId, false);
    }
}
