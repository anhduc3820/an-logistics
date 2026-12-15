package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripStopPlanChanged;
import vn.anlogistics.tms.shared.events.order.OrderCreated;
import vn.anlogistics.tms.shared.events.order.OrderPointInfo;
import vn.anlogistics.tms.shared.events.order.OrderStatusChanged;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;

/** Bản chiếu theo dõi đơn dựng từ sự kiện (TRK-04, Đ-47). */
class TrackedOrderProjectorTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final TrackedOrderStore store = mock(TrackedOrderStore.class);
    private final TrackingLinks trackingLinks = mock(TrackingLinks.class);
    private final TrackedOrderProjector projector =
            new TrackedOrderProjector(processed, store, trackingLinks, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID company = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID pickup = UUID.randomUUID();
    private final UUID delivery = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();

    @BeforeEach
    void firstTimeByDefault() {
        when(processed.firstTime(any(), any())).thenReturn(true);
    }

    private TrackedOrder existing() {
        return TrackedOrder.create(
                orderId,
                company,
                customer,
                "DH-1",
                "STANDARD",
                List.of(
                        Point.planned(pickup, "PICKUP", 1, "Kho A", null, null),
                        Point.planned(delivery, "DELIVERY", 2, "Kho B", null, null)));
    }

    private TrackedOrder saved() {
        var captor = ArgumentCaptor.forClass(TrackedOrder.class);
        verify(store).save(captor.capture(), any());
        return captor.getValue();
    }

    @Test
    void TRK04_projectsOrderCreated() {
        projector.on(new OrderCreated(
                UUID.randomUUID(),
                NOW,
                company,
                orderId,
                "DH-1",
                "STANDARD",
                customer,
                false,
                false,
                List.of(
                        new OrderPointInfo(delivery, "DELIVERY", 2, "Kho B", null, null),
                        new OrderPointInfo(pickup, "PICKUP", 1, "Kho A", null, null))));

        var order = saved();
        assertThat(order.orderCode()).isEqualTo("DH-1");
        assertThat(order.customerId()).isEqualTo(customer);
        assertThat(order.points()).extracting(Point::orderPointId).containsExactly(pickup, delivery);
    }

    @Test
    void TRK04_replayedEventIsIgnored() {
        when(processed.firstTime(any(), any())).thenReturn(false);
        when(store.findForUpdate(company, orderId)).thenReturn(Optional.of(existing()));

        projector.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "DONE"));

        verify(store, never()).save(any(), any());
    }

    @Test
    void TRK04_eventOfUntrackedOrderIsIgnored() {
        when(store.findForUpdate(company, orderId)).thenReturn(Optional.empty());

        projector.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, null, "DONE"));

        verify(store, never()).save(any(), any());
        verify(processed, never()).firstTime(any(), any());
    }

    @Test
    void TRK04_statusChangeSetsFinishedAtWhenTerminal() {
        when(store.findForUpdate(company, orderId)).thenReturn(Optional.of(existing()));

        projector.on(new OrderStatusChanged(UUID.randomUUID(), NOW, company, orderId, "IN_TRANSIT", "DONE"));

        assertThat(saved().finishedAt()).isEqualTo(NOW);
        assertThat(saved().status()).isEqualTo("DONE");
        verify(trackingLinks).syncExpiry(company, orderId, NOW);
    }

    @Test
    void TRK04_updateReplacesPoints() {
        when(store.findForUpdate(company, orderId)).thenReturn(Optional.of(existing()));
        var moved = UUID.randomUUID();

        projector.on(new OrderUpdated(
                UUID.randomUUID(),
                NOW,
                company,
                orderId,
                "OTHER",
                "DH-1",
                List.of(new OrderPointInfo(moved, "DELIVERY", 1, "Kho C", null, null))));

        assertThat(saved().points()).extracting(Point::orderPointId).containsExactly(moved);
    }

    @Test
    void TRK04_marksPointDoneOnStopTaskCompleted() {
        when(store.findForUpdate(company, orderId)).thenReturn(Optional.of(existing()));
        var photo = new StopTaskCompleted.ProofItem(UUID.randomUUID(), "PHOTO", "k/photo.jpg");
        var signature = new StopTaskCompleted.ProofItem(UUID.randomUUID(), "SIGNATURE", "k/sign.png");

        projector.on(new StopTaskCompleted(
                UUID.randomUUID(),
                NOW,
                company,
                1,
                trip,
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderId,
                delivery,
                null,
                "DONE",
                NOW.minusSeconds(600),
                null,
                NOW,
                null,
                "Nguyen Van A",
                List.of(photo, signature),
                false,
                false,
                null,
                null));

        var point = saved().point(delivery).orElseThrow();
        assertThat(point.result()).isEqualTo("DONE");
        assertThat(point.photos()).hasSize(1);
        assertThat(point.photos().get(0).s3Key()).isEqualTo("k/photo.jpg");
    }

    @Test
    void TRK04_planAttachesTripAndMarksNextStop() {
        when(store.findByTrip(company, trip)).thenReturn(List.of());
        when(store.findAll(any(), any())).thenReturn(List.of(existing()));

        projector.on(new TripStopPlanChanged(
                UUID.randomUUID(),
                NOW,
                company,
                trip,
                "IN_PROGRESS",
                UUID.randomUUID(),
                List.of(new TripStopPlanChanged.Stop(UUID.randomUUID(), 1, List.of(orderId), false))));

        var order = saved();
        assertThat(order.tripId()).isEqualTo(trip);
        assertThat(order.nextStopIsOwn()).isTrue();
    }

    @Test
    void TRK04_planDroppingOrderDetachesIt() {
        var onTrip = existing()
                .withPlan(new TrackedOrder.Plan(
                        trip,
                        "IN_PROGRESS",
                        null,
                        List.of(new TrackedOrder.PlanStop(UUID.randomUUID(), 1, List.of(orderId), false)),
                        NOW));
        when(store.findByTrip(company, trip)).thenReturn(List.of(onTrip));
        when(store.findAll(any(), any())).thenReturn(List.of());

        projector.on(new TripStopPlanChanged(UUID.randomUUID(), NOW, company, trip, "IN_PROGRESS", null, List.of()));

        assertThat(saved().tripId()).isNull();
    }

    @Test
    void TRK04_planThatChangesNothingWritesNothing() {
        when(store.findByTrip(company, trip)).thenReturn(List.of());
        when(store.findAll(any(), any())).thenReturn(List.of(existing()));

        projector.on(new TripStopPlanChanged(UUID.randomUUID(), NOW, company, trip, "IN_PROGRESS", null, List.of()));

        verify(store, never()).save(any(), any());
    }
}
