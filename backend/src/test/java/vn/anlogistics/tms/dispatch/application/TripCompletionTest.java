package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi.Performer;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;

/** Kết thúc chuyến khi còn điểm bị bỏ qua (Đ-60, DEC-02). */
class TripCompletionTest {

    private static final Instant NOW = Instant.parse("2026-12-23T08:00:00Z");

    private final TripStore store = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final WorkItemStore workItems = mock(WorkItemStore.class);
    private final DriverStopActions stopActions = mock(DriverStopActions.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final List<Object> published = new ArrayList<>();
    private final ApplicationEventPublisher events = published::add;
    private final TripCompletion completion = new TripCompletion(
            store,
            stopStore,
            stopActions,
            orders,
            mock(FleetApi.class),
            new StrandedOrders(stopStore, workItems, orders, mock(SettingsApi.class), ids, events),
            ids,
            Clock.fixed(NOW, ZoneOffset.UTC),
            events);

    private final UUID company = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();
    private final UUID stopId = UUID.randomUUID();
    private final Performer driver = new Performer.Driver(UUID.randomUUID());
    private final List<TripStore.TaskRow> tasks = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        var trip = new TripStore.TripRow(
                tripId,
                company,
                null,
                "CX-1",
                TripKind.OWN,
                TripStatus.IN_PROGRESS,
                null,
                null,
                null,
                driver.userId(),
                null,
                null,
                null,
                NOW.minusSeconds(3600),
                1,
                NOW,
                0);
        when(store.findById(company, tripId)).thenReturn(Optional.of(trip));
        when(store.findCarrier(company, tripId)).thenReturn(new TripStore.Carrier(null, null, null, null));
        when(stopStore.findTasks(company, tripId)).thenAnswer(i -> List.copyOf(tasks));
        when(stopActions.withLockedTrip(any(), any(), any(), any()))
                .thenAnswer(i ->
                        i.<DriverStopActions.LockedTripCallback>getArgument(3).run(trip, true));
        doAnswer(i -> {
                    tasks.replaceAll(t -> t.id().equals(i.getArgument(1)) ? with(t, StopTaskStatus.CANCELLED) : t);
                    return null;
                })
                .when(stopStore)
                .cancelTask(any(), any(), any());
        when(orders.isOrderAssignable(eq(company), any())).thenReturn(true);
    }

    @Test
    void DEC02_cancelsOnlyThePendingTaskOfASkippedStop() {
        var done = order("PICKUP", "DELIVERY");
        var waiting = order("PICKUP", "DELIVERY");
        givenOrders(done, waiting);
        skippedStop(StopStatus.SKIPPED);
        var finished = task(done, 0, StopTaskStatus.DONE);
        var pending = task(waiting, 0, StopTaskStatus.PENDING);

        completion.complete(company, driver, tripId, null, NOW);

        verify(stopStore).cancelTask(company, pending.id(), NOW);
        verify(stopStore, never()).cancelTask(company, finished.id(), NOW);
        assertThat(changes()).singleElement().satisfies(e -> {
            assertThat(e.orderId()).isEqualTo(waiting.id());
            assertThat(e.taskStatus()).isEqualTo("CANCELLED");
            assertThat(e.tripStatus()).isEqualTo("COMPLETED");
        });
        verify(workItems)
                .openForOrder(
                        any(), eq(company), eq(tripId), eq(waiting.id()), contains("xếp đơn vào chuyến mới"), any());
        verify(workItems, never()).openForOrder(any(), any(), any(), eq(done.id()), any(), any());
    }

    @Test
    void DEC02_skippedRedeliveryStillCountsAsLoadedAndTheStopStaysSkipped() {
        var redelivery = order("PICKUP", "DELIVERY");
        givenOrders(redelivery);
        skippedStop(StopStatus.SKIPPED);
        task(redelivery, 1, StopTaskStatus.PENDING);

        completion.complete(company, driver, tripId, null, NOW);

        var completed = published.stream()
                .filter(TripCompleted.class::isInstance)
                .map(TripCompleted.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(completed.loadedAtStart()).isTrue();
        assertThat(completed.stops())
                .singleElement()
                .satisfies(s -> assertThat(s.loadedAfter()).isTrue());
        verify(stopStore, never()).updateStopStatus(any(), any(), any(), any());
        verify(workItems).openForOrder(any(), any(), any(), eq(redelivery.id()), contains("hàng còn trên xe"), any());
    }

    @Test
    void DEC02_cancelledOrderGetsNoPlanAgainItem() {
        var cancelled = order("PICKUP", "DELIVERY");
        givenOrders(cancelled);
        when(orders.isOrderAssignable(company, cancelled.id())).thenReturn(false);
        skippedStop(StopStatus.SKIPPED);
        var pending = task(cancelled, 0, StopTaskStatus.PENDING);

        completion.complete(company, driver, tripId, null, NOW);

        verify(stopStore).cancelTask(company, pending.id(), NOW);
        verify(workItems, never()).openForOrder(any(), any(), any(), any(), any(), any());
    }

    @Test
    void BR14_completionWithNothingLeftOpensNoItem() {
        var done = order("PICKUP", "DELIVERY");
        givenOrders(done);
        skippedStop(StopStatus.DONE);
        task(done, 0, StopTaskStatus.DONE);

        completion.complete(company, driver, tripId, null, NOW);

        verify(stopStore, never()).cancelTask(any(), any(), any());
        verify(workItems, never()).openForOrder(any(), any(), any(), any(), any(), any());
        assertThat(changes()).isEmpty();
    }

    private List<StopTaskChanged> changes() {
        return published.stream()
                .filter(StopTaskChanged.class::isInstance)
                .map(StopTaskChanged.class::cast)
                .toList();
    }

    private void skippedStop(StopStatus status) {
        when(stopStore.findStops(company, tripId))
                .thenReturn(List.of(new TripStore.StopRow(
                        stopId,
                        tripId,
                        1,
                        null,
                        null,
                        "Kho",
                        null,
                        null,
                        null,
                        status,
                        NOW.minusSeconds(600),
                        null,
                        null,
                        NOW.minusSeconds(60),
                        null,
                        false,
                        status == StopStatus.SKIPPED ? "GATE_CLOSED" : null)));
    }

    private TripStore.TaskRow task(OrderApi.DispatchOrder order, int point, StopTaskStatus status) {
        var row = new TripStore.TaskRow(
                UUID.randomUUID(), stopId, order.id(), order.points().get(point).id(), status, ProofRequirements.NONE);
        tasks.add(row);
        return row;
    }

    private static TripStore.TaskRow with(TripStore.TaskRow t, StopTaskStatus status) {
        return new TripStore.TaskRow(t.id(), t.stopId(), t.orderId(), t.orderPointId(), status, t.proof());
    }

    private void givenOrders(OrderApi.DispatchOrder... all) {
        when(orders.dispatchViews(eq(company), any())).thenAnswer(i -> {
            var wanted = i.<java.util.Collection<UUID>>getArgument(1);
            return Arrays.stream(all).filter(o -> wanted.contains(o.id())).toList();
        });
    }

    private static OrderApi.DispatchOrder order(String... pointTypes) {
        var points = new ArrayList<OrderApi.DispatchPoint>();
        for (String type : pointTypes) {
            points.add(new OrderApi.DispatchPoint(
                    UUID.randomUUID(),
                    points.size() + 1,
                    type,
                    "IN_PROGRESS",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null));
        }
        return new OrderApi.DispatchOrder(
                UUID.randomUUID(),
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
                points,
                List.of(),
                List.of());
    }
}
