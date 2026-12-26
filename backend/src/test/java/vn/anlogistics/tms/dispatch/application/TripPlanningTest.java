package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;

/** Đ-63 (DEC-08): không xếp việc giao khi chưa lấy được hàng. */
class TripPlanningTest {

    private final TripStore store = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final TripPlanning planning = new TripPlanning(
            stopStore,
            orders,
            mock(MasterdataApi.class),
            mock(IdGenerator.class),
            mock(ApplicationEventPublisher.class));
    private final UUID company = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();

    @Test
    void DEC08_deliveryOfAFailedPickupCannotBePlanned() {
        given(point(1, "PICKUP", "FAILED"), point(2, "DELIVERY", "UNPLANNED"));

        assertThatThrownBy(() -> planning.select(company, List.of(order)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void DEC08_newPickupAttemptIsPlannedTogetherWithTheDelivery() {
        given(point(1, "PICKUP", "UNPLANNED"), point(2, "DELIVERY", "UNPLANNED"));

        assertThat(planning.select(company, List.of(order)).candidates()).hasSize(2);
    }

    @Test
    void DEC08_goodsOfAnotherPickupCanStillBeDelivered() {
        given(point(1, "PICKUP", "DONE"), point(2, "PICKUP", "FAILED"), point(3, "DELIVERY", "UNPLANNED"));

        assertThat(planning.select(company, List.of(order)).candidates()).hasSize(1);
    }

    @Test
    void BR04_dispatchNamesEveryCancelledOrder() {
        var cancelled = new OrderApi.LockedOrder(order, "DH-1", true);
        when(orders.lockForPlanning(company, List.of(order))).thenReturn(List.of(cancelled));

        assertThatThrownBy(() -> planning.requireActiveOrders(company, List.of(task())))
                .isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
                    assertThat(e.details())
                            .containsExactly(new FieldViolation("orderIds", "ORDER_CANCELLED", "Đơn DH-1 đã huỷ"));
                });
    }

    @Test
    void BR04_dispatchAcceptsActiveOrders() {
        when(orders.lockForPlanning(company, List.of(order)))
                .thenReturn(List.of(new OrderApi.LockedOrder(order, "DH-1", false)));

        assertThatCode(() -> planning.requireActiveOrders(company, List.of(task())))
                .doesNotThrowAnyException();
    }

    private TripStore.TaskRow task() {
        return new TripStore.TaskRow(
                UUID.randomUUID(),
                UUID.randomUUID(),
                order,
                UUID.randomUUID(),
                StopTaskStatus.PENDING,
                ProofRequirements.NONE);
    }

    private void given(OrderApi.DispatchPoint... points) {
        when(orders.isOrderAssignable(company, order)).thenReturn(true);
        when(stopStore.pointsWithActiveTask(eq(company), any())).thenReturn(Set.of());
        when(orders.dispatchViews(company, List.of(order)))
                .thenReturn(List.of(new OrderApi.DispatchOrder(
                        order,
                        "DH-1",
                        null,
                        UUID.randomUUID(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        List.of(points),
                        List.of(),
                        List.of())));
    }

    private static OrderApi.DispatchPoint point(int seq, String type, String status) {
        return new OrderApi.DispatchPoint(
                UUID.randomUUID(), seq, type, status, null, null, null, null, null, null, null, null);
    }
}
