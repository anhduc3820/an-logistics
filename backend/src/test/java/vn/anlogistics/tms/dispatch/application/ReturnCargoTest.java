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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;

class ReturnCargoTest {

    private final TripStore trips = mock(TripStore.class);
    private final TripStopStore stopStore = mock(TripStopStore.class);
    private final WorkItemStore workItems = mock(WorkItemStore.class);
    private final TripPlanning planning = mock(TripPlanning.class);
    private final OrderApi orders = mock(OrderApi.class);
    private final IdGenerator ids = mock(IdGenerator.class);

    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private final ReturnCargo cargo = new ReturnCargo(
            trips,
            stopStore,
            workItems,
            planning,
            mock(DriverStopActions.class),
            orders,
            new ObjectMapper(),
            ids,
            Clock.fixed(Instant.parse("2026-12-10T01:00:00Z"), ZoneOffset.UTC),
            events);

    private final UUID company = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();
    private final UUID stop = UUID.randomUUID();
    private final UUID task = UUID.randomUUID();
    private final UUID point = UUID.randomUUID();
    private final UUID item = UUID.randomUUID();
    private final UUID earlierAttempt = UUID.randomUUID();

    private WorkItemStore.ReturnContext context(String issueType) {
        return context(issueType, null);
    }

    private WorkItemStore.ReturnContext context(String issueType, String issueItems) {
        return new WorkItemStore.ReturnContext(
                UUID.randomUUID(), trip, order, task, issueType, issueItems, "DriverEvent", UUID.randomUUID(), null);
    }

