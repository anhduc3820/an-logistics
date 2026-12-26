package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.IdGenerator;

/** Đ-63 (DEC-08): lấy hàng thất bại thì rút việc giao của đơn đó khỏi chuyến. */
class FailedPickupReleaseTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    private final UUID company = UUID.randomUUID();
    private final UUID driverUser = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();
    private final UUID stopId = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();
    private final OrderApi.DispatchPoint pickup = point(1, "PICKUP");
    private final OrderApi.DispatchPoint delivery = point(2, "DELIVERY");
    private final TripStore store = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final TripOrderChanges changes = mock(TripOrderChanges.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final DriverStopActions actions = new DriverStopActions(
            store,
            stopStore,
            mock(TripAssignmentStore.class),
            mock(FleetApi.class),
            orders,
            changes,
            ids,
            Clock.fixed(NOW, ZoneOffset.UTC),
            mock(ApplicationEventPublisher.class));

    @Test
    void DEC08_failedPickupReleasesOnlyTheDeliveriesOfThatOrder() {
        given(StopTaskStatus.FAILED);

        assertThat(close("FAILED").result()).isEqualTo(DispatchApi.DriverActionResult.APPLIED);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Predicate<TripStore.TaskRow>> which = ArgumentCaptor.forClass(Predicate.class);
        verify(changes).applyToTrip(eq(company), eq(tripId), eq(order), which.capture(), eq(NOW));
        assertThat(which.getValue().test(task(delivery, StopTaskStatus.PENDING)))
                .isTrue();
        assertThat(which.getValue().test(task(pickup, StopTaskStatus.PENDING))).isFalse();
    }

    @Test
    void DEC08_pickupClosedWithIssuesReleasesNothing() {
        given(StopTaskStatus.DONE_WITH_ISSUES);

        close("DONE_WITH_ISSUES");

        verify(changes, never()).applyToTrip(any(), any(), any(), any(), any());
    }

    /** Ngoại lệ thứ hai ở điểm lấy đã thất bại, xe chưa rời điểm: chỉ ghi nhận như trước. */
    @Test
    void DEC08_secondIssueOnAFailedPickupIsRecorded() {
        given(StopTaskStatus.FAILED);
        when(stopStore.findTasks(company, tripId)).thenReturn(List.of(task(pickup, StopTaskStatus.FAILED)));

        assertThat(close("DONE_WITH_ISSUES").result()).isEqualTo(DispatchApi.DriverActionResult.APPLIED);

        verify(stopStore, never())
                .completeTask(
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        any(),
                        any(),
                        any());
    }

    private final UUID pickupTaskId = UUID.randomUUID();

    private DispatchApi.DriverMilestoneOutcome close(String status) {
        return actions.closeTaskWithResult(new DispatchApi.TaskResultInput(
                company,
                new DispatchApi.Performer.Driver(driverUser),
                tripId,
                stopId,
                pickupTaskId,
                status,
                status.equals("FAILED") ? "CUSTOMER" : null,
                null,
                null,
                null,
                false,
                List.of(),
                NOW));
    }

    private TripStore.TaskRow task(OrderApi.DispatchPoint point, StopTaskStatus status) {
        return new TripStore.TaskRow(
                point.equals(pickup) ? pickupTaskId : UUID.randomUUID(),
                stopId,
                order,
                point.id(),
                status,
                ProofRequirements.NONE);
    }

    private void given(StopTaskStatus after) {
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
                driverUser,
                null,
                null,
                null,
                null,
                1,
                NOW,
                0);
        var stop = new TripStore.StopRow(stopId, tripId, 1, null, null, null, null, null, StopStatus.IN_SERVICE);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(store.findByIdForUpdate(company, tripId)).thenReturn(Optional.of(trip));
        when(store.findById(company, tripId)).thenReturn(Optional.of(trip));
        when(stopStore.findStop(company, tripId, stopId)).thenReturn(Optional.of(stop));
        when(stopStore.findStops(company, tripId)).thenReturn(List.of(stop));
        when(stopStore.findTasks(company, tripId))
                .thenReturn(List.of(task(pickup, StopTaskStatus.PENDING), task(delivery, StopTaskStatus.PENDING)));
        when(stopStore.findOrderTasks(company, order))
                .thenReturn(List.of(
                        new TripStopStore.OrderTask(tripId, TripStatus.IN_PROGRESS, task(pickup, after)),
                        new TripStopStore.OrderTask(
                                tripId, TripStatus.IN_PROGRESS, task(delivery, StopTaskStatus.PENDING))));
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

    private static OrderApi.DispatchPoint point(int seq, String type) {
        return new OrderApi.DispatchPoint(
                UUID.randomUUID(), seq, type, "IN_PROGRESS", null, null, null, null, null, null, null, null);
    }
}
