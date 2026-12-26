package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.IdGenerator;

class TripBillableTest {

    private final TripStore store = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final TripCompletion completion = new TripCompletion(
            store,
            stopStore,
            mock(DriverStopActions.class),
            orders,
            mock(FleetApi.class),
            mock(StrandedOrders.class),
            mock(IdGenerator.class),
            Clock.systemUTC(),
            mock(ApplicationEventPublisher.class));

    private final UUID company = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();

    private static TripStore.TaskRow cancelledTask(UUID orderId) {
        var task = mock(TripStore.TaskRow.class);
        when(task.orderId()).thenReturn(orderId);
        when(task.status()).thenReturn(StopTaskStatus.CANCELLED);
        return task;
    }

    private static OrderApi.BillingView view(UUID orderId, boolean lateCancel) {
        return new OrderApi.BillingView(orderId, null, null, null, null, false, lateCancel, List.of());
    }

    @Test
    void BR04_lateCancelledOrderKeepsItsFactsAndEarlyCancelledOrderDoesNot() {
        UUID late = UUID.randomUUID();
        UUID early = UUID.randomUUID();
        when(store.findById(company, trip)).thenReturn(Optional.of(mock(TripStore.TripRow.class)));
        var tasks = List.of(cancelledTask(late), cancelledTask(early));
        when(stopStore.findTasks(company, trip)).thenReturn(tasks);
        when(orders.billingViews(company, List.of(late, early)))
                .thenReturn(List.of(view(late, true), view(early, false)));

        var billable = completion.billable(company, trip).orElseThrow();

        assertThat(billable.orders())
                .extracting(DispatchApi.BillableOrder::orderId)
                .containsExactly(late);
    }
}
