package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.OrderSplitPolicy.Quantities;
import vn.anlogistics.tms.order.domain.OrderStatusCalculator.OrderPointSnapshot;
import vn.anlogistics.tms.shared.FieldViolation;

class OrderPoliciesTest {

    private static Quantities q(String kg, String m3, Integer packages, Integer pallets) {
        return new Quantities(
                kg == null ? null : new BigDecimal(kg), m3 == null ? null : new BigDecimal(m3), packages, pallets);
    }

    private static OrderPointSnapshot p(OrderPointType type, OrderPointStatus status) {
        return new OrderPointSnapshot(type == OrderPointType.PICKUP ? 1 : 2, type, 1, status, null);
    }

    @Test
    void BR05_allowsReschedulingUnplannedOrFailedPoint() {
        assertThat(OrderLifecyclePolicy.canReschedulePoint(OrderPointType.DELIVERY, OrderPointStatus.UNPLANNED, true))
                .isTrue();
        assertThat(OrderLifecyclePolicy.canReschedulePoint(OrderPointType.DELIVERY, OrderPointStatus.FAILED, true))
                .isTrue();
    }

    @Test
    void BR05_rejectsReschedulingPointOnATripOrFinished() {
        for (var status : List.of(
                OrderPointStatus.PLANNED,
                OrderPointStatus.IN_PROGRESS,
                OrderPointStatus.DONE,
                OrderPointStatus.DONE_WITH_ISSUES,
                OrderPointStatus.CANCELLED)) {
            assertThat(OrderLifecyclePolicy.canReschedulePoint(OrderPointType.DELIVERY, status, true))
                    .as(status.name())
                    .isFalse();
        }
    }

    @Test
    void BR03_allowsSplitWithinParent() {
        var parent = q("1000.00", "10.000", 100, 4);

        var violations = OrderSplitPolicy.check(
                parent, List.of(), List.of(q("400.00", "4.000", 40, 2), q("600.00", "6.000", 60, 2)));

        assertThat(violations).isEmpty();
    }

    @Test
    void BR03_blocksSplitExceedingParent() {
        var parent = q("1000.00", "10.000", 100, 4);

        var violations = OrderSplitPolicy.check(
                parent, List.of(q("700.00", "1.000", 10, 1)), List.of(q("300.01", "9.001", 91, 4)));

        assertThat(violations.stream().map(FieldViolation::code))
                .containsExactlyInAnyOrder(
                        "WEIGHT_EXCEEDS_PARENT",
                        "VOLUME_EXCEEDS_PARENT",
                        "PACKAGES_EXCEEDS_PARENT",
                        "PALLETS_EXCEEDS_PARENT");
    }

    @Test
    void BR03_usesExactDecimalArithmetic() {
        // 0.1 + 0.2 = 0.3 chính xác với BigDecimal (với double sẽ lệch)
        var violations = OrderSplitPolicy.check(
                q("0.30", null, null, null),
                List.of(),
                List.of(q("0.10", null, null, null), q("0.20", null, null, null)));

        assertThat(violations).isEmpty();
    }

    @Test
    void BR03_parentWithoutTotalsIsUnbounded() {
        assertThat(OrderSplitPolicy.check(
                        q(null, null, null, null), List.of(), List.of(q("999999", "9999", 99999, 99))))
                .isEmpty();
    }

    @Test
    void BR04_normalCancelBeforeTripStart() {
        var points = List.of(
                p(OrderPointType.PICKUP, OrderPointStatus.PLANNED),
                p(OrderPointType.DELIVERY, OrderPointStatus.PLANNED));

        assertThat(OrderLifecyclePolicy.isLateCancel(points)).isFalse();
        assertThat(OrderLifecyclePolicy.canCancel(OrderStatus.ASSIGNED, false)).isTrue();
    }

    @Test
    void BR04_lateCancelWhenPickupStartedOrDone() {
        assertThat(OrderLifecyclePolicy.isLateCancel(List.of(
                        p(OrderPointType.PICKUP, OrderPointStatus.IN_PROGRESS),
                        p(OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS))))
                .isTrue();
        assertThat(OrderLifecyclePolicy.isLateCancel(List.of(
                        p(OrderPointType.PICKUP, OrderPointStatus.DONE),
                        p(OrderPointType.DELIVERY, OrderPointStatus.PLANNED))))
                .isTrue();
    }

    @Test
    void BR04_cannotCancelFinishedOrSplitParent() {
        assertThat(OrderLifecyclePolicy.canCancel(OrderStatus.DONE, false)).isFalse();
        assertThat(OrderLifecyclePolicy.canCancel(OrderStatus.CANCELLED, false)).isFalse();
        assertThat(OrderLifecyclePolicy.canCancel(OrderStatus.UNASSIGNED, true)).isFalse();
    }

    @Test
    void BR05_canRescheduleUnlessDoneCancelledOrSplit() {
        assertThat(OrderLifecyclePolicy.canReschedule(OrderStatus.IN_TRANSIT, false))
                .isTrue();
        assertThat(OrderLifecyclePolicy.canReschedule(OrderStatus.FAILED, false))
                .isTrue();
        assertThat(OrderLifecyclePolicy.canReschedule(OrderStatus.DONE, false)).isFalse();
        assertThat(OrderLifecyclePolicy.canReschedule(OrderStatus.CANCELLED, false))
                .isFalse();
        assertThat(OrderLifecyclePolicy.canReschedule(OrderStatus.UNASSIGNED, true))
                .isFalse();
    }
}
