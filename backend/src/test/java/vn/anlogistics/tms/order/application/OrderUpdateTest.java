package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;

/** Sửa đơn (Đ-35): không xoá dòng; đơn đã vào chuyến không đổi được điểm và dòng hàng. */
class OrderUpdateTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-07T03:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final OrderStore store = mock(OrderStore.class);
    private final OrderContentStore contentStore = mock(OrderContentStore.class);
    private final MasterdataApi masterdata = mock(MasterdataApi.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final IdGenerator ids = UUID::randomUUID;
    private UpdateOrderUseCase useCase;

    @BeforeEach
    void setUp() {
        when(context.requireCompanyId()).thenReturn(COMPANY);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(USER, COMPANY, Set.of("DISPATCHER"))));
        when(settings.listActiveReasonCodes(COMPANY))
                .thenReturn(List.of(new SettingsApi.ReasonCodeSummary(
                        UUID.randomUUID(), "ORDER_EDIT", "TYPO", "TYPO", false, false, 1)));
        when(masterdata.customerExists(COMPANY, CUSTOMER)).thenReturn(true);
        when(store.updateOrder(any(), anyLong(), any(), any())).thenReturn(1);
        useCase = new UpdateOrderUseCase(
                context, store, contentStore, masterdata, settings, ids, Clock.fixed(NOW, ZoneOffset.UTC), events);
    }

    private void givenOrder(OrderStatus status) {
        when(store.findByIdForUpdate(COMPANY, ORDER))
                .thenReturn(Optional.of(new OrderStore.OrderRow(
                        ORDER,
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
                        null,
                        null,
                        null,
                        null,
                        false,
                        false,
                        status,
                        null,
                        null,
                        null,
                        null,
                        false,
                        null,
                        NOW,
                        NOW,
                        3L)));
    }

    private static OrderStore.OrderPointRow point(int seq, OrderPointType type, OrderPointStatus status) {
        return new OrderStore.OrderPointRow(
                UUID.randomUUID(),
                ORDER,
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

    private static CreateOrderUseCase.PointInput input(int seq, OrderPointType type, String address) {
        return new CreateOrderUseCase.PointInput(
                (short) seq, type, null, null, address, null, null, null, null, null, null);
    }

    private static UpdateOrderUseCase.UpdateOrderCommand command(
            String notes, List<CreateOrderUseCase.PointInput> points, List<CreateOrderUseCase.ItemInput> items) {
        return new UpdateOrderUseCase.UpdateOrderCommand(
                ORDER,
                null,
                null,
                "REF-1",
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
                notes,
                points,
                items,
                "TYPO",
                null,
                3L);
    }

    @Test
    void updateKeepsRowsAndCancelsRemovedPoints() {
        givenOrder(OrderStatus.UNASSIGNED);
        var first = point(1, OrderPointType.PICKUP, OrderPointStatus.UNPLANNED);
        var second = point(2, OrderPointType.DELIVERY, OrderPointStatus.UNPLANNED);
        var third = point(3, OrderPointType.DELIVERY, OrderPointStatus.UNPLANNED);
        when(contentStore.findAllPoints(COMPANY, ORDER)).thenReturn(List.of(first, second, third));
        var oldItem = new OrderStore.OrderItemRow(
                UUID.randomUUID(), ORDER, (short) 1, null, "Gạo", "bao", BigDecimal.ONE, null, null);
        when(contentStore.findItems(COMPANY, ORDER)).thenReturn(List.of(oldItem));

        useCase.handle(command(
                null,
                List.of(input(1, OrderPointType.PICKUP, "Kho mới"), input(2, OrderPointType.DELIVERY, "Địa chỉ 2")),
                List.of()));

        var updated = ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore, org.mockito.Mockito.times(2))
                .updatePoint(eq(COMPANY), updated.capture(), eq(NOW), eq(USER));
        assertThat(updated.getAllValues())
                .extracting(OrderStore.OrderPointRow::id)
                .containsExactly(first.id(), second.id());
        assertThat(updated.getAllValues().get(0).addressText()).isEqualTo("Kho mới");
        verify(contentStore).cancelPoint(COMPANY, third.id(), NOW, USER);
        verify(contentStore).archiveItem(COMPANY, oldItem.id(), NOW, USER);
        verify(contentStore, never()).insertPoint(any(), any(), any(), any());
    }

    @Test
    void updateReusesCancelledRowWhenSeqComesBack() {
        givenOrder(OrderStatus.UNASSIGNED);
        var cancelled = point(2, OrderPointType.DELIVERY, OrderPointStatus.CANCELLED);
        when(contentStore.findAllPoints(COMPANY, ORDER))
                .thenReturn(List.of(point(1, OrderPointType.PICKUP, OrderPointStatus.UNPLANNED), cancelled));

        useCase.handle(command(
                null,
                List.of(input(1, OrderPointType.PICKUP, "Địa chỉ 1"), input(2, OrderPointType.DELIVERY, "Địa chỉ 2")),
                List.of()));

        var updated = ArgumentCaptor.forClass(OrderStore.OrderPointRow.class);
        verify(contentStore, org.mockito.Mockito.times(2))
                .updatePoint(eq(COMPANY), updated.capture(), eq(NOW), eq(USER));
        assertThat(updated.getAllValues().get(1).id()).isEqualTo(cancelled.id());
        assertThat(updated.getAllValues().get(1).status()).isEqualTo(OrderPointStatus.UNPLANNED);
        verify(contentStore, never()).insertPoint(any(), any(), any(), any());
    }

    @Test
    void updateAssignedOrderRejectsPointChange() {
        givenOrder(OrderStatus.ASSIGNED);
        when(contentStore.findPoints(COMPANY, ORDER))
                .thenReturn(List.of(
                        point(1, OrderPointType.PICKUP, OrderPointStatus.PLANNED),
                        point(2, OrderPointType.DELIVERY, OrderPointStatus.PLANNED)));

        var changed = command(
                null,
                List.of(input(1, OrderPointType.PICKUP, "Địa chỉ 1"), input(2, OrderPointType.DELIVERY, "Nơi khác")),
                List.of());

        assertThatThrownBy(() -> useCase.handle(changed))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        verify(store, never()).updateOrder(any(), anyLong(), any(), any());
    }

    @Test
    void updateAssignedOrderAllowsHeaderChange() {
        givenOrder(OrderStatus.ASSIGNED);
        when(contentStore.findPoints(COMPANY, ORDER))
                .thenReturn(List.of(
                        point(1, OrderPointType.PICKUP, OrderPointStatus.PLANNED),
                        point(2, OrderPointType.DELIVERY, OrderPointStatus.PLANNED)));

        useCase.handle(command(
                "Ghi chú mới",
                List.of(input(1, OrderPointType.PICKUP, "Địa chỉ 1"), input(2, OrderPointType.DELIVERY, "Địa chỉ 2")),
                List.of()));

        verify(store).updateOrder(any(), eq(3L), eq(NOW), eq(USER));
        verify(contentStore, never()).updatePoint(any(), any(), any(), any());
        verify(contentStore, never()).cancelPoint(any(), any(), any(), any());
    }

    @Test
    void cancelledTripReleasesItsPoints() {
        assertThat(StopTaskChangedListener.mapStatus("PENDING", "CANCELLED")).isEqualTo(OrderPointStatus.UNPLANNED);
        assertThat(StopTaskChangedListener.mapStatus("PENDING", "DISPATCHED")).isEqualTo(OrderPointStatus.PLANNED);
    }
}
