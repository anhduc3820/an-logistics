package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.dispatch.domain.StopPlanner.Candidate;
import vn.anlogistics.tms.dispatch.domain.StopPlanner.PlannedStop;

/** Gộp và sắp điểm khi tạo chuyến (Đ-37 mục 11). */
class StopPlannerTest {

    private static final UUID ORDER_A = UUID.randomUUID();
    private static final UUID ORDER_B = UUID.randomUUID();

    private static Candidate pickup(UUID order, UUID location) {
        return new Candidate(order, UUID.randomUUID(), true, location);
    }

    private static Candidate delivery(UUID order, UUID location) {
        return new Candidate(order, UUID.randomUUID(), false, location);
    }

    /** Ví dụ tab 2: hai đơn cùng lấy ở một kho, giao hai đại lý → 3 điểm dừng. */
    @Test
    void ordersSharingAWarehouseGetOnePickupStop() {
        UUID warehouse = UUID.randomUUID();
        var pickupA = pickup(ORDER_A, warehouse);
        var pickupB = pickup(ORDER_B, warehouse);
        var deliveryA = delivery(ORDER_A, UUID.randomUUID());
        var deliveryB = delivery(ORDER_B, UUID.randomUUID());

        var stops = StopPlanner.plan(List.of(pickupA, deliveryA, pickupB, deliveryB));

        assertThat(stops)
                .extracting(PlannedStop::tasks)
                .containsExactly(List.of(pickupA, pickupB), List.of(deliveryA), List.of(deliveryB));
    }

    @Test
    void manualAddressesAreNeverMerged() {
        var first = pickup(ORDER_A, null);
        var second = pickup(ORDER_B, null);

        assertThat(StopPlanner.plan(List.of(first, second)))
                .extracting(PlannedStop::tasks)
                .containsExactly(List.of(first), List.of(second));
    }

    @Test
    void pickupAndDeliveryAtTheSameLocationStaySeparate() {
        UUID location = UUID.randomUUID();
        var pickup = pickup(ORDER_A, location);
        var delivery = delivery(ORDER_B, location);

        assertThat(StopPlanner.plan(List.of(delivery, pickup)))
                .extracting(PlannedStop::tasks)
                .containsExactly(List.of(pickup), List.of(delivery));
    }
}
