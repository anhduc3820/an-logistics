package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.IdGenerator;

class ReturnCargoTest {

    private final TripStore trips = mock(TripStore.class);
    private final WorkItemStore workItems = mock(WorkItemStore.class);
    private final TripPlanning planning = mock(TripPlanning.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final IdGenerator ids = mock(IdGenerator.class);

    private final ReturnCargo cargo = new ReturnCargo(
            trips,
            workItems,
            planning,
            mock(DriverStopActions.class),
            orders,
            new ObjectMapper(),
            ids,
            Clock.fixed(Instant.parse("2026-12-10T01:00:00Z"), ZoneOffset.UTC),
            mock(ApplicationEventPublisher.class));

    private final UUID company = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();
    private final UUID stop = UUID.randomUUID();
    private final UUID task = UUID.randomUUID();
    private final UUID point = UUID.randomUUID();
    private final UUID item = UUID.randomUUID();

    private WorkItemStore.ReturnContext context(String issueType) {
        return context(issueType, null);
    }

    private WorkItemStore.ReturnContext context(String issueType, String issueItems) {
        return new WorkItemStore.ReturnContext(
                UUID.randomUUID(), trip, order, task, issueType, issueItems, "DriverEvent", UUID.randomUUID(), null);
    }

    private void givenDeliveryTask() {
        var delivery = new OrderApi.DispatchPoint(
                point, 2, "DELIVERY", "UNPLANNED", null, null, null, null, null, null, null, null);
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
                        List.of(delivery),
                        List.of(),
                        List.of(new OrderApi.DispatchItem(item, "Gạo", "bao", new BigDecimal("10"), null)))));
        when(trips.findTasks(company, trip))
                .thenReturn(List.of(new TripStore.TaskRow(
                        task, stop, order, point, StopTaskStatus.DONE_WITH_ISSUES, ProofRequirements.NONE)));
    }

    @Test
    void BR06_attachReturnUsesShortfallQty() {
        givenDeliveryTask();

        var onBoard = cargo.cargoOf(
                        company,
                        context(
                                "PARTIAL_REJECT",
                                "[{\"orderItemId\":\"" + item + "\",\"expectedQty\":10,\"actualQty\":7}]"))
                .orElseThrow();

        assertThat(onBoard.stopId()).isEqualTo(stop);
        assertThat(onBoard.deliveryPointId()).isEqualTo(point);
        assertThat(onBoard.quantities()).containsOnlyKeys(item);
        assertThat(onBoard.quantities().get(item)).isEqualByComparingTo("3");
    }

    @Test
    void BR06_issueWithoutItemLinesCannotBeAttached() {
        givenDeliveryTask();

        var onBoard = cargo.cargoOf(company, context("SHORT")).orElseThrow();

        assertThat(onBoard.hasQuantities()).isFalse();
        assertThatThrownBy(() -> cargo.attach(company, context("SHORT"), onBoard, null, null))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(orders, never()).createOnBoardReturnOrder(any(), any());
    }

    @Test
    void BR06_damagedGoodsLeaveNothingToReturn() {
        givenDeliveryTask();

        assertThat(cargo.cargoOf(company, context("DAMAGED"))).isEmpty();
    }

    @Test
    void BR06_attachReturnCreatesDonePickupAtSameStop() {
        UUID returnOrder = UUID.randomUUID();
        UUID returnPickup = UUID.randomUUID();
        var row = mock(TripStore.TripRow.class);
        when(row.status()).thenReturn(TripStatus.IN_PROGRESS);
        when(trips.findByIdForUpdate(company, trip)).thenReturn(Optional.of(row));
        when(trips.findById(company, trip)).thenReturn(Optional.of(row));
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(orders.createOnBoardReturnOrder(eq(company), any()))
                .thenReturn(new OrderApi.OnBoardReturn(returnOrder, returnPickup, UUID.randomUUID()));

        var created = cargo.attach(company, context(null), new ReturnCargo.Cargo(order, stop, point, null), null, null);

        assertThat(created).isEqualTo(returnOrder);
        var pickup = ArgumentCaptor.forClass(TripStore.TaskRow.class);
        verify(trips).insertDonePickup(eq(company), pickup.capture(), any(), any(), any());
        assertThat(pickup.getValue().stopId()).isEqualTo(stop);
        assertThat(pickup.getValue().orderPointId()).isEqualTo(returnPickup);
        assertThat(pickup.getValue().status()).isEqualTo(StopTaskStatus.DONE);
    }

    @Test
    void BR06_attachRefusedWhenTripNoLongerRunning() {
        var row = mock(TripStore.TripRow.class);
        when(row.status()).thenReturn(TripStatus.COMPLETED);
        when(trips.findByIdForUpdate(company, trip)).thenReturn(Optional.of(row));

        assertThatThrownBy(() -> cargo.attach(
                        company, context(null), new ReturnCargo.Cargo(order, stop, point, null), null, null))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(orders, never()).createOnBoardReturnOrder(any(), any());
    }
}
