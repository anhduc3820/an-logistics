package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CargoOnBoardTest {

    private final UUID order = UUID.randomUUID();
    private final UUID pickup = UUID.randomUUID();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    @Test
    void loadedBetweenPickupAndDelivery() {
        var after = CargoOnBoard.after(
                List.of(
                        List.of(new CargoOnBoard.Done(order, pickup, true)),
                        List.of(new CargoOnBoard.Done(order, first, false))),
                Map.of(order, new CargoOnBoard.Cargo(Set.of(first), new BigDecimal("500"))),
                Set.of());

        assertThat(after).extracting(CargoOnBoard.After::loaded).containsExactly(true, false);
        assertThat(after.getFirst().weightKg()).isEqualByComparingTo("500");
        assertThat(after.getLast().weightKg()).isEqualByComparingTo("0");
    }

    @Test
    void unknownWeightStillCountsAsLoaded() {
        var after = CargoOnBoard.after(
                List.of(List.of(new CargoOnBoard.Done(order, pickup, true))),
                Map.of(order, new CargoOnBoard.Cargo(Set.of(first), null)),
                Set.of());

        assertThat(after.getFirst().loaded()).isTrue();
        assertThat(after.getFirst().weightKg()).isNull();
    }

    @Test
    void staysLoadedUntilEveryDeliveryIsDone() {
        var after = CargoOnBoard.after(
                List.of(
                        List.of(new CargoOnBoard.Done(order, pickup, true)),
                        List.of(new CargoOnBoard.Done(order, first, false)),
                        List.of(),
                        List.of(new CargoOnBoard.Done(order, second, false))),
                Map.of(order, new CargoOnBoard.Cargo(Set.of(first, second), BigDecimal.TEN)),
                Set.of());

        assertThat(after).extracting(CargoOnBoard.After::loaded).containsExactly(true, true, true, false);
        assertThat(after.get(1).weightKg()).isNull();
    }

    @Test
    void cargoPickedUpOnAnotherTripIsOnBoardFromTheStart() {
        var after = CargoOnBoard.after(
                List.of(List.of(), List.of(new CargoOnBoard.Done(order, first, false))),
                Map.of(order, new CargoOnBoard.Cargo(Set.of(first), BigDecimal.TEN)),
                Set.of(order));

        assertThat(after).extracting(CargoOnBoard.After::loaded).containsExactly(true, false);
        assertThat(after.getFirst().weightKg()).isEqualByComparingTo("10");
    }

    @Test
    void remainingNamesTheOrdersWithUndeliveredGoods() {
        UUID delivered = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        var orders = Map.of(
                order, new CargoOnBoard.Cargo(Set.of(first, second), null),
                delivered, new CargoOnBoard.Cargo(Set.of(other), null));

        assertThat(CargoOnBoard.remaining(
                        List.of(
                                new CargoOnBoard.Done(order, pickup, true),
                                new CargoOnBoard.Done(order, first, false),
                                new CargoOnBoard.Done(delivered, other, false)),
                        orders,
                        Set.of(delivered)))
                .isEqualTo(Map.of(order, Set.of(second)));
        assertThat(CargoOnBoard.remaining(List.of(), orders, Set.of())).isEmpty();
    }
}
