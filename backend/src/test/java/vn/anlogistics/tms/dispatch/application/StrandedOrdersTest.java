package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;

/** Đơn nào còn hàng trên xe khi huỷ chuyến (Đ-60, DEC-07). */
class StrandedOrdersTest {

    private final TripStore trips = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final WorkItemStore workItems = mock(WorkItemStore.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final StrandedOrders stranded = new StrandedOrders(
            stopStore, workItems, orders, mock(SettingsApi.class), ids, mock(ApplicationEventPublisher.class));

    private final UUID company = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final List<TripStore.TaskRow> tasks = new ArrayList<>();
    private final OrderApi.DispatchOrder first = order("DH-1");
    private final OrderApi.DispatchOrder second = order("DH-2");
    private final List<OrderApi.DispatchOrder> known = new ArrayList<>(List.of(second, first));

    @BeforeEach
    void setUp() {
        when(workItems.returnCoverage(any(), any(), any())).thenReturn(WorkItemStore.ReturnCoverage.NONE);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(stopStore.findTasks(company, trip)).thenAnswer(i -> List.copyOf(tasks));
        when(orders.dispatchViews(eq(company), any())).thenAnswer(i -> {
            var wanted = i.<Collection<UUID>>getArgument(1);
            return known.stream().filter(o -> wanted.contains(o.id())).toList();
        });
    }

    @Test
    void DEC07_nothingOnBoardBeforePickup() {
        tasks(first, StopTaskStatus.PENDING, StopTaskStatus.PENDING);

        assertThat(loaded()).isEmpty();
    }

    @Test
    void DEC07_failedPickupLeavesNothingOnBoard() {
        tasks(first, StopTaskStatus.FAILED, StopTaskStatus.PENDING);

        assertThat(loaded()).isEmpty();
    }

    @Test
    void DEC07_oneOfTwoOrdersOnBoard() {
        tasks(first, StopTaskStatus.DONE, StopTaskStatus.PENDING);
        tasks(second, StopTaskStatus.DONE, StopTaskStatus.DONE);

        assertThat(loaded()).containsExactly("DH-1");
    }

    @Test
    void DEC07_allOrdersOnBoardIncludingAFailedDelivery() {
        tasks(first, StopTaskStatus.DONE_WITH_ISSUES, StopTaskStatus.PENDING);
        tasks(second, StopTaskStatus.DONE, StopTaskStatus.FAILED);

        assertThat(loaded()).containsExactly("DH-1", "DH-2");
    }

    @Test
    void DEC07_goodsLoadedOnTheBrokenTruckCountForTheNewTrip() {
        tasks.add(task(first, 1, StopTaskStatus.PENDING));

        assertThat(loaded()).containsExactly("DH-1");
    }

    @Test
    void DEC07_goodsMovedToAReturnOrderAreNotCountedTwice() {
        tasks(first, StopTaskStatus.DONE, StopTaskStatus.FAILED);
        returned(first, false, first.points().get(1).id());
        assertThat(loaded()).isEmpty();

        returned(first, true);
        assertThat(loaded()).isEmpty();
    }

    @Test
    void DEC07_returnOrderOfOneDeliveryDoesNotHideTheOtherDelivery() {
        var order = order("DH-3", "PICKUP", "DELIVERY", "DELIVERY");
        known.add(order);
        tasks.add(task(order, 0, StopTaskStatus.DONE));
        tasks.add(task(order, 1, StopTaskStatus.FAILED));
        tasks.add(task(order, 2, StopTaskStatus.PENDING));

        returned(order, false, order.points().get(1).id());
        assertThat(loaded()).containsExactly("DH-3");

        returned(order, false, order.points().get(1).id(), order.points().get(2).id());
        assertThat(loaded()).isEmpty();
    }

    /** Đơn thêm được vào chuyến đã tạo từ trước, nên thứ tự tạo chuyến không nói hàng đang ở đâu. */
    @Test
    void DEC07_goodsFromAnEndedTripCountBesideAPickupOnThisTrip() {
        var order = twoPickups();
        for (var ended : List.of(TripStatus.CANCELLED, TripStatus.TRANSFERRED, TripStatus.COMPLETED)) {
            for (var secondPickup : List.of(StopTaskStatus.PENDING, StopTaskStatus.FAILED)) {
                tasks.clear();
                tasks.add(task(order, 1, secondPickup));
                tasks.add(task(order, 2, StopTaskStatus.PENDING));
                var elsewhere = on(UUID.randomUUID(), ended, task(order, 0, StopTaskStatus.DONE));
                var here = on(trip, TripStatus.IN_PROGRESS, tasks.getFirst());

                onTrips(order, elsewhere, here);
                assertThat(loaded()).containsExactly("DH-3");
                onTrips(order, here, elsewhere);
                assertThat(loaded()).containsExactly("DH-3");
            }
        }
    }

    @Test
    void DEC07_goodsOnARunningTripOrWithoutADeliveryHereAreNotOnThisTruck() {
        var order = twoPickups();
        var pickup = task(order, 0, StopTaskStatus.DONE);
        tasks.add(task(order, 1, StopTaskStatus.PENDING));
        var here = on(trip, TripStatus.IN_PROGRESS, tasks.getFirst());
        onTrips(order, on(UUID.randomUUID(), TripStatus.TRANSFERRED, pickup), here);
        assertThat(loaded()).isEmpty();

        tasks.add(task(order, 2, StopTaskStatus.PENDING));
        var running = on(UUID.randomUUID(), TripStatus.IN_PROGRESS, pickup);
        onTrips(order, running, here);
        assertThat(loaded()).isEmpty();
        onTrips(order, here, running);
        assertThat(loaded()).isEmpty();
    }

    @Test
    void DEC07_opensAnItemOnlyForOrdersThatCanBePlannedAgain() {
        when(orders.isOrderAssignable(company, first.id())).thenReturn(true);

        stranded.openForCancelledTrip(company, trip, first.id(), Instant.EPOCH);
        stranded.openForCancelledTrip(company, trip, second.id(), Instant.EPOCH);

        verify(workItems).openForOrder(any(), eq(company), eq(trip), eq(first.id()), any(), any());
        verify(workItems, never()).openForOrder(any(), any(), any(), eq(second.id()), any(), any());
    }

    @Test
    void BR05_aPickupPointGetsOnlyOneItemAlsoAfterARedelivery() {
        UUID point = first.points().getFirst().id();
        stranded.openForPickup(company, trip, first.id(), point, "x", Instant.EPOCH);
        when(workItems.existsForPoint(company, first.id(), point)).thenReturn(true);
        stranded.openForPickup(company, trip, first.id(), point, "x", Instant.EPOCH);

        verify(workItems).openForPoint(any(), eq(company), eq(trip), eq(first.id()), eq(point), any(), any());
    }

    private OrderApi.DispatchOrder twoPickups() {
        var order = order("DH-3", "PICKUP", "PICKUP", "DELIVERY");
        known.add(order);
        return order;
    }

    private void onTrips(OrderApi.DispatchOrder order, TripStopStore.OrderTask... inOrderOfCreation) {
        when(stopStore.findOrderTasks(company, order.id())).thenReturn(List.of(inOrderOfCreation));
    }

    private static TripStopStore.OrderTask on(UUID tripId, TripStatus status, TripStore.TaskRow task) {
        return new TripStopStore.OrderTask(tripId, status, task);
    }

    private void returned(OrderApi.DispatchOrder order, boolean wholeOrder, UUID... deliveryPoints) {
        when(workItems.returnCoverage(company, order.id(), null))
                .thenReturn(new WorkItemStore.ReturnCoverage(wholeOrder, Set.of(deliveryPoints)));
    }

    private List<String> loaded() {
        return stranded.loadedOrders(company, trip).stream()
                .map(StrandedOrders.LoadedOrder::code)
                .toList();
    }

    private void tasks(OrderApi.DispatchOrder order, StopTaskStatus pickup, StopTaskStatus delivery) {
        tasks.add(task(order, 0, pickup));
        tasks.add(task(order, 1, delivery));
    }

    private static TripStore.TaskRow task(OrderApi.DispatchOrder order, int point, StopTaskStatus status) {
        return new TripStore.TaskRow(
                UUID.randomUUID(),
                UUID.randomUUID(),
                order.id(),
                order.points().get(point).id(),
                status,
                ProofRequirements.NONE);
    }

    private static OrderApi.DispatchOrder order(String code) {
        return order(code, "PICKUP", "DELIVERY");
    }

    private static OrderApi.DispatchOrder order(String code, String... types) {
        return new OrderApi.DispatchOrder(
                UUID.randomUUID(),
                code,
                null,
                UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                IntStream.range(0, types.length)
                        .mapToObj(i -> point(i + 1, types[i]))
                        .toList(),
                List.of(),
                List.of());
    }

    private static OrderApi.DispatchPoint point(int seq, String type) {
        return new OrderApi.DispatchPoint(
                UUID.randomUUID(), seq, type, "IN_PROGRESS", null, null, null, null, null, null, null, null);
    }
}
