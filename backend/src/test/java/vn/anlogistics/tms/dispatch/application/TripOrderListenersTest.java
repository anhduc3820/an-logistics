package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.events.order.OrderSplit;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;

class TripOrderListenersTest {

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final TripOrderChanges changes = mock(TripOrderChanges.class);
    private final OrderApi orders = mock(OrderApi.class);

    private final UUID company = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();

    @Test
    void replayedEventsChangeNothing() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        new OrderCancelledListener(processed, changes)
                .on(new OrderCancelled(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER", false));
        new OrderUpdatedListener(processed, orders, changes)
                .on(new OrderUpdated(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER"));
        new OrderSplitListener(processed, changes)
                .on(new OrderSplit(UUID.randomUUID(), Instant.EPOCH, company, order, List.of()));

        verifyNoInteractions(changes, orders);
    }

    @Test
    @SuppressWarnings("unchecked")
    void BR05_updateCancelsOnlyTasksOfSupersededPoints() {
        UUID current = UUID.randomUUID();
        when(processed.firstTime(any(), any())).thenReturn(true);
        var point = new OrderApi.DispatchPoint(
                current, 2, "DELIVERY", "UNPLANNED", null, null, null, null, null, null, null, null);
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
                        List.of(point),
                        List.of(),
                        List.of())));

        new OrderUpdatedListener(processed, orders, changes)
                .on(new OrderUpdated(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER"));

        ArgumentCaptor<Predicate<TripStore.TaskRow>> cancel = ArgumentCaptor.forClass(Predicate.class);
        verify(changes).apply(eq(company), eq(order), cancel.capture());
        assertThat(cancel.getValue().test(task(current))).isFalse();
        assertThat(cancel.getValue().test(task(UUID.randomUUID()))).isTrue();
    }

    private TripStore.TaskRow task(UUID pointId) {
        return new TripStore.TaskRow(
                UUID.randomUUID(), UUID.randomUUID(), order, pointId, StopTaskStatus.PENDING, ProofRequirements.NONE);
    }
}
