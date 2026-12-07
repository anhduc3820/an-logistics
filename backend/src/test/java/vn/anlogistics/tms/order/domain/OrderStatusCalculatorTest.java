package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.OrderStatusCalculator.OrderPointSnapshot;

class OrderStatusCalculatorTest {

    private static OrderPointSnapshot p(int seq, OrderPointType type, OrderPointStatus status) {
        return new OrderPointSnapshot(seq, type, 1, status, null);
    }

    private static OrderPointSnapshot retry(int seq, int attempt, OrderPointStatus status) {
        return new OrderPointSnapshot(seq, OrderPointType.DELIVERY, attempt, status, null);
    }

    private static OrderStatus compute(OrderPointSnapshot... points) {
        return OrderStatusCalculator.compute(false, List.of(points));
    }

    @Test
    void cancelledWinsOverEverything() {
        var points = List.of(p(1, OrderPointType.PICKUP, OrderPointStatus.DONE));

        assertThat(OrderStatusCalculator.compute(true, points)).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void noPointInTripIsUnassigned() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.UNPLANNED),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.UNPLANNED)))
                .isEqualTo(OrderStatus.UNASSIGNED);
    }

    @Test
    void rescheduledDeliveryNotYetInTripIsRescheduled() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        new OrderPointSnapshot(
                                2, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED, FailureParty.CUSTOMER),
                        retry(2, 2, OrderPointStatus.UNPLANNED)))
                .isEqualTo(OrderStatus.RESCHEDULED);
    }

    @Test
    void plannedTripNotStartedIsAssigned() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.PLANNED),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.PLANNED)))
                .isEqualTo(OrderStatus.ASSIGNED);
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.PLANNED),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.UNPLANNED)))
                .isEqualTo(OrderStatus.ASSIGNED);
    }

    @Test
    void openPickupIsPickingUp() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.IN_PROGRESS),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS)))
                .isEqualTo(OrderStatus.PICKING_UP);
    }

    @Test
    void pickedUpButNothingDeliveredIsInTransit() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS),
                        p(3, OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS)))
                .isEqualTo(OrderStatus.IN_TRANSIT);
    }

    @Test
    void oneDeliveryDoneOneOpenIsPartiallyDone() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.DONE),
                        p(3, OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS)))
                .isEqualTo(OrderStatus.PARTIALLY_DONE);
    }

    @Test
    void allDeliveriesFailedIsFailed() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.FAILED)))
                .isEqualTo(OrderStatus.FAILED);
    }

    @Test
    void allFinishedWithIssueIsDoneWithIssues() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.DONE),
                        p(3, OrderPointType.DELIVERY, OrderPointStatus.DONE_WITH_ISSUES)))
                .isEqualTo(OrderStatus.DONE_WITH_ISSUES);
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.DONE),
                        p(3, OrderPointType.DELIVERY, OrderPointStatus.FAILED)))
                .isEqualTo(OrderStatus.DONE_WITH_ISSUES);
    }

    @Test
    void allDoneIsDone() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.DONE)))
                .isEqualTo(OrderStatus.DONE);
    }

    @Test
    void rescheduledAttemptSupersedesFailedOneWhenDone() {
        assertThat(compute(
                        p(1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(2, OrderPointType.DELIVERY, OrderPointStatus.FAILED),
                        retry(2, 2, OrderPointStatus.DONE)))
                .isEqualTo(OrderStatus.DONE);
    }

    @Test
    void parentStatusFollowsChildren() {
        assertThat(OrderStatusCalculator.computeParentStatus(List.of(OrderStatus.DONE, OrderStatus.DONE)))
                .contains(OrderStatus.DONE);
        assertThat(OrderStatusCalculator.computeParentStatus(List.of(OrderStatus.DONE, OrderStatus.FAILED)))
                .contains(OrderStatus.DONE_WITH_ISSUES);
        assertThat(OrderStatusCalculator.computeParentStatus(List.of(OrderStatus.DONE, OrderStatus.IN_TRANSIT)))
                .contains(OrderStatus.PARTIALLY_DONE);
        assertThat(OrderStatusCalculator.computeParentStatus(List.of(OrderStatus.DONE, OrderStatus.CANCELLED)))
                .contains(OrderStatus.DONE);
        assertThat(OrderStatusCalculator.computeParentStatus(List.of(OrderStatus.CANCELLED)))
                .isEmpty();
        assertThat(OrderStatusCalculator.computeParentStatus(List.of(OrderStatus.UNASSIGNED, OrderStatus.ASSIGNED)))
                .isEmpty();
    }
}