    @BeforeEach
    void setUp() {
        when(workItems.returnCoverage(any(), any(), any())).thenReturn(WorkItemStore.ReturnCoverage.NONE);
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
        when(stopStore.findTasks(company, trip))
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

        var created =
                cargo.attach(company, context(null), new ReturnCargo.Cargo(order, trip, stop, point, null), null, null);

        assertThat(created).isEqualTo(returnOrder);
        var pickup = ArgumentCaptor.forClass(TripStore.TaskRow.class);
        verify(stopStore).insertDonePickup(eq(company), pickup.capture(), any(), any(), any());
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
                        company, context(null), new ReturnCargo.Cargo(order, trip, stop, point, null), null, null))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(orders, never()).createOnBoardReturnOrder(any(), any());
    }

    // ---- huỷ muộn: TC-204-U1, TC-205-U1, TC-205-U2 ----

    private final UUID pickupPoint = UUID.randomUUID();
    private final UUID secondDelivery = UUID.randomUUID();
    private final UUID secondTrip = UUID.randomUUID();
    private final UUID thirdTrip = UUID.randomUUID();

    @Test
    void BR06_lateCancelBeforeAnyDeliveryReturnsTheWholeOrder() {
        givenOrder(point);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));

        var onBoard = lateCancelCargo(trip).orElseThrow();

        assertThat(onBoard.stopId()).isEqualTo(stop);
        assertThat(onBoard.quantities()).isNull();
    }

    @Test
    void BR06_lateCancelAfterOneOfTwoDeliveriesKeepsTheRestWithUnknownQuantities() {
        givenOrder(point, secondDelivery);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, secondDelivery, StopTaskStatus.PENDING));

        assertThat(lateCancelCargo(trip).orElseThrow().hasQuantities()).isFalse();
        assertThat(cargo.lateCancel(company, order)).contains(new ReturnCargo.LateCancel(trip, trip));
    }

    @Test
    void BR06_lateCancelAfterAllDeliveriesLeavesNothing() {
        givenOrder(point, secondDelivery);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, secondDelivery, StopTaskStatus.DONE_WITH_ISSUES));

        assertThat(cargo.lateCancel(company, order)).isEmpty();
    }

    @Test
    void BR06_returnOrderOfTheWholeOrderLeavesNothingToOffer() {
        givenOrder(point, secondDelivery);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, secondDelivery, StopTaskStatus.PENDING));
        returned(new WorkItemStore.ReturnCoverage(true, Set.of()));

        assertThat(cargo.lateCancel(company, order)).isEmpty();
    }

    @Test
    void BR06_returnOrderOfOneDeliveryKeepsTheGoodsOfTheOther() {
        givenOrder(point, secondDelivery);
        for (var first : List.of(StopTaskStatus.DONE_WITH_ISSUES, StopTaskStatus.FAILED)) {
            givenTasks(
                    on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                    on(trip, TripStatus.IN_PROGRESS, point, first),
                    on(trip, TripStatus.IN_PROGRESS, secondDelivery, StopTaskStatus.PENDING));

            returned(new WorkItemStore.ReturnCoverage(false, Set.of(point)));
            assertThat(cargo.lateCancel(company, order)).contains(new ReturnCargo.LateCancel(trip, trip));
            assertThat(lateCancelCargo(trip).orElseThrow().hasQuantities()).isFalse();

            returned(new WorkItemStore.ReturnCoverage(false, Set.of(point, secondDelivery)));
            assertThat(cargo.lateCancel(company, order)).isEmpty();
        }
    }

    /** Lượt giao trước đã trả một phần: lượt mới còn bao nhiêu thì không biết. */
    @Test
    void BR06_returnOrderOfAnEarlierAttemptMakesTheQuantitiesUnknown() {
        givenOrder(point);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));
        returned(new WorkItemStore.ReturnCoverage(false, Set.of(UUID.randomUUID())));

        assertThat(lateCancelCargo(trip).orElseThrow().hasQuantities()).isFalse();
    }

    /** Đ-17: đơn trả tự gắn vào chính việc này không chặn điều phối xác nhận hoặc đổi cách. */
    @Test
    void BR06_ownReturnOrderDoesNotBlockItsWorkItem() {
        givenOrder(point);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.CANCELLED));
        UUID itemId = UUID.randomUUID();
        returned(new WorkItemStore.ReturnCoverage(true, Set.of()));
        when(workItems.returnCoverage(company, order, itemId)).thenReturn(WorkItemStore.ReturnCoverage.NONE);

        assertThat(cargo.cargoOf(company, ReturnCargo.lateCancelItem(itemId, trip, order)))
                .isPresent();
        assertThat(cargo.lateCancel(company, order)).isEmpty();
    }

    @Test
    void BR06_failedDeliveryOffersNothingAfterTheWholeOrderWasReturned() {
        givenOrder(point);
        var failed = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);
        givenTasks(on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE), failed);
        var item = new WorkItemStore.ReturnContext(
                UUID.randomUUID(), trip, order, failed.task().id(), null, null, "DriverEvent", UUID.randomUUID(), null);

        returned(new WorkItemStore.ReturnCoverage(true, Set.of()));
        assertThat(cargo.cargoOf(company, item)).isEmpty();

        // một điểm giao có thể có nhiều ngoại lệ, mỗi cái một đơn trả (Đ-41)
        returned(new WorkItemStore.ReturnCoverage(false, Set.of(point)));
        assertThat(cargo.cargoOf(company, item).orElseThrow().quantities()).isNull();
    }

    private void returned(WorkItemStore.ReturnCoverage coverage) {
        when(workItems.returnCoverage(eq(company), eq(order), any())).thenReturn(coverage);
    }

    @Test
    void BR26_lateCancelFindsTheGoodsAfterOneAndTwoTransfers() {
        givenOrder(point);
        givenTasks(
                on(trip, TripStatus.TRANSFERRED, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.TRANSFERRED, point, StopTaskStatus.TRANSFERRED),
                on(secondTrip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));
        assertThat(cargo.lateCancel(company, order)).contains(new ReturnCargo.LateCancel(secondTrip, trip));

        givenTasks(
                on(trip, TripStatus.TRANSFERRED, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.TRANSFERRED, point, StopTaskStatus.TRANSFERRED),
                on(secondTrip, TripStatus.TRANSFERRED, point, StopTaskStatus.TRANSFERRED),
                on(thirdTrip, TripStatus.DRAFT, point, StopTaskStatus.PENDING));
        assertThat(cargo.lateCancel(company, order)).contains(new ReturnCargo.LateCancel(thirdTrip, trip));
    }

    @Test
    void BR06_lateCancelOfAStrandedOrderUsesTheTripOfThePickup() {
        givenOrder(point);
        for (var ended : List.of(TripStatus.COMPLETED, TripStatus.CANCELLED)) {
            givenTasks(
                    on(trip, ended, pickupPoint, StopTaskStatus.DONE),
                    on(trip, ended, point, StopTaskStatus.CANCELLED));

            assertThat(cargo.lateCancel(company, order)).contains(new ReturnCargo.LateCancel(trip, trip));
        }
    }

    @Test
    void BR06_attachAfterTransferRecordsThePickupOnTheLoadingTrip() {
        UUID returnOrder = UUID.randomUUID();
        var loading = mock(TripStore.TripRow.class);
        when(loading.status()).thenReturn(TripStatus.TRANSFERRED);
        var running = mock(TripStore.TripRow.class);
        when(running.status()).thenReturn(TripStatus.IN_PROGRESS);
        when(trips.findByIdForUpdate(company, trip)).thenReturn(Optional.of(loading));
        when(trips.findByIdForUpdate(company, secondTrip)).thenReturn(Optional.of(running));
        when(trips.findById(company, secondTrip)).thenReturn(Optional.of(running));
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(orders.createOnBoardReturnOrder(eq(company), any()))
                .thenReturn(new OrderApi.OnBoardReturn(returnOrder, UUID.randomUUID(), UUID.randomUUID()));

        cargo.attach(
                company,
                ReturnCargo.lateCancelItem(UUID.randomUUID(), secondTrip, order),
                new ReturnCargo.Cargo(order, trip, stop, null, null),
                null,
                null);

        var published = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(published.capture());
        assertThat(published.getAllValues())
                .filteredOn(StopTaskChanged.class::isInstance)
                .extracting(e -> ((StopTaskChanged) e).tripId())
                .containsExactly(trip);
        assertThat(published.getAllValues())
                .filteredOn(StopTaskCompleted.class::isInstance)
                .extracting(e -> ((StopTaskCompleted) e).tripId())
                .containsExactly(trip);
        verify(planning)
                .append(eq(company), eq(secondTrip), any(), any(), org.mockito.ArgumentMatchers.anyInt(), any(), any());
        // khoá theo thứ tự mã chuyến để không chờ nhau với việc chuyển chuyến
        var inOrder = org.mockito.Mockito.inOrder(trips);
        for (UUID id : java.util.stream.Stream.of(trip, secondTrip).sorted().toList()) {
            inOrder.verify(trips).findByIdForUpdate(company, id);
        }
    }

    // ---- hàng của một đơn trên nhiều xe: TC-204-U3, TC-204-U4 ----

    private final UUID secondPickup = UUID.randomUUID();
    private static final Instant LOADED = Instant.parse("2026-12-10T00:00:00Z");

    @Test
    void BR06_lateCancelWithGoodsOnTwoTrucksNamesBothWithUnknownQuantities() {
        givenTwoPickups();
        for (var other : List.of(TripStatus.IN_PROGRESS, TripStatus.COMPLETED, TripStatus.CANCELLED)) {
            givenTasks(
                    on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                    on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING),
                    on(secondTrip, other, secondPickup, StopTaskStatus.DONE));

            assertThat(cargo.lateCancel(company, order))
                    .containsExactly(
                            new ReturnCargo.LateCancel(trip, trip), new ReturnCargo.LateCancel(secondTrip, secondTrip));
            for (UUID id : List.of(trip, secondTrip)) {
                var onBoard = lateCancelCargo(id).orElseThrow();
                assertThat(onBoard.tripId()).isEqualTo(id);
                assertThat(onBoard.hasQuantities()).isFalse();
            }
        }
    }

    @Test
    void BR26_lateCancelAfterATransferStillSeesTheOtherTruck() {
        givenTwoPickups();
        givenTasks(
                on(trip, TripStatus.TRANSFERRED, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.TRANSFERRED, point, StopTaskStatus.TRANSFERRED),
                on(secondTrip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE),
                on(thirdTrip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));

        assertThat(cargo.lateCancel(company, order))
                .containsExactly(
                        new ReturnCargo.LateCancel(thirdTrip, trip),
                        new ReturnCargo.LateCancel(secondTrip, secondTrip));
    }

    /** Việc giao từng nằm trên chuyến nháp rồi bị gỡ trước khi lấy hàng thì hàng không đi cùng nó. */
    @Test
    void BR06_deliveryRemovedBeforeLoadingDoesNotHideTheOtherTruck() {
        givenTwoPickups();
        var loading = on(secondTrip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE, LOADED, LOADED);
        var before =
                on(secondTrip, TripStatus.IN_PROGRESS, point, StopTaskStatus.CANCELLED, null, LOADED.minusSeconds(60));
        var first = on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE);
        var delivery = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING);

        givenTasks(first, delivery, before, loading);
        assertThat(cargo.lateCancel(company, order)).hasSize(2);

        var after = on(secondTrip, TripStatus.COMPLETED, point, StopTaskStatus.CANCELLED, null, LOADED.plusSeconds(60));
        givenTasks(first, delivery, after, loading);
        assertThat(cargo.lateCancel(company, order)).containsExactly(new ReturnCargo.LateCancel(trip, trip));
    }

    /** Bỏ qua điểm giao, chuyến kết thúc rồi xếp chuyến mới; đồng hồ điện thoại chạy nhanh hơn máy chủ. */
    @Test
    void BR06_aFastPhoneClockDoesNotSplitTheGoods() {
        givenOrder(point);
        givenTasks(
                on(trip, TripStatus.COMPLETED, pickupPoint, StopTaskStatus.DONE, LOADED.plusSeconds(90), LOADED),
                on(trip, TripStatus.COMPLETED, point, StopTaskStatus.CANCELLED, null, LOADED.plusSeconds(60)),
                on(secondTrip, TripStatus.DRAFT, point, StopTaskStatus.PENDING));

        assertThat(cargo.lateCancel(company, order)).containsExactly(new ReturnCargo.LateCancel(secondTrip, trip));
    }

    @Test
    void BR06_pickupsOnTheWayOfTheDeliveryAreOnePlace() {
        givenTwoPickups();
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));
        assertThat(cargo.lateCancel(company, order)).containsExactly(new ReturnCargo.LateCancel(trip, trip));
        assertThat(lateCancelCargo(trip).orElseThrow().quantities()).isNull();

        givenTasks(
                on(trip, TripStatus.TRANSFERRED, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.TRANSFERRED, point, StopTaskStatus.TRANSFERRED),
                on(secondTrip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE),
                on(secondTrip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));
        assertThat(cargo.lateCancel(company, order)).containsExactly(new ReturnCargo.LateCancel(secondTrip, trip));
        assertThat(lateCancelCargo(secondTrip).orElseThrow().quantities()).isNull();
    }

    /** Đ-41 mục 6, 13: dòng hàng không gắn theo điểm lấy, nên thiếu một điểm lấy là không biết số lượng. */
    @Test
    void BR06_aPickupThatWasNeverLoadedMakesTheQuantitiesUnknown() {
        givenTwoPickups();
        var loaded = on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE);
        for (var second : List.of(StopTaskStatus.FAILED, StopTaskStatus.CANCELLED, StopTaskStatus.PENDING)) {
            var notLoaded = on(trip, TripStatus.IN_PROGRESS, secondPickup, second);
            givenTasks(loaded, notLoaded, on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.PENDING));
            assertThat(lateCancelCargo(trip).orElseThrow().hasQuantities()).isFalse();

            var failed = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);
            givenTasks(loaded, notLoaded, failed);
            assertThat(cargo.cargoOf(company, deliveryItem(failed, null, null))
                            .orElseThrow()
                            .hasQuantities())
                    .isFalse();
            // phần thiếu tài xế đã ghi thì vẫn biết
            assertThat(cargo.cargoOf(
                                    company,
                                    deliveryItem(
                                            failed,
                                            "PARTIAL_REJECT",
                                            "[{\"orderItemId\":\"" + item + "\",\"expectedQty\":10,\"actualQty\":7}]"))
                            .orElseThrow()
                            .quantities())
                    .containsOnlyKeys(item);
        }
        var failed = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);
        givenTasks(loaded, on(trip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE), failed);
        assertThat(cargo.cargoOf(company, deliveryItem(failed, null, null))
                        .orElseThrow()
                        .quantities())
                .isNull();
    }

    /** Xe đã tới điểm giao: đơn một điểm lấy thì coi như tài xế quên bấm hoàn thành lấy hàng (Đ-63). */
    @Test
    void BR06_failedDeliveryOfASinglePickupOrderReturnsTheWholeOrderWithoutARecordedPickup() {
        givenOrder(point);
        var failed = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);
        givenTasks(on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.PENDING), failed);

        var onBoard = cargo.cargoOf(company, deliveryItem(failed, null, null)).orElseThrow();
        assertThat(onBoard.tripId()).isEqualTo(trip);
        assertThat(onBoard.quantities()).isNull();
    }

    /** Đ-63 mục 8, TC-204-U6: giao lại thất bại sau khi lượt trước đã giao hoặc đã trả một phần. */
    @Test
    void BR06_failedRedeliveryAfterAPartialOneHasUnknownQuantities() {
        givenOrder(List.of(pickupPoint), List.of(earlierAttempt), point);
        var pickup = on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE);
        var failed = on(secondTrip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);

        givenTasks(pickup, on(trip, TripStatus.IN_PROGRESS, earlierAttempt, StopTaskStatus.FAILED), failed);
        assertThat(cargo.cargoOf(company, deliveryItem(failed, null, null))
                        .orElseThrow()
                        .quantities())
                .as("lượt trước không giao được gì")
                .isNull();

        returned(new WorkItemStore.ReturnCoverage(false, Set.of(earlierAttempt)));
        assertThat(cargo.cargoOf(company, deliveryItem(failed, null, null))
                        .orElseThrow()
                        .hasQuantities())
                .as("lượt trước đã có đơn trả")
                .isFalse();

        returned(WorkItemStore.ReturnCoverage.NONE);
        givenTasks(pickup, on(trip, TripStatus.IN_PROGRESS, earlierAttempt, StopTaskStatus.DONE_WITH_ISSUES), failed);
        assertThat(cargo.cargoOf(company, deliveryItem(failed, null, null))
                        .orElseThrow()
                        .hasQuantities())
                .as("lượt trước đã giao một phần")
                .isFalse();
    }

    /** Đ-63 mục 8, TC-204-U7: đơn trả tạo bằng tay không ghi nó trả phần nào, nên không gắn thêm đơn trả. */
    @Test
    void BR06_returnOrderMadeByHandMakesTheQuantitiesUnknown() {
        givenOrder(point);
        var pickup = on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE);
        var failed = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);
        givenTasks(pickup, failed);
        var shortfall = "[{\"orderItemId\":\"" + item + "\",\"expectedQty\":10,\"actualQty\":7}]";
        var failedItem = deliveryItem(failed, null, null);
        var shortItem = deliveryItem(failed, "PARTIAL_REJECT", shortfall);

        UUID fromWorkItem = UUID.randomUUID();
        when(orders.activeReturnOrderIds(company, order)).thenReturn(List.of(fromWorkItem));
        when(workItems.returnOrderIds(company, order)).thenReturn(Set.of(fromWorkItem));
        assertThat(cargo.cargoOf(company, failedItem)).get().matches(ReturnCargo.Cargo::hasQuantities);
        assertThat(cargo.cargoOf(company, shortItem)).get().matches(ReturnCargo.Cargo::hasQuantities);
        assertThat(lateCancelCargo(trip)).get().matches(ReturnCargo.Cargo::hasQuantities);

        when(orders.activeReturnOrderIds(company, order)).thenReturn(List.of(fromWorkItem, UUID.randomUUID()));
        // vẫn còn hàng để điều phối đóng việc bằng MANUAL, chỉ không gắn được vào chuyến
        assertThat(cargo.cargoOf(company, failedItem)).get().matches(c -> !c.hasQuantities(), "giao thất bại");
        assertThat(cargo.cargoOf(company, shortItem)).get().matches(c -> !c.hasQuantities(), "phần thiếu đã ghi");
        assertThat(lateCancelCargo(trip)).get().matches(c -> !c.hasQuantities(), "huỷ muộn");
    }

    /** EP-005-V40: đọc việc cần xử lý trước thì đơn trả vừa gắn xong bị nhầm là tạo tay. */
    @Test
    void BR06_readsReturnOrdersBeforeWorkItems() {
        givenOrder(point);
        givenTasks(on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE));
        when(orders.activeReturnOrderIds(company, order)).thenReturn(List.of(UUID.randomUUID()));

        lateCancelCargo(trip);

        var inOrder = org.mockito.Mockito.inOrder(orders, workItems);
        inOrder.verify(orders).activeReturnOrderIds(company, order);
        inOrder.verify(workItems).returnOrderIds(company, order);
    }

    /** TC-204-U7: đơn trả tạo tay chen vào giữa lúc xem hàng và lúc gắn. */
    @Test
    void BR06_attachRefusedWhenAReturnOrderWasMadeByHandMeanwhile() {
        UUID created = UUID.randomUUID();
        var row = mock(TripStore.TripRow.class);
        when(row.status()).thenReturn(TripStatus.IN_PROGRESS);
        when(trips.findByIdForUpdate(company, trip)).thenReturn(Optional.of(row));
        when(trips.findById(company, trip)).thenReturn(Optional.of(row));
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(orders.createOnBoardReturnOrder(eq(company), any()))
                .thenReturn(new OrderApi.OnBoardReturn(created, UUID.randomUUID(), UUID.randomUUID()));
        var onBoard = new ReturnCargo.Cargo(order, trip, stop, point, null);

        when(orders.activeReturnOrderIds(company, order)).thenReturn(List.of(created));
        assertThat(cargo.attach(company, context(null), onBoard, null, null)).isEqualTo(created);

        when(orders.activeReturnOrderIds(company, order)).thenReturn(List.of(created, UUID.randomUUID()));
        assertThatThrownBy(() -> cargo.attach(company, context(null), onBoard, null, null))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.code())
                                .isEqualTo(vn.anlogistics.tms.shared.ErrorCode.INVALID_STATE_TRANSITION));
        // lần bị từ chối không ghi việc lấy của đơn trả
        verify(stopStore, org.mockito.Mockito.times(1)).insertDonePickup(any(), any(), any(), any(), any());
    }

    /** TC-203-U11: giao thất bại ở xe này, điểm lấy hẹn lại đã lên xe kia. */
    @Test
    void BR05_itemOfARearrangedPickupIsOnlyAboutTheGoodsOfThatPickup() {
        givenTwoPickups();
        var failed = on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED);
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                failed,
                on(secondTrip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE));

        var pickupItem = cargo.cargoOf(company, pickupPointItem()).orElseThrow();
        assertThat(pickupItem.tripId()).isEqualTo(secondTrip);
        assertThat(pickupItem.hasQuantities()).isFalse();
        assertThat(cargo.cargoOf(company, deliveryItem(failed, null, null))
                        .orElseThrow()
                        .hasQuantities())
                .isFalse();
    }

    @Test
    void BR05_itemOfARearrangedPickupNeverOffersTheWholeOrder() {
        givenTwoPickups();
        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED),
                on(trip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.DONE));
        assertThat(cargo.cargoOf(company, pickupPointItem()).orElseThrow().hasQuantities())
                .isFalse();

        givenTasks(
                on(trip, TripStatus.IN_PROGRESS, pickupPoint, StopTaskStatus.DONE),
                on(trip, TripStatus.IN_PROGRESS, point, StopTaskStatus.FAILED),
                on(secondTrip, TripStatus.IN_PROGRESS, secondPickup, StopTaskStatus.CANCELLED));
        assertThat(cargo.cargoOf(company, pickupPointItem())).isEmpty();
    }

    private WorkItemStore.ReturnContext pickupPointItem() {
        return new WorkItemStore.ReturnContext(
                UUID.randomUUID(), secondTrip, order, null, null, null, "OrderPoint", secondPickup, null);
    }

    private WorkItemStore.ReturnContext deliveryItem(
            TripStopStore.OrderTask delivery, String issueType, String issueItems) {
        return new WorkItemStore.ReturnContext(
                UUID.randomUUID(),
                delivery.tripId(),
                order,
                delivery.task().id(),
                issueType,
                issueItems,
                "DriverEvent",
                UUID.randomUUID(),
                null);
    }

    private void givenTwoPickups() {
        givenOrder(List.of(pickupPoint, secondPickup), point);
    }

    private TripStopStore.OrderTask on(
            UUID tripId,
            TripStatus tripStatus,
            UUID pointId,
            StopTaskStatus status,
            Instant completedAt,
            Instant changedAt) {
        return new TripStopStore.OrderTask(
                tripId,
                tripStatus,
                new TripStore.TaskRow(
                        UUID.randomUUID(), stop, order, pointId, status, completedAt, null, ProofRequirements.NONE),
                changedAt);
    }

    private Optional<ReturnCargo.Cargo> lateCancelCargo(UUID tripId) {
        return cargo.cargoOf(company, ReturnCargo.lateCancelItem(null, tripId, order));
    }

    private void givenOrder(UUID... deliveries) {
        givenOrder(List.of(pickupPoint), deliveries);
    }

    private void givenOrder(List<UUID> pickups, UUID... deliveries) {
        givenOrder(pickups, List.of(), deliveries);
    }

    private void givenOrder(List<UUID> pickups, List<UUID> earlierDeliveries, UUID... deliveries) {
        var points = new java.util.ArrayList<OrderApi.DispatchPoint>();
        for (UUID id : pickups) {
            points.add(dispatchPoint(id, points.size() + 1, "PICKUP"));
        }
        for (UUID id : deliveries) {
            points.add(dispatchPoint(id, points.size() + 1, "DELIVERY"));
        }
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
                        points,
                        earlierDeliveries.stream()
                                .map(id -> dispatchPoint(id, 2, "DELIVERY"))
                                .toList(),
                        List.of())));
    }

    private static OrderApi.DispatchPoint dispatchPoint(UUID id, int seq, String type) {
        return new OrderApi.DispatchPoint(id, seq, type, "UNPLANNED", null, null, null, null, null, null, null, null);
    }

    private void givenTasks(TripStopStore.OrderTask... tasks) {
        when(stopStore.findOrderTasks(company, order)).thenReturn(List.of(tasks));
        for (UUID id : List.of(trip, secondTrip, thirdTrip)) {
            when(stopStore.findTasks(company, id))
                    .thenReturn(java.util.Arrays.stream(tasks)
                            .filter(t -> t.tripId().equals(id))
                            .map(TripStopStore.OrderTask::task)
                            .toList());
        }
        when(stopStore.openTripsOfOrder(company, order))
                .thenReturn(java.util.Arrays.stream(tasks)
                        .filter(t -> t.tripStatus() != TripStatus.COMPLETED
                                && t.tripStatus() != TripStatus.CANCELLED
                                && t.task().status() != StopTaskStatus.CANCELLED
                                && t.task().status() != StopTaskStatus.TRANSFERRED)
                        .map(TripStopStore.OrderTask::tripId)
                        .distinct()
                        .toList());
    }

    private TripStopStore.OrderTask on(UUID tripId, TripStatus tripStatus, UUID pointId, StopTaskStatus status) {
        return new TripStopStore.OrderTask(
                tripId,
                tripStatus,
                new TripStore.TaskRow(UUID.randomUUID(), stop, order, pointId, status, ProofRequirements.NONE));
    }
}
