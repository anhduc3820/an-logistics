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
    private final vn.anlogistics.tms.dispatch.infrastructure.TripStore trips =
            mock(vn.anlogistics.tms.dispatch.infrastructure.TripStore.class);
    private final vn.anlogistics.tms.dispatch.infrastructure.TripStopStore stopStore =
            mock(vn.anlogistics.tms.dispatch.infrastructure.TripStopStore.class);
    private final vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore workItems =
            mock(vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore.class);
    private final ReturnCargo cargo = mock(ReturnCargo.class);
    private final vn.anlogistics.tms.settings.SettingsApi settings =
            mock(vn.anlogistics.tms.settings.SettingsApi.class);
    private final vn.anlogistics.tms.shared.IdGenerator ids = mock(vn.anlogistics.tms.shared.IdGenerator.class);

    private final UUID company = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();

    @Test
    void replayedEventsChangeNothing() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        new OrderCancelledListener(
                        processed,
                        changes,
                        trips,
                        stopStore,
                        workItems,
                        cargo,
                        settings,
                        ids,
                        java.time.Clock.systemUTC(),
                        mock(org.springframework.context.ApplicationEventPublisher.class))
                .on(new OrderCancelled(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER", false));
        new OrderUpdatedListener(processed, orders, changes)
                .on(new OrderUpdated(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER", "DH-1", List.of()));
        new OrderSplitListener(processed, changes)
                .on(new OrderSplit(UUID.randomUUID(), Instant.EPOCH, company, order, List.of()));

        verifyNoInteractions(changes, orders);
    }

    @Test
    void BR04_lateCancelAfterPickupOffersReturn() {
        UUID trip = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(ids.newId()).thenReturn(item);
        UUID loadedTrip = UUID.randomUUID();
        when(stopStore.openTripsOfOrder(company, order)).thenReturn(List.of(loadedTrip, trip));
        when(cargo.lateCancel(company, order)).thenReturn(List.of(new ReturnCargo.LateCancel(trip, loadedTrip)));
        when(settings.get(company, vn.anlogistics.tms.settings.SettingKey.DISPATCH_RETURN_AUTO_ATTACH))
                .thenReturn(false);
        var listener = new OrderCancelledListener(
                processed,
                changes,
                trips,
                stopStore,
                workItems,
                cargo,
                settings,
                ids,
                java.time.Clock.systemUTC(),
                mock(org.springframework.context.ApplicationEventPublisher.class));

        listener.on(new OrderCancelled(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER", true));

        org.mockito.Mockito.verify(workItems)
                .openForOrder(
                        org.mockito.ArgumentMatchers.eq(item),
                        org.mockito.ArgumentMatchers.eq(company),
                        org.mockito.ArgumentMatchers.eq(trip),
                        org.mockito.ArgumentMatchers.eq(order),
                        any(),
                        any());
        org.mockito.Mockito.verifyNoMoreInteractions(workItems);
        // khoá mọi chuyến liên quan theo thứ tự mã trước khi huỷ việc
        var inOrder = org.mockito.Mockito.inOrder(trips, changes);
        for (UUID id : java.util.stream.Stream.of(trip, loadedTrip).sorted().toList()) {
            inOrder.verify(trips).findByIdForUpdate(company, id);
        }
        inOrder.verify(changes).apply(eq(company), eq(order), any());
    }

    /** Hàng của một đơn trên hai xe: mỗi xe một việc, tiêu đề nói rõ chuyến vì danh sách không có cột chuyến. */
    @Test
    void BR04_lateCancelWithGoodsOnTwoTrucksOpensOneItemPerTruck() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(stopStore.openTripsOfOrder(company, order)).thenReturn(List.of(first));
        when(settings.get(company, vn.anlogistics.tms.settings.SettingKey.DISPATCH_RETURN_AUTO_ATTACH))
                .thenReturn(false);
        when(cargo.lateCancel(company, order))
                .thenReturn(
                        List.of(new ReturnCargo.LateCancel(first, first), new ReturnCargo.LateCancel(second, second)));
        for (var trip : java.util.Map.of(first, "CH-1", second, "CH-2").entrySet()) {
            var row = mock(vn.anlogistics.tms.dispatch.infrastructure.TripStore.TripRow.class);
            when(row.code()).thenReturn(trip.getValue());
            when(trips.findByIdForUpdate(company, trip.getKey())).thenReturn(java.util.Optional.of(row));
        }

        new OrderCancelledListener(
                        processed,
                        changes,
                        trips,
                        stopStore,
                        workItems,
                        cargo,
                        settings,
                        ids,
                        java.time.Clock.systemUTC(),
                        mock(org.springframework.context.ApplicationEventPublisher.class))
                .on(new OrderCancelled(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER", true));

        var inOrder = org.mockito.Mockito.inOrder(trips, changes);
        for (UUID id : java.util.stream.Stream.of(first, second).sorted().toList()) {
            inOrder.verify(trips).findByIdForUpdate(company, id);
        }
        inOrder.verify(changes).apply(eq(company), eq(order), any());
        for (var trip : java.util.Map.of(first, "CH-1", second, "CH-2").entrySet()) {
            org.mockito.Mockito.verify(workItems)
                    .openForOrder(
                            any(),
                            eq(company),
                            eq(trip.getKey()),
                            eq(order),
                            org.mockito.ArgumentMatchers.matches(
                                    "Đơn huỷ khi hàng đã lên xe, cần xử lý.*" + trip.getValue() + ".*thủ công"),
                            any());
        }
        org.mockito.Mockito.verifyNoMoreInteractions(workItems);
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
                .on(new OrderUpdated(UUID.randomUUID(), Instant.EPOCH, company, order, "OTHER", "DH-1", List.of()));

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
