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
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;

/** BR-33 ở {@code dispatch}: số pallet giao và vỏ thu về bắt buộc khi việc giao của khách bật thu hồi vỏ (Đ-50). */
class DriverStopActionsPalletTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    private final UUID company = UUID.randomUUID();
    private final UUID driverUser = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();
    private final UUID stopId = UUID.randomUUID();
    private final UUID taskId = UUID.randomUUID();
    private final TripStore store = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final DriverStopActions actions = new DriverStopActions(
            store,
            stopStore,
            mock(TripAssignmentStore.class),
            mock(FleetApi.class),
            mock(OrderApi.class),
            mock(TripOrderChanges.class),
            ids,
            Clock.fixed(NOW, ZoneOffset.UTC),
            events);
    private final DispatchApi.Performer driver = new DispatchApi.Performer.Driver(driverUser);

    private void givenPendingDelivery(boolean palletRequired) {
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
        var task = new TripStore.TaskRow(
                taskId,
                stopId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                StopTaskStatus.PENDING,
                new ProofRequirements(0, false, false, false, false, palletRequired));
        when(ids.newId()).thenReturn(UUID.randomUUID());
        when(store.findByIdForUpdate(company, tripId)).thenReturn(Optional.of(trip));
        when(store.findById(company, tripId)).thenReturn(Optional.of(trip));
        when(stopStore.findStop(company, tripId, stopId)).thenReturn(Optional.of(stop));
        when(stopStore.findStops(company, tripId)).thenReturn(List.of(stop));
        when(stopStore.findTasks(company, tripId)).thenReturn(List.of(task));
    }

    private DispatchApi.DriverMilestoneOutcome complete(Integer delivered, Integer returned) {
        return actions.completeTask(
                company, driver, tripId, stopId, taskId, null, delivered, returned, false, List.of(), NOW);
    }

    @Test
    void BR33_completeBlockedWhenPalletCountsMissing() {
        givenPendingDelivery(true);

        var outcome = complete(null, null);

        assertThat(outcome.rejectReason()).isEqualTo("PROOF_REQUIRED");
        verify(stopStore, never())
                .completeTask(any(), any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void BR33_completeStoresCountsAndCarriesThemInEvent() {
        givenPendingDelivery(true);

        var outcome = complete(12, 0);

        assertThat(outcome.result()).isEqualTo(DispatchApi.DriverActionResult.APPLIED);
        verify(stopStore)
                .completeTask(
                        eq(company),
                        eq(taskId),
                        eq(StopTaskStatus.DONE),
                        any(),
                        eq(12),
                        eq(0),
                        eq(false),
                        any(),
                        any(),
                        any());
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        var completed = captor.getAllValues().stream()
                .filter(StopTaskCompleted.class::isInstance)
                .map(StopTaskCompleted.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(completed.palletsDelivered()).isEqualTo(12);
        assertThat(completed.palletsReturned()).isZero();
    }

    @Test
    void BR33_backfillByOfficeAlsoRequiresCounts() {
        givenPendingDelivery(true);
        var office = new DispatchApi.Performer.Office(UUID.randomUUID());

        var outcome =
                actions.completeTask(company, office, tripId, stopId, taskId, null, null, 3, false, List.of(), NOW);

        assertThat(outcome.rejectReason()).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR33_notRequiredWhenFlagOff() {
        givenPendingDelivery(false);

        var outcome = complete(null, null);

        assertThat(outcome.result()).isEqualTo(DispatchApi.DriverActionResult.APPLIED);
    }

    @Test
    void BR33_doneWithIssuesRequiresCountsButFailedDoesNot() {
        givenPendingDelivery(true);

        var issue = actions.closeTaskWithResult(new DispatchApi.TaskResultInput(
                company,
                driver,
                tripId,
                stopId,
                taskId,
                "DONE_WITH_ISSUES",
                null,
                null,
                null,
                null,
                false,
                List.of(),
                NOW));
        assertThat(issue.rejectReason()).isEqualTo("PROOF_REQUIRED");

        var failed = actions.closeTaskWithResult(new DispatchApi.TaskResultInput(
                company,
                driver,
                tripId,
                stopId,
                taskId,
                "FAILED",
                "CUSTOMER",
                null,
                null,
                null,
                false,
                List.of(),
                NOW));
        assertThat(failed.result()).isEqualTo(DispatchApi.DriverActionResult.APPLIED);
    }

    private static boolean anyBoolean() {
        return org.mockito.ArgumentMatchers.anyBoolean();
    }
}
