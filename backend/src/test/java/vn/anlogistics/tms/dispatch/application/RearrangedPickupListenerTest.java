package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.RearrangedPickupStranded;

/** BR-05, Đ-63: điểm lấy hẹn lại không còn nơi giao. */
class RearrangedPickupListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-23T03:00:00Z");

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final TripStore trips = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final TripOrderChanges changes = mock(TripOrderChanges.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final StrandedOrders stranded = mock(StrandedOrders.class);
    private final RearrangedPickupListener listener = new RearrangedPickupListener(
            processed, stopStore, changes, orders, stranded, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID company = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();
    private final UUID deliveryTrip = UUID.randomUUID();
    private final UUID pickupTrip = UUID.randomUUID();
    private final UUID pickupPoint = UUID.randomUUID();
    private final UUID deliveryPoint = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        var pickup = new OrderApi.DispatchPoint(
                pickupPoint, 2, "PICKUP", "PLANNED", null, null, null, null, null, null, null, null);
        var delivery = new OrderApi.DispatchPoint(
                deliveryPoint, 3, "DELIVERY", "DONE", null, null, null, null, null, null, null, null);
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
                        List.of(pickup, delivery),
                        List.of(),
                        List.of())));
    }

    @Test
    void BR05_cancelsOnlyTheTaskOfThatPointAndOpensOneItem() {
        var waiting = task(pickupTrip, pickupPoint, StopTaskStatus.PENDING, null);
        given(waiting, task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));

        listener.on(event(true));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Predicate<TripStore.TaskRow>> which = ArgumentCaptor.forClass(Predicate.class);
        verify(changes).applyToTrip(eq(company), eq(pickupTrip), eq(order), which.capture(), eq(NOW));
        assertThat(which.getValue().test(waiting.task())).isTrue();
        assertThat(which.getValue()
                        .test(task(pickupTrip, deliveryPoint, StopTaskStatus.PENDING, null)
                                .task()))
                .isFalse();
        verify(stranded)
                .openForPickup(company, pickupTrip, order, pickupPoint, RearrangedPickupListener.NOT_PICKED_UP, NOW);
    }

    @Test
    void BR05_unplannedPickupOpensTheItemOnTheTripOfTheLastDelivery() {
        given(task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));

        listener.on(event(true));

        verifyNoInteractions(changes);
        verify(stranded)
                .openForPickup(company, deliveryTrip, order, pickupPoint, RearrangedPickupListener.NOT_PICKED_UP, NOW);
    }

    @Test
    void BR05_taskDoneBeforeTheCancellationArrivesStaysDone() {
        given(
                task(pickupTrip, pickupPoint, StopTaskStatus.DONE, NOW),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));

        listener.on(event(true));

        verifyNoInteractions(changes);
        verify(stranded)
                .openForPickup(company, pickupTrip, order, pickupPoint, RearrangedPickupListener.MAYBE_LOADED, NOW);
    }

    @Test
    void BR05_loadedOnATripWithoutADeliveryOpensOneItem() {
        given(
                task(pickupTrip, pickupPoint, StopTaskStatus.DONE, NOW),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));

        listener.on(event(false));

        verifyNoInteractions(changes);
        verify(stranded)
                .openForPickup(company, pickupTrip, order, pickupPoint, RearrangedPickupListener.MAYBE_LOADED, NOW);
    }

    /** Lấy lại rồi chuyển chuyến, hoặc giao ngay trên chuyến đó: hàng đã đi cùng việc giao. */
    @Test
    void BR05_goodsThatTravelledWithTheDeliveryNeedNothing() {
        given(
                task(pickupTrip, pickupPoint, StopTaskStatus.DONE, NOW.minusSeconds(60)),
                task(pickupTrip, deliveryPoint, StopTaskStatus.TRANSFERRED, null),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));
        listener.on(event(false));

        given(
                task(deliveryTrip, pickupPoint, StopTaskStatus.DONE, NOW.minusSeconds(60)),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));
        listener.on(event(false));

        verify(stranded, never()).openForPickup(any(), any(), any(), any(), any(), any());
    }

    @Test
    void BR05_pickedUpAfterTheLastDeliveryOfTheSameTripIsReported() {
        given(
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW.minusSeconds(60)),
                task(deliveryTrip, pickupPoint, StopTaskStatus.DONE, NOW));

        listener.on(event(false));

        verify(stranded)
                .openForPickup(company, deliveryTrip, order, pickupPoint, RearrangedPickupListener.MAYBE_LOADED, NOW);
    }

    /** Giao thất bại thì đơn chưa giao xong: việc cần xử lý không được nói ngược lại. */
    @Test
    void BR05_failedDeliveryIsNamedAsFailed() {
        given(task(deliveryTrip, deliveryPoint, StopTaskStatus.FAILED, NOW));
        listener.on(event(true, true));
        verify(stranded)
                .openForPickup(
                        company,
                        deliveryTrip,
                        order,
                        pickupPoint,
                        RearrangedPickupListener.NOT_PICKED_UP_DELIVERY_FAILED,
                        NOW);

        given(
                task(pickupTrip, pickupPoint, StopTaskStatus.DONE, NOW),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.FAILED, NOW));
        listener.on(event(false, true));
        verify(stranded)
                .openForPickup(
                        company,
                        pickupTrip,
                        order,
                        pickupPoint,
                        RearrangedPickupListener.MAYBE_LOADED_DELIVERY_FAILED,
                        NOW);
    }

    /** Điểm từng xếp ở chuyến khác rồi bị gỡ, sau đó vào chuyến tạo trước: chỉ việc còn hiệu lực mới tính. */
    @Test
    void BR05_anOldCancelledTaskDoesNotHideTheActiveOne() {
        var removed = task(UUID.randomUUID(), pickupPoint, StopTaskStatus.CANCELLED, null);
        var delivered = task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW);
        var waiting = task(pickupTrip, pickupPoint, StopTaskStatus.PENDING, null);
        var cancelled = new TripStopStore.OrderTask(
                pickupTrip,
                TripStatus.DRAFT,
                new TripStore.TaskRow(
                        waiting.task().id(),
                        waiting.task().stopId(),
                        order,
                        pickupPoint,
                        StopTaskStatus.CANCELLED,
                        ProofRequirements.NONE));
        when(stopStore.findOrderTasks(company, order))
                .thenReturn(List.of(waiting, removed, delivered), List.of(cancelled, removed, delivered));
        listener.on(event(true));
        verify(changes).applyToTrip(eq(company), eq(pickupTrip), eq(order), any(), eq(NOW));
        verify(stranded)
                .openForPickup(company, pickupTrip, order, pickupPoint, RearrangedPickupListener.NOT_PICKED_UP, NOW);

        given(task(pickupTrip, pickupPoint, StopTaskStatus.DONE, NOW), removed, delivered);
        listener.on(event(true));
        verify(stranded)
                .openForPickup(company, pickupTrip, order, pickupPoint, RearrangedPickupListener.MAYBE_LOADED, NOW);
    }

    @Test
    void BR05_repeatedEventChangesNothing() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        listener.on(event(true));

        verifyNoInteractions(changes, stranded);
    }

    /** Việc giao bị gỡ khỏi chuyến nháp trước khi lấy hàng không chở phần hàng này đi đâu cả (TC-203-U10). */
    @Test
    void BR05_aDeliveryRemovedBeforeTheLoadingDoesNotHideTheGoods() {
        var loadedAt = NOW.minusSeconds(60);
        given(
                cancelledTask(pickupTrip, deliveryPoint, loadedAt.minusSeconds(600)),
                changed(task(pickupTrip, pickupPoint, StopTaskStatus.DONE, loadedAt), loadedAt),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));
        listener.on(event(false));
        verify(stranded)
                .openForPickup(company, pickupTrip, order, pickupPoint, RearrangedPickupListener.MAYBE_LOADED, NOW);
    }

    @Test
    void BR05_aDeliveryRemovedAfterTheLoadingTookTheGoodsAlong() {
        var loadedAt = NOW.minusSeconds(60);
        given(
                cancelledTask(pickupTrip, deliveryPoint, loadedAt.plusSeconds(10)),
                changed(task(pickupTrip, pickupPoint, StopTaskStatus.DONE, loadedAt), loadedAt),
                task(deliveryTrip, deliveryPoint, StopTaskStatus.DONE, NOW));
        listener.on(event(false));
        verify(stranded, never()).openForPickup(any(), any(), any(), any(), any(), any());
    }

    private TripStopStore.OrderTask cancelledTask(UUID tripId, UUID pointId, Instant cancelledAt) {
        return changed(task(tripId, pointId, StopTaskStatus.CANCELLED, null), cancelledAt);
    }

    private static TripStopStore.OrderTask changed(TripStopStore.OrderTask task, Instant changedAt) {
        return new TripStopStore.OrderTask(task.tripId(), task.tripStatus(), task.task(), changedAt);
    }

    private void given(TripStopStore.OrderTask... tasks) {
        when(stopStore.findOrderTasks(company, order)).thenReturn(List.of(tasks));
    }

    private RearrangedPickupStranded event(boolean cancelled) {
        return event(cancelled, false);
    }

    private RearrangedPickupStranded event(boolean cancelled, boolean deliveryFailed) {
        return new RearrangedPickupStranded(
                UUID.randomUUID(), NOW, company, order, pickupPoint, deliveryTrip, cancelled, deliveryFailed);
    }

    private TripStopStore.OrderTask task(
            UUID tripId, UUID pointId, StopTaskStatus status, @Nullable Instant completedAt) {
        return new TripStopStore.OrderTask(
                tripId,
                TripStatus.IN_PROGRESS,
                new TripStore.TaskRow(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        order,
                        pointId,
                        status,
                        completedAt,
                        null,
                        ProofRequirements.NONE));
    }
}
