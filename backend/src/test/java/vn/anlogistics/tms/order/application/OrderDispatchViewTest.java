package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderSearchStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.CompanyContext;

/** {@code OrderApi.dispatchViews}: dữ liệu {@code dispatch} cần để lập chuyến và giấy vận tải. */
class OrderDispatchViewTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z");

    private final OrderStore store = mock(OrderStore.class);
    private final OrderSearchStore searchStore = mock(OrderSearchStore.class);
    private final OrderContentStore contentStore = mock(OrderContentStore.class);
    private final OrderFacade facade = new OrderFacade(
            mock(CompanyContext.class), store, searchStore, contentStore, mock(OrderReturnService.class));

    @Test
    void returnsLatestAttemptOfEachPointWithContactInRequestedOrder() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        var pickup = point(first, 1, OrderPointType.PICKUP, 1, OrderPointStatus.UNPLANNED);
        var failed = point(first, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED);
        var retry = point(first, 2, OrderPointType.DELIVERY, 2, OrderPointStatus.UNPLANNED);
        given(first, "DH-2612-00001", List.of(pickup, failed, retry));
        given(second, "DH-2612-00002", List.of());

        var views = facade.dispatchViews(COMPANY, List.of(second, first));

        assertThat(views).extracting(v -> v.code()).containsExactly("DH-2612-00002", "DH-2612-00001");
        assertThat(views.get(1).points()).extracting(p -> p.id()).containsExactly(pickup.id(), retry.id());
        assertThat(views.get(1).points().get(0).contactPhone()).isEqualTo("0901000001");
        assertThat(views.get(1).cargoDescription()).isEqualTo("Gạo bao");
    }

    /** Đ-41 mục 5, Đ-63: lượt lấy lại không phải lượt giao lại. */
    @Test
    void DEC08_secondPickupIsNotARedelivery() {
        UUID id = UUID.randomUUID();
        var retry = point(id, 2, OrderPointType.DELIVERY, 2, OrderPointStatus.DONE);
        given(
                id,
                "DH-2612-00003",
                List.of(
                        point(id, 1, OrderPointType.PICKUP, 1, OrderPointStatus.FAILED),
                        point(id, 1, OrderPointType.PICKUP, 2, OrderPointStatus.DONE),
                        point(id, 2, OrderPointType.DELIVERY, 1, OrderPointStatus.FAILED),
                        retry));

        assertThat(facade.billingViews(COMPANY, List.of(id)).getFirst().redeliveries())
                .extracting(r -> r.orderPointId())
                .containsExactly(retry.id());
    }

    @Test
    void skipsOrdersThatDoNotExistInTheCompany() {
        UUID unknown = UUID.randomUUID();
        when(store.findById(COMPANY, unknown)).thenReturn(Optional.empty());

        assertThat(facade.dispatchViews(COMPANY, List.of(unknown))).isEmpty();
    }

    private void given(UUID id, String code, List<OrderStore.OrderPointRow> points) {
        when(store.findById(COMPANY, id)).thenReturn(Optional.of(order(id, code)));
        when(contentStore.findPoints(COMPANY, id)).thenReturn(points);
        when(contentStore.findItems(COMPANY, id)).thenReturn(List.of());
    }

    private static OrderStore.OrderRow order(UUID id, String code) {
        return new OrderStore.OrderRow(
                id,
                COMPANY,
                null,
                code,
                OrderType.DELIVERY,
                UUID.randomUUID(),
                null,
                null,
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                "Gạo bao",
                new BigDecimal("1000.00"),
                null,
                100,
                null,
                false,
                false,
                OrderStatus.UNASSIGNED,
                null,
                null,
                null,
                null,
                false,
                null,
                NOW,
                NOW,
                0L);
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
                "Kho Long Hậu",
                10.7,
                106.7,
                "Anh Tư",
                "0901000001",
                null,
                null,
                status,
                null,
                null);
    }
}
