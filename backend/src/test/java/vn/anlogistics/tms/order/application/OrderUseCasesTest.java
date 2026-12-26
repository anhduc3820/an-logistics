package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderSearchStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.events.order.OrderCreated;

/** Kiểm thử use case của {@code order} với kho giả: BR-03…BR-06 (không cần cơ sở dữ liệu). */
class OrderUseCasesTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-06T03:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final OrderStore store = mock(OrderStore.class);
    private final OrderSearchStore searchStore = mock(OrderSearchStore.class);
    private final OrderContentStore contentStore = mock(OrderContentStore.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CodeGenerator codes = mock(CodeGenerator.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final AtomicInteger counter = new AtomicInteger(1);
    private final IdGenerator ids = () -> new UUID(0x0193_0000_0000_7000L, counter.getAndIncrement());
    private OrderStatusRecalculator recalculator;

    @BeforeEach
    void setUp() {
        when(context.requireCompanyId()).thenReturn(COMPANY);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(USER, COMPANY, Set.of("DISPATCHER"))));
        when(codes.next(eq(COMPANY), any())).thenReturn("DH-2612-00099");
        when(settings.listActiveReasonCodes(COMPANY))
                .thenReturn(List.of(
                        reason("CANCEL", "CUSTOMER_CANCEL"),
                        reason("RESCHEDULE", "CUSTOMER_REQUEST"),
                        reason("FAILED", "RECIPIENT_ABSENT"),
                        reason("ORDER_EDIT", "TYPO")));
        recalculator = new OrderStatusRecalculator(store, contentStore, ids, clock, events);
    }

    private static SettingsApi.ReasonCodeSummary reason(String group, String code) {
        return new SettingsApi.ReasonCodeSummary(UUID.randomUUID(), group, code, code, false, false, 1);
    }

    private static OrderStore.OrderRow order(
            UUID id, OrderStatus status, @org.jspecify.annotations.Nullable UUID parent) {
        return new OrderStore.OrderRow(
                id,
                COMPANY,
                null,
                "DH-2612-00001",
                OrderType.DELIVERY,
                UUID.randomUUID(),
                null,
                "REF-1",
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal("1000.00"),
                new BigDecimal("10.000"),
                100,
                4,
                true,
                false,
                status,
                parent,
                null,
                null,
                null,
                false,
                null,
                NOW,
                NOW,
                3L);
    }

    private static OrderStore.OrderPointRow point(
            UUID orderId, int seq, OrderPointType type, int attempt, OrderPointStatus status) {
        return new OrderStore.OrderPointRow(
                UUID.randomUUID(),
                orderId,
                (short) seq,
                type,
                (short) attempt,
                null,
                null,
                null,
                "Địa chỉ " + seq,
                null,
                null,
                null,
                null,
                null,
                null,
                status,
                null,
                null);
    }

    // ---- BR-04

    private CancelOrderUseCase cancelUseCase() {
        return new CancelOrderUseCase(context, store, contentStore, settings, recalculator, ids, clock, events);
    }

    @Test
    void BR04_cancelRequiresReason() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));

        assertThatThrownBy(() -> cancelUseCase().handle(new CancelOrderUseCase.Command(id, null, null, 3L)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.REASON_REQUIRED));
        assertThatThrownBy(() -> cancelUseCase().handle(new CancelOrderUseCase.Command(id, "TYPO", null, 3L)))
                .as("lý do thuộc nhóm khác bị từ chối")
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.REASON_REQUIRED));
        verify(store, never()).markCancelled(any(), any(), anyLong(), any(), anyBoolean(), any(), any());
    }

    @Test
    void BR04_normalCancelBeforeTripStart() {
        UUID id = UUID.randomUUID();
        var existing = order(id, OrderStatus.ASSIGNED, null);
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(existing));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(existing));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.PLANNED),
                        point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.PLANNED)));
        when(store.markCancelled(eq(COMPANY), eq(id), eq(3L), eq("CUSTOMER_CANCEL"), eq(false), any(), eq(USER)))
                .thenReturn(1);

        cancelUseCase().handle(new CancelOrderUseCase.Command(id, "CUSTOMER_CANCEL", "khách báo", 3L));

        verify(store).markCancelled(COMPANY, id, 3L, "CUSTOMER_CANCEL", false, NOW, USER);
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        assertThat(captor.getAllValues())
                .filteredOn(OrderCancelled.class::isInstance)
                .singleElement()
                .satisfies(e -> assertThat(((OrderCancelled) e).lateCancel()).isFalse());
    }

    @Test
    void BR04_lateCancelKeepsData() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.PICKING_UP, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.PICKING_UP, null)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.IN_PROGRESS),
                        point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.IN_PROGRESS)));
        when(store.markCancelled(eq(COMPANY), eq(id), eq(3L), eq("CUSTOMER_CANCEL"), eq(true), any(), eq(USER)))
                .thenReturn(1);

        cancelUseCase().handle(new CancelOrderUseCase.Command(id, "CUSTOMER_CANCEL", null, 3L));

        verify(store).markCancelled(COMPANY, id, 3L, "CUSTOMER_CANCEL", true, NOW, USER);
        // Giữ nguyên điểm và dòng hàng: không xoá, không đổi điểm
        verify(contentStore, never()).cancelPoint(any(), any(), any(), any());
        verify(contentStore, never()).markPointFailed(any(), any(), any(), any(), any());
    }

    @Test
    void BR04_cancelFinishedOrderIsInvalidTransition() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.DONE, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.DONE, null)));

        assertThatThrownBy(
                        () -> cancelUseCase().handle(new CancelOrderUseCase.Command(id, "CUSTOMER_CANCEL", null, 3L)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    }

    // ---- BR-05

    private RescheduleOrderUseCase rescheduleUseCase() {
        return new RescheduleOrderUseCase(context, store, contentStore, settings, recalculator, ids, clock, events);
    }

    @Test
    void BR05_rescheduleCreatesNextAttempt() {
        UUID id = UUID.randomUUID();
        var pickup = point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.DONE);
        var delivery = point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED);
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.IN_TRANSIT, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.RESCHEDULED, null)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(pickup, delivery));
        var newWindowFrom = Instant.parse("2026-12-08T01:00:00Z");
        var newWindowTo = Instant.parse("2026-12-08T05:00:00Z");

        rescheduleUseCase()
                .handle(new RescheduleOrderUseCase.Command(
                        id, delivery.id(), newWindowFrom, newWindowTo, "CUSTOMER_REQUEST", null, 3L));

        var next = ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore).insertPoint(eq(COMPANY), next.capture(), eq(NOW), eq(USER));
        assertThat(next.getValue().attemptNo()).isEqualTo((short) 2);
        assertThat(next.getValue().previousPointId()).isEqualTo(delivery.id());
        assertThat(next.getValue().seq()).isEqualTo(delivery.seq());
        assertThat(next.getValue().status()).isEqualTo(OrderPointStatus.UNPLANNED);
        assertThat(next.getValue().windowFrom()).isEqualTo(newWindowFrom);
        assertThat(next.getValue().windowTo()).isEqualTo(newWindowTo);
    }

    @Test
    void BR05_failurePartyCustomerNotCompanyFailure() {
        UUID id = UUID.randomUUID();
        var delivery = point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED);
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.ASSIGNED, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.RESCHEDULED, null)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.PLANNED), delivery));

        rescheduleUseCase()
                .handle(new RescheduleOrderUseCase.Command(
                        id, delivery.id(), null, null, "CUSTOMER_REQUEST", null, 3L));

        verify(contentStore).markPointFailed(COMPANY, delivery.id(), FailureParty.CUSTOMER, NOW, USER);
        verify(contentStore, never()).markPointFailed(any(), any(), eq(FailureParty.COMPANY), any(), any());
    }

    /** Đ-63 (DEC-08): điểm lấy thất bại được hẹn lại khi còn việc giao chưa kết thúc. */
    @Test
    void DEC08_failedPickupGetsANewAttemptAndKeepsItsFailureParty() {
        UUID id = UUID.randomUUID();
        var pickup = point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.FAILED);
        givenReschedulable(id, pickup, point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED));

        rescheduleUseCase()
                .handle(new RescheduleOrderUseCase.Command(id, pickup.id(), null, null, "CUSTOMER_REQUEST", null, 3L));

        var next = ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore).insertPoint(eq(COMPANY), next.capture(), eq(NOW), eq(USER));
        assertThat(next.getValue().type()).isEqualTo(OrderPointType.PICKUP);
        assertThat(next.getValue().attemptNo()).isEqualTo((short) 2);
        verify(contentStore, never()).markPointFailed(any(), any(), any(), any(), any());
    }

    @Test
    void DEC08_pickupIsNotRescheduledUnlessItFailedAndADeliveryIsOpen() {
        UUID id = UUID.randomUUID();
        var failed = point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.FAILED);
        givenReschedulable(id, failed, point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.DONE));
        assertRescheduleRefused(id, failed.id());

        var unplanned = point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.UNPLANNED);
        givenReschedulable(id, unplanned, point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED));
        assertRescheduleRefused(id, unplanned.id());
    }

    private void givenReschedulable(UUID id, OrderStore.OrderPointRow... points) {
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.PICKING_UP, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(points));
    }

    private void assertRescheduleRefused(UUID id, UUID pointId) {
        assertThatThrownBy(() -> rescheduleUseCase()
                        .handle(new RescheduleOrderUseCase.Command(
                                id, pointId, null, null, "CUSTOMER_REQUEST", null, 3L)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    }

    @Test
    void BR05_rescheduleRequiresRescheduleGroupReason() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.ASSIGNED, null)));

        assertThatThrownBy(() -> rescheduleUseCase()
                        .handle(new RescheduleOrderUseCase.Command(
                                id, UUID.randomUUID(), null, null, "CUSTOMER_CANCEL", null, 3L)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.REASON_REQUIRED));
    }

    // ---- BR-06

    private OrderReturnService returnService() {
        return new OrderReturnService(store, contentStore, settings, codes, ids, clock, events, recalculator);
    }

    @Test
    void BR06_returnRequiresReasonAndPhoto() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.FAILED, null)));

        assertThatThrownBy(() -> returnService().create(COMPANY, USER, id, null, null, List.of("k1")))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.REASON_REQUIRED));
        assertThatThrownBy(() -> returnService().create(COMPANY, USER, id, "RECIPIENT_ABSENT", null, List.of()))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.PROOF_REQUIRED));
        assertThatThrownBy(() -> returnService().create(COMPANY, USER, id, "RECIPIENT_ABSENT", null, null))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.PROOF_REQUIRED));
        verify(store, never()).insertOrder(any(), any());
    }

    @Test
    void BR06_returnLinksOriginalOrder() {
        UUID id = UUID.randomUUID();
        var original = order(id, OrderStatus.FAILED, null);
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(original));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.DONE),
                        point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED)));

        var row =
                returnService().create(COMPANY, USER, id, "RECIPIENT_ABSENT", "không ai nhận", List.of("proofs/a.jpg"));

        assertThat(row.type()).isEqualTo(OrderType.RETURN);
        assertThat(row.returnOfOrderId()).isEqualTo(id);
        assertThat(row.customerId()).isEqualTo(original.customerId());
        assertThat(row.status()).isEqualTo(OrderStatus.UNASSIGNED);
        var inserted = ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore, org.mockito.Mockito.times(2))
                .insertPoint(eq(COMPANY), inserted.capture(), any(), eq(USER));
        var points = new ArrayList<>(inserted.getAllValues());
        // Đảo chiều: điểm giao thất bại của đơn gốc thành điểm lấy, đứng trước điểm giao mới (BR-02)
        assertThat(points.get(0).type()).isEqualTo(OrderPointType.PICKUP);
        assertThat(points.get(0).addressText()).isEqualTo("Địa chỉ 2");
        assertThat(points.get(1).type()).isEqualTo(OrderPointType.DELIVERY);
        assertThat(points.get(0).seq()).isLessThan(points.get(1).seq());
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        assertThat(captor.getAllValues())
                .anyMatch(e -> e instanceof OrderCreated c && c.type().equals("RETURN"));
    }

    // ---- BR-03

    @Test
    void BR03_splitParentNotAssignable() {
        UUID id = UUID.randomUUID();
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        when(store.hasChildOrders(COMPANY, id)).thenReturn(true);
        var facade = new OrderFacade(context, store, searchStore, contentStore, returnService());

        assertThat(facade.isOrderAssignable(COMPANY, id)).isFalse();

        UUID leaf = UUID.randomUUID();
        when(store.findById(COMPANY, leaf)).thenReturn(Optional.of(order(leaf, OrderStatus.UNASSIGNED, id)));
        when(store.hasChildOrders(COMPANY, leaf)).thenReturn(false);
        assertThat(facade.isOrderAssignable(COMPANY, leaf)).isTrue();
        assertThat(facade.isOrderAssignable(COMPANY, UUID.randomUUID())).isFalse();
    }

    @Test
    void BR03_blocksSplitExceedingParent() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.UNPLANNED),
                        point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED)));
        var useCase = new SplitOrderUseCase(context, store, contentStore, codes, ids, clock, events);

        var tooHeavy = new SplitOrderUseCase.Command(
                id,
                List.of(
                        new SplitOrderUseCase.ChildInput(new BigDecimal("600.00"), null, 50, 2, null),
                        new SplitOrderUseCase.ChildInput(new BigDecimal("400.01"), null, 50, 2, null)));

        assertThatThrownBy(() -> useCase.handle(tooHeavy)).isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.SPLIT_EXCEEDS_PARENT);
            assertThat(e.details()).extracting("code").contains("WEIGHT_EXCEEDS_PARENT");
        });
        verify(store, never()).insertOrder(any(), any());
    }

    @Test
    void BR03_allowsSplitWithinParent() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.UNPLANNED),
                        point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED)));
        var useCase = new SplitOrderUseCase(context, store, contentStore, codes, ids, clock, events);

        var children = useCase.handle(new SplitOrderUseCase.Command(
                id,
                List.of(
                        new SplitOrderUseCase.ChildInput(
                                new BigDecimal("600.00"), new BigDecimal("6.000"), 60, 2, null),
                        new SplitOrderUseCase.ChildInput(
                                new BigDecimal("400.00"), new BigDecimal("4.000"), 40, 2, null))));

        assertThat(children).hasSize(2);
        assertThat(children).allSatisfy(c -> {
            assertThat(c.parentOrderId()).isEqualTo(id);
            assertThat(c.customerRef()).isEqualTo("REF-1");
            assertThat(c.paperworkRequired()).isTrue();
        });
        verify(store, org.mockito.Mockito.times(2)).insertOrder(any(), eq(USER));
        verify(contentStore, org.mockito.Mockito.times(4)).insertPoint(eq(COMPANY), any(), any(), eq(USER));
    }

    // ---- sửa đơn (BR-04)

    @Test
    void BR04_updateRequiresOrderEditReason() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null)));
        var useCase = new UpdateOrderUseCase(
                context,
                store,
                contentStore,
                mock(vn.anlogistics.tms.masterdata.MasterdataApi.class),
                settings,
                ids,
                clock,
                events);
        var cmd = new UpdateOrderUseCase.UpdateOrderCommand(
                id,
                null,
                null,
                null,
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                null,
                3L);

        assertThatThrownBy(() -> useCase.handle(cmd))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.REASON_REQUIRED));
    }
}
