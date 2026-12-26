package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;

/** Ca vi phạm của BR-03, BR-04, BR-05, BR-06 và nơi nhận {@code StopTaskChanged}. */
class OrderRulesGapTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-07T03:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final OrderStore store = mock(OrderStore.class);
    private final OrderContentStore contentStore = mock(OrderContentStore.class);
    private final MasterdataApi masterdata = mock(MasterdataApi.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CodeGenerator codes = mock(CodeGenerator.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final IdGenerator ids = UUID::randomUUID;
    private final OrderStatusRecalculator recalculator =
            new OrderStatusRecalculator(store, contentStore, ids, clock, events);

    @BeforeEach
    void setUp() {
        when(context.requireCompanyId()).thenReturn(COMPANY);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(USER, COMPANY, Set.of("DISPATCHER"))));
        when(codes.next(eq(COMPANY), any())).thenReturn("DH-2612-00099");
        when(masterdata.customerExists(COMPANY, CUSTOMER)).thenReturn(true);
        when(settings.listActiveReasonCodes(COMPANY))
                .thenReturn(List.of(
                        reason("CANCEL", "OTHER", true),
                        reason("RESCHEDULE", "RECEIVER_CLOSED", false),
                        reason("FAILED", "RECIPIENT_ABSENT", false),
                        reason("ORDER_EDIT", "TYPO", false)));
    }

    private static SettingsApi.ReasonCodeSummary reason(String group, String code, boolean requiresNote) {
        return new SettingsApi.ReasonCodeSummary(UUID.randomUUID(), group, code, code, false, requiresNote, 1);
    }

    private static OrderStore.OrderRow order(
            UUID id, OrderStatus status, UUID parent, String weightKg, boolean lateCancel) {
        return new OrderStore.OrderRow(
                id,
                COMPANY,
                null,
                "DH-2612-00001",
                OrderType.DELIVERY,
                CUSTOMER,
                null,
                "REF-1",
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                null,
                weightKg == null ? null : new BigDecimal(weightKg),
                null,
                null,
                null,
                false,
                false,
                status,
                parent,
                null,
                null,
                null,
                lateCancel,
                null,
                NOW,
                NOW,
                3L);
    }

    private static OrderStore.OrderPointRow point(UUID orderId, int seq, OrderPointType type, OrderPointStatus status) {
        return new OrderStore.OrderPointRow(
                UUID.randomUUID(),
                orderId,
                (short) seq,
                type,
                (short) 1,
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

    private static void assertRejected(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void BR03_blocksNegativeChildQuantities() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null, "1000", false)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(point(id, 1, OrderPointType.PICKUP, OrderPointStatus.UNPLANNED)));
        var useCase = new SplitOrderUseCase(context, store, contentStore, codes, ids, clock, events);
        var command = new SplitOrderUseCase.Command(
                id,
                List.of(
                        new SplitOrderUseCase.ChildInput(new BigDecimal("-1000"), null, null, null, null),
                        new SplitOrderUseCase.ChildInput(new BigDecimal("2000"), null, null, null, null)));

        assertRejected(() -> useCase.handle(command), ErrorCode.VALIDATION_FAILED);
        verify(store, never()).insertOrder(any(), any());
    }

    @Test
    void BR03_blocksChildEditExceedingParent() {
        UUID parent = UUID.randomUUID();
        UUID child = UUID.randomUUID();
        UUID sibling = UUID.randomUUID();
        var childRow = order(child, OrderStatus.UNASSIGNED, parent, "400", false);
        when(store.findByIdForUpdate(COMPANY, child)).thenReturn(Optional.of(childRow));
        when(store.findByIdForUpdate(COMPANY, parent))
                .thenReturn(Optional.of(order(parent, OrderStatus.UNASSIGNED, null, "1000", false)));
        when(store.findChildOrders(COMPANY, parent))
                .thenReturn(List.of(childRow, order(sibling, OrderStatus.UNASSIGNED, parent, "600", false)));
        var useCase = new UpdateOrderUseCase(context, store, contentStore, masterdata, settings, ids, clock, events);
        var points = List.of(
                new CreateOrderUseCase.PointInput(
                        (short) 1, OrderPointType.PICKUP, null, null, "Kho", null, null, null, null, null, null),
                new CreateOrderUseCase.PointInput(
                        (short) 2, OrderPointType.DELIVERY, null, null, "Đại lý", null, null, null, null, null, null));
        var command = new UpdateOrderUseCase.UpdateOrderCommand(
                child,
                null,
                null,
                null,
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal("401"),
                null,
                null,
                null,
                null,
                points,
                List.of(),
                "TYPO",
                null,
                3L);

        assertRejected(() -> useCase.handle(command), ErrorCode.SPLIT_EXCEEDS_PARENT);
        verify(store, never()).updateOrder(any(), anyLong(), any(), any());
    }

    @Test
    void BR04_reasonRequiringNoteIsRejectedWithoutNote() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null, null, false)));
        var useCase = new CancelOrderUseCase(context, store, contentStore, settings, recalculator, ids, clock, events);

        assertRejected(
                () -> useCase.handle(new CancelOrderUseCase.Command(id, "OTHER", " ", 3L)), ErrorCode.REASON_REQUIRED);
    }

    @Test
    void BR05_rescheduleRejectsStaleVersion() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.ASSIGNED, null, null, false)));
        var useCase =
                new RescheduleOrderUseCase(context, store, contentStore, settings, recalculator, ids, clock, events);

        assertRejected(
                () -> useCase.handle(new RescheduleOrderUseCase.Command(
                        id, UUID.randomUUID(), null, null, "RECEIVER_CLOSED", null, 2L)),
                ErrorCode.VERSION_CONFLICT);
    }

    @Test
    void BR05_newWindowStartAfterOldEndIsRejected() {
        UUID id = UUID.randomUUID();
        var delivery = new OrderStore.OrderPointRow(
                UUID.randomUUID(),
                id,
                (short) 2,
                OrderPointType.DELIVERY,
                (short) 1,
                null,
                null,
                null,
                "Đại lý",
                null,
                null,
                null,
                null,
                NOW,
                NOW.plusSeconds(3600),
                OrderPointStatus.UNPLANNED,
                null,
                null);
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.ASSIGNED, null, null, false)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(delivery));
        var useCase =
                new RescheduleOrderUseCase(context, store, contentStore, settings, recalculator, ids, clock, events);

        assertRejected(
                () -> useCase.handle(new RescheduleOrderUseCase.Command(
                        id, delivery.id(), NOW.plusSeconds(7200), null, "RECEIVER_CLOSED", null, 3L)),
                ErrorCode.VALIDATION_FAILED);
        verify(contentStore, never()).insertPoint(any(), any(), any(), any());
    }

    @Test
    void BR05_alreadyFailedPointKeepsItsFailureParty() {
        UUID id = UUID.randomUUID();
        var delivery = point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.FAILED);
        var row = order(id, OrderStatus.FAILED, null, null, false);
        when(store.findByIdForUpdate(COMPANY, id)).thenReturn(Optional.of(row));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(row));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(delivery));
        var useCase =
                new RescheduleOrderUseCase(context, store, contentStore, settings, recalculator, ids, clock, events);

        useCase.handle(new RescheduleOrderUseCase.Command(id, delivery.id(), null, null, "RECEIVER_CLOSED", null, 3L));

        verify(contentStore, never()).markPointFailed(any(), any(), any(), any(), any());
        verify(contentStore).insertPoint(eq(COMPANY), any(), eq(NOW), eq(USER));
    }

    private OrderReturnService returnService() {
        return new OrderReturnService(store, contentStore, settings, codes, ids, clock, events, recalculator);
    }

    private OrderStore.OrderRow createReturn(UUID id) {
        return returnService().create(COMPANY, USER, id, "RECIPIENT_ABSENT", null, List.of("proofs/a.jpg"));
    }

    @Test
    void BR05_redeliverCreatesOrderPointAttemptPlusOne() {
        UUID id = UUID.randomUUID();
        var delivery = point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.FAILED);
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.FAILED, null, "500", false)));
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, OrderStatus.FAILED, null, "500", false)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(delivery));

        returnService().redeliver(COMPANY, id, delivery.id(), USER);

        var added = org.mockito.ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore).insertPoint(eq(COMPANY), added.capture(), eq(NOW), eq(USER));
        assertThat(added.getValue().attemptNo()).isEqualTo((short) 2);
        assertThat(added.getValue().previousPointId()).isEqualTo(delivery.id());
        assertThat(added.getValue().status()).isEqualTo(OrderPointStatus.UNPLANNED);
    }

    @Test
    void BR05_redeliverRefusedForPointStillOnTrip() {
        UUID id = UUID.randomUUID();
        var delivery = point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS);
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.IN_TRANSIT, null, "500", false)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(delivery));

        assertThatThrownBy(() -> returnService().redeliver(COMPANY, id, delivery.id(), USER))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(contentStore, never()).insertPoint(any(), any(), any(), any());
    }

    @Test
    void BR06_deliveredReturnOrderCannotBeCancelled() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.IN_TRANSIT, null, "500", false)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.DONE)));

        assertThatThrownBy(() -> returnService().cancel(COMPANY, id, USER)).isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void BR05_redeliverRefusedForCancelledOrder() {
        UUID id = UUID.randomUUID();
        var delivery = point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.CANCELLED);
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.CANCELLED, null, "500", true)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(delivery));

        assertThatThrownBy(() -> returnService().redeliver(COMPANY, id, delivery.id(), USER))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(contentStore, never()).insertPoint(any(), any(), any(), any());
    }

    @Test
    void BR06_allowsReturnAfterLateCancelWithGoodsPickedUp() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.CANCELLED, null, "500", true)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.IN_PROGRESS)));

        var row = createReturn(id);

        assertThat(row.returnOfOrderId()).isEqualTo(id);
        assertThat(row.totalWeightKg()).isEqualByComparingTo("500");
    }

    @Test
    void BR06_rejectsReturnWhenNothingFailed() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.UNASSIGNED, null, null, false)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, OrderPointStatus.UNPLANNED),
                        point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.UNPLANNED)));

        assertRejected(() -> createReturn(id), ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void BR06_returnsOnlyTheFailedDelivery() {
        UUID id = UUID.randomUUID();
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.DONE_WITH_ISSUES, null, "900", false)));
        when(contentStore.findPoints(COMPANY, id))
                .thenReturn(List.of(
                        point(id, 1, OrderPointType.PICKUP, OrderPointStatus.DONE),
                        point(id, 2, OrderPointType.DELIVERY, OrderPointStatus.DONE),
                        point(id, 3, OrderPointType.DELIVERY, OrderPointStatus.FAILED)));

        var row = createReturn(id);

        var inserted = ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore, times(2)).insertPoint(eq(COMPANY), inserted.capture(), any(), eq(USER));
        assertThat(inserted.getAllValues())
                .extracting(OrderStore.OrderPointRow::addressText)
                .containsExactly("Địa chỉ 3", "Địa chỉ 1");
        assertThat(row.totalWeightKg())
                .as("chỉ trả một phần nên không chép tổng")
                .isNull();
    }

    /** Đ-63 mục 8, TC-204-U5: phần hàng đã có đơn trả riêng thì đơn trả sau không chép tổng của cả đơn. */
    @Test
    void BR06_secondReturnOrderHasNoTotals() {
        var id = UUID.randomUUID();
        UUID trip = UUID.randomUUID();
        var pickup = attempt(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.DONE, trip);
        var failed = attempt(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED, trip);
        var open = attempt(id, 3, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED, null);
        var failedToo = attempt(id, 3, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED, trip);

        // chưa có đơn trả nào, hoặc đơn trả trước đã huỷ
        when(store.hasReturnOrder(COMPANY, id)).thenReturn(false);
        assertThat(returnWeight(id, pickup, failed, open)).isEqualByComparingTo("500");
        assertThat(failedReturnWeight(id, pickup, failed, failedToo)).isEqualByComparingTo("500");

        when(store.hasReturnOrder(COMPANY, id)).thenReturn(true);
        assertThat(returnWeight(id, pickup, failed, open)).as("huỷ muộn").isNull();
        assertThat(failedReturnWeight(id, pickup, failed, failedToo))
                .as("điểm giao sau cũng thất bại")
                .isNull();
    }

    /** Đ-63 mục 8, TC-204-U5: lượt giao trước đã giao một phần thì không biết còn bao nhiêu. */
    @Test
    void BR06_returnAfterAPartialDeliveryHasNoTotals() {
        var id = UUID.randomUUID();
        UUID trip = UUID.randomUUID();
        var pickup = attempt(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.DONE, trip);
        var partly = attempt(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.DONE_WITH_ISSUES, trip);

        assertThat(failedReturnWeight(
                        id, pickup, partly, attempt(id, 2, OrderPointType.DELIVERY, 2, OrderPointStatus.FAILED, trip)))
                .isNull();
        assertThat(returnWeight(
                        id,
                        pickup,
                        partly,
                        attempt(id, 2, OrderPointType.DELIVERY, 2, OrderPointStatus.UNPLANNED, null)))
                .isNull();
    }

    /** Đ-63 mục 8, TC-204-U5: không biết xe chở phần nào của đơn nhiều điểm lấy thì để trống tổng. */
    @Test
    void BR06_returnOfUnknownQuantitiesHasNoTotals() {
        UUID tripA = UUID.randomUUID();
        UUID tripB = UUID.randomUUID();
        var id = UUID.randomUUID();
        var loaded = attempt(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.DONE, tripA);
        var delivery = attempt(id, 3, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED, null);

        assertThat(returnWeight(id, loaded, secondPickup(id, OrderPointStatus.DONE, tripB), delivery))
                .as("hàng ở hai xe")
                .isNull();
        for (var status : List.of(OrderPointStatus.FAILED, OrderPointStatus.UNPLANNED, OrderPointStatus.CANCELLED)) {
            assertThat(returnWeight(id, loaded, secondPickup(id, status, tripA), delivery))
                    .as("điểm lấy thứ hai " + status)
                    .isNull();
        }
        var redelivery = attempt(id, 3, OrderPointType.DELIVERY, 2, OrderPointStatus.UNPLANNED, null);
        assertThat(returnWeight(id, loaded, secondPickup(id, OrderPointStatus.DONE, tripA), redelivery))
                .as("lượt giao lại có thể đã sang chuyến khác")
                .isNull();
    }

    @Test
    void BR06_returnOfAllGoodsOnOneTripCopiesTheTotals() {
        UUID trip = UUID.randomUUID();
        var id = UUID.randomUUID();
        var loaded = attempt(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.DONE, trip);
        var delivery = attempt(id, 3, OrderPointType.DELIVERY, 1, OrderPointStatus.UNPLANNED, null);

        for (var status : List.of(OrderPointStatus.DONE, OrderPointStatus.DONE_WITH_ISSUES)) {
            assertThat(returnWeight(id, loaded, secondPickup(id, status, trip), delivery))
                    .isEqualByComparingTo("500");
        }
        // đơn một điểm lấy giữ như cũ, kể cả khi đã hẹn giao lại
        var redelivery = attempt(id, 3, OrderPointType.DELIVERY, 2, OrderPointStatus.UNPLANNED, null);
        assertThat(returnWeight(id, loaded, redelivery)).isEqualByComparingTo("500");
        // giao thất bại mà tài xế chưa bấm hoàn thành lấy hàng (chủ dự án, 2026-12-24)
        assertThat(failedReturnWeight(
                        id,
                        attempt(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.IN_PROGRESS, trip),
                        attempt(id, 3, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED, trip)))
                .isEqualByComparingTo("500");
    }

    private BigDecimal failedReturnWeight(UUID id, OrderStore.OrderPointRow... points) {
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.FAILED, null, "500", false)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(points));
        return createReturn(id).totalWeightKg();
    }

    private BigDecimal returnWeight(UUID id, OrderStore.OrderPointRow... points) {
        when(store.findByIdForUpdate(COMPANY, id))
                .thenReturn(Optional.of(order(id, OrderStatus.CANCELLED, null, "500", true)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(List.of(points));
        return createReturn(id).totalWeightKg();
    }

    private static OrderStore.OrderPointRow secondPickup(UUID id, OrderPointStatus status, UUID tripId) {
        return attempt(id, 2, OrderPointType.PICKUP, 1, status, tripId);
    }

    @Test
    void replayedStopTaskChangedIsIgnored() {
        var registry = mock(ProcessedEventRegistry.class);
        var listener = new StopTaskChangedListener(registry, store, contentStore, recalculator, clock, ids, events);
        var event = new StopTaskChanged(
                UUID.randomUUID(),
                NOW,
                COMPANY,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "DONE",
                "IN_PROGRESS",
                null);
        when(registry.firstTime(StopTaskChangedListener.LISTENER_NAME, event.eventId()))
                .thenReturn(false);

        listener.on(event);

        verify(contentStore, never()).updatePointFromStopTask(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void stopTaskChangedPassesItsOccurredAtSoOlderEventsCanBeSkipped() {
        var registry = mock(ProcessedEventRegistry.class);
        var listener = new StopTaskChangedListener(registry, store, contentStore, recalculator, clock, ids, events);
        UUID orderId = UUID.randomUUID();
        UUID pointId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        Instant occurredAt = NOW.minusSeconds(90);
        var event = new StopTaskChanged(
                UUID.randomUUID(),
                occurredAt,
                COMPANY,
                orderId,
                pointId,
                UUID.randomUUID(),
                tripId,
                "PENDING",
                "DISPATCHED",
                null);
        when(registry.firstTime(StopTaskChangedListener.LISTENER_NAME, event.eventId()))
                .thenReturn(true);
        when(store.findByIdForUpdate(COMPANY, orderId))
                .thenReturn(Optional.of(order(orderId, OrderStatus.ASSIGNED, null, "1000.00", false)));

        listener.on(event);

        verify(contentStore)
                .updatePointFromStopTask(COMPANY, pointId, OrderPointStatus.PLANNED, tripId, null, occurredAt, NOW);
    }

    /** BR-05, Đ-63: huỷ điểm lấy hẹn lại trước khi tính trạng thái, rồi báo cho dispatch. */
    @ParameterizedTest
    @EnumSource(names = {"DONE", "FAILED"})
    void BR05_lastDeliveryGivesUpTheRearrangedPickupBeforeRecalculating(OrderPointStatus ended) {
        var registry = mock(ProcessedEventRegistry.class);
        var spied = mock(OrderStatusRecalculator.class);
        var listener = new StopTaskChangedListener(registry, store, contentStore, spied, clock, ids, events);
        UUID orderId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        var delivery = attempt(orderId, 2, OrderPointType.DELIVERY, 1, ended, tripId);
        var retry = attempt(orderId, 1, OrderPointType.PICKUP, 2, OrderPointStatus.UNPLANNED, null);
        when(registry.firstTime(any(), any())).thenReturn(true);
        when(store.findByIdForUpdate(COMPANY, orderId))
                .thenReturn(Optional.of(order(orderId, OrderStatus.IN_TRANSIT, null, "1000.00", false)));
        when(contentStore.findPoints(COMPANY, orderId))
                .thenReturn(List.of(
                        attempt(orderId, 1, OrderPointType.PICKUP, 1, OrderPointStatus.FAILED, tripId),
                        retry,
                        delivery));

        listener.on(new StopTaskChanged(
                UUID.randomUUID(),
                NOW,
                COMPANY,
                orderId,
                delivery.id(),
                UUID.randomUUID(),
                tripId,
                ended.name(),
                "IN_PROGRESS",
                null));

        var order = org.mockito.Mockito.inOrder(contentStore, spied);
        order.verify(contentStore).cancelPoint(COMPANY, retry.id(), NOW, null);
        order.verify(spied).recalculate(COMPANY, orderId);
        var published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue())
                .isInstanceOfSatisfying(vn.anlogistics.tms.shared.events.order.RearrangedPickupStranded.class, e -> {
                    assertThat(e.orderPointId()).isEqualTo(retry.id());
                    assertThat(e.tripId()).isEqualTo(tripId);
                    assertThat(e.pointCancelled()).isTrue();
                    assertThat(e.deliveryFailed()).isEqualTo(ended == OrderPointStatus.FAILED);
                });
    }

    private static OrderStore.OrderPointRow attempt(
            UUID orderId, int seq, OrderPointType type, int attemptNo, OrderPointStatus status, UUID tripId) {
        return new OrderStore.OrderPointRow(
                UUID.randomUUID(),
                orderId,
                (short) seq,
                type,
                (short) attemptNo,
                null,
                null,
                null,
                "Kho A",
                null,
                null,
                null,
                null,
                null,
                null,
                status,
                tripId,
                null);
    }

    /** Đ-77: khách đã lưu trữ không nhận đơn mới, kể cả đơn sinh từ mẫu định kỳ (dùng chung đường tạo). */
    @Test
    void BR01_archivedCustomerGetsNoNewOrder() {
        when(masterdata.customerArchived(COMPANY, CUSTOMER)).thenReturn(true);
        var creation = new OrderCreationService(store, contentStore, masterdata, codes, ids, clock, events);
        var command = new CreateOrderUseCase.CreateOrderCommand(
                null,
                OrderType.DELIVERY,
                CUSTOMER,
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
                List.of(input(1, OrderPointType.PICKUP), input(2, OrderPointType.DELIVERY)),
                List.of());

        assertThatThrownBy(() -> creation.create(COMPANY, USER, command))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.details().getFirst().code()).isEqualTo("CUSTOMER_ARCHIVED"));
        verify(store, never()).insertOrder(any(), any());
    }

    private static CreateOrderUseCase.PointInput input(int seq, OrderPointType type) {
        return new CreateOrderUseCase.PointInput(
                (short) seq, type, null, null, "Địa chỉ " + seq, null, null, null, null, null, null);
    }
}
