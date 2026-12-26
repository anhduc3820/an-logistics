package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.events.dispatch.TripStopPlanChanged;

/** Kế hoạch điểm dừng gửi cho trang theo dõi đơn (TRK-04, Đ-47). */
class TripStopPlanPublisherTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final TripStore store = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final TripStopPlanPublisher publisher =
            new TripStopPlanPublisher(store, stopStore, events, UUID::randomUUID, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID company = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();
    private final UUID vehicle = UUID.randomUUID();

    private TripStore.TripRow trip(TripStatus status) {
        return new TripStore.TripRow(
                tripId,
                company,
                null,
                "C-1",
                TripKind.OWN,
                status,
                vehicle,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                1,
                NOW,
                0L);
    }

    private TripStore.StopRow stop(UUID id, int seq, Integer actualSeq, StopStatus status) {
        return new TripStore.StopRow(
                id, tripId, seq, actualSeq, null, null, null, null, null, status, null, null, null, null, null, false,
                null);
    }

    private TripStore.TaskRow task(UUID stopId, UUID orderId, StopTaskStatus status) {
        return new TripStore.TaskRow(
                UUID.randomUUID(), stopId, orderId, UUID.randomUUID(), status, ProofRequirements.NONE);
    }

    private TripStopPlanChanged published() {
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        return (TripStopPlanChanged) captor.getValue();
    }

    @Test
    void TRK04_publishesStopsWithOrdersAndFinishedFlag() {
        var s1 = UUID.randomUUID();
        var s2 = UUID.randomUUID();
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        when(store.findById(company, tripId)).thenReturn(Optional.of(trip(TripStatus.IN_PROGRESS)));
        when(stopStore.findStops(company, tripId))
                .thenReturn(List.of(stop(s1, 1, null, StopStatus.DONE), stop(s2, 2, null, StopStatus.PENDING)));
        when(stopStore.findTasks(company, tripId))
                .thenReturn(List.of(
                        task(s1, a, StopTaskStatus.DONE),
                        task(s2, b, StopTaskStatus.PENDING),
                        task(s2, UUID.randomUUID(), StopTaskStatus.CANCELLED)));

        publisher.publish(company, tripId);

        var event = published();
        assertThat(event.tripStatus()).isEqualTo("IN_PROGRESS");
        assertThat(event.vehicleId()).isEqualTo(vehicle);
        assertThat(event.stops()).hasSize(2);
        assertThat(event.stops().get(0).finished()).isTrue();
        assertThat(event.stops().get(0).orderIds()).containsExactly(a);
        assertThat(event.stops().get(1).finished()).isFalse();
        assertThat(event.stops().get(1).orderIds()).containsExactly(b);
    }

    @Test
    void TRK04_driverReorderedSeqWinsOverPlannedSeq() {
        var s1 = UUID.randomUUID();
        when(store.findById(company, tripId)).thenReturn(Optional.of(trip(TripStatus.IN_PROGRESS)));
        when(stopStore.findStops(company, tripId)).thenReturn(List.of(stop(s1, 1, 3, StopStatus.PENDING)));
        when(stopStore.findTasks(company, tripId)).thenReturn(List.of());

        publisher.publish(company, tripId);

        assertThat(published().stops().get(0).seq()).isEqualTo(3);
    }

    @Test
    void TRK04_skippedAndTransferredStopsAreFinished() {
        var s1 = UUID.randomUUID();
        var s2 = UUID.randomUUID();
        when(store.findById(company, tripId)).thenReturn(Optional.of(trip(TripStatus.IN_PROGRESS)));
        when(stopStore.findStops(company, tripId))
                .thenReturn(List.of(stop(s1, 1, null, StopStatus.SKIPPED), stop(s2, 2, null, StopStatus.EN_ROUTE)));
        when(stopStore.findTasks(company, tripId)).thenReturn(List.of());

        publisher.publish(company, tripId);

        assertThat(published().stops())
                .extracting(TripStopPlanChanged.Stop::finished)
                .containsExactly(true, false);
    }

    @Test
    void TRK04_unknownTripPublishesNothing() {
        when(store.findById(company, tripId)).thenReturn(Optional.empty());

        publisher.publish(company, tripId);

        verifyNoInteractions(events);
        verify(store).findById(any(), any());
    }
}
