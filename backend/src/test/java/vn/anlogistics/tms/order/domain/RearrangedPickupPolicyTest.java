package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.RearrangedPickupPolicy.LatestPoint;
import vn.anlogistics.tms.order.domain.RearrangedPickupPolicy.Stranded;

/** BR-05, Đ-63: điểm lấy hẹn lại khi việc giao cuối của đơn kết thúc. */
class RearrangedPickupPolicyTest {

    private static final UUID TRIP = UUID.randomUUID();
    private static final UUID OTHER_TRIP = UUID.randomUUID();
    private static final UUID PICKUP = UUID.randomUUID();

    @Test
    void BR05_pickupThatNoTripHasStartedIsCancelled() {
        assertThat(after(pickup(2, OrderPointStatus.UNPLANNED, null))).containsExactly(new Stranded(PICKUP, true));
        assertThat(after(pickup(2, OrderPointStatus.PLANNED, OTHER_TRIP))).containsExactly(new Stranded(PICKUP, true));
    }

    @Test
    void BR05_pickupOnARunningTripIsReportedButNotCancelled() {
        assertThat(after(pickup(2, OrderPointStatus.IN_PROGRESS, OTHER_TRIP)))
                .containsExactly(new Stranded(PICKUP, false));
        // chuyến vừa giao xong thì chắc chắn đã chạy: PLANNED chỉ là bản chép chưa kịp cập nhật
        assertThat(after(pickup(2, OrderPointStatus.PLANNED, TRIP))).containsExactly(new Stranded(PICKUP, false));
    }

    @Test
    void BR05_goodsLoadedOnAnotherTripAreReported() {
        assertThat(after(pickup(2, OrderPointStatus.DONE, OTHER_TRIP))).containsExactly(new Stranded(PICKUP, false));
        assertThat(after(pickup(2, OrderPointStatus.DONE_WITH_ISSUES, OTHER_TRIP)))
                .containsExactly(new Stranded(PICKUP, false));
    }

    @Test
    void BR05_pickupDoneOnTheSameTripNeedsNothing() {
        assertThat(after(pickup(2, OrderPointStatus.DONE, TRIP))).isEmpty();
    }

    @Test
    void BR05_failedOrCancelledOrFirstPickupNeedsNothing() {
        assertThat(after(pickup(2, OrderPointStatus.FAILED, OTHER_TRIP))).isEmpty();
        assertThat(after(pickup(2, OrderPointStatus.CANCELLED, null))).isEmpty();
        assertThat(after(pickup(1, OrderPointStatus.UNPLANNED, null))).isEmpty();
    }

    /** Đơn thất bại cũng là kết thúc: điểm lấy hẹn lại không giữ đơn mở. */
    @Test
    void BR05_failedLastDeliveryEndsThePickupToo() {
        var failed = delivery(OrderPointStatus.FAILED);
        assertThat(RearrangedPickupPolicy.afterDelivery(
                        List.of(pickup(2, OrderPointStatus.UNPLANNED, null), failed), TRIP))
                .containsExactly(new Stranded(PICKUP, true));
        assertThat(RearrangedPickupPolicy.afterDelivery(
                        List.of(pickup(2, OrderPointStatus.DONE, OTHER_TRIP), failed), TRIP))
                .containsExactly(new Stranded(PICKUP, false));
    }

    @Test
    void BR05_anotherDeliveryStillOpenNeedsNothing() {
        assertThat(RearrangedPickupPolicy.afterDelivery(
                        List.of(
                                pickup(2, OrderPointStatus.UNPLANNED, null),
                                delivery(OrderPointStatus.DONE),
                                delivery(OrderPointStatus.UNPLANNED)),
                        TRIP))
                .isEmpty();
    }

    private static List<Stranded> after(LatestPoint pickup) {
        return RearrangedPickupPolicy.afterDelivery(List.of(pickup, delivery(OrderPointStatus.DONE)), TRIP);
    }

    private static LatestPoint pickup(int attempt, OrderPointStatus status, UUID tripId) {
        return new LatestPoint(PICKUP, OrderPointType.PICKUP, attempt, status, tripId);
    }

    private static LatestPoint delivery(OrderPointStatus status) {
        return new LatestPoint(UUID.randomUUID(), OrderPointType.DELIVERY, 1, status, TRIP);
    }
}
