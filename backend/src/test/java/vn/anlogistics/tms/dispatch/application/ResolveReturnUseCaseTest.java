package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;

class ResolveReturnUseCaseTest {

    private final CompanyContext context = mock(CompanyContext.class);
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final ReturnCargo cargo = mock(ReturnCargo.class);
    private final OrderApi orders = mock(OrderApi.class);

    private final ResolveReturnUseCase useCase = new ResolveReturnUseCase(
            context,
            store,
            cargo,
            orders,
            mock(vn.anlogistics.tms.masterdata.MasterdataApi.class),
            Clock.fixed(Instant.parse("2026-12-10T01:00:00Z"), ZoneOffset.UTC),
            mock(ApplicationEventPublisher.class));

    private final UUID company = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID workItem = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();
    private final UUID point = UUID.randomUUID();

    private WorkItemStore.ReturnContext givenItem(UUID returnOrderId) {
        var actor = new Actor(user, company, java.util.Set.of());
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor()).thenReturn(Optional.of(actor));
        var row = mock(WorkItemStore.Row.class, org.mockito.Mockito.RETURNS_MOCKS);
        when(row.status()).thenReturn(vn.anlogistics.tms.dispatch.domain.WorkItemStatus.OPEN);
        when(row.version()).thenReturn(1L);
        when(store.findById(company, workItem)).thenReturn(Optional.of(row));
        var item = new WorkItemStore.ReturnContext(
                workItem,
                UUID.randomUUID(),
                order,
                UUID.randomUUID(),
                null,
                null,
                "DriverEvent",
                UUID.randomUUID(),
                returnOrderId);
        when(store.findReturnContext(company, workItem)).thenReturn(Optional.of(item));
        when(store.close(eq(company), eq(workItem), eq(1L), any(), any(), eq(user)))
                .thenReturn(true);
        return item;
    }

    @Test
    void BR06_switchFromAutoAttachCancelsDraftReturn() {
        UUID returnOrder = UUID.randomUUID();
        var item = givenItem(returnOrder);
        when(cargo.cargoOf(company, item))
                .thenReturn(
                        Optional.of(new ReturnCargo.Cargo(order, UUID.randomUUID(), UUID.randomUUID(), point, null)));

        useCase.handle(new ResolveReturnUseCase.Command(workItem, ResolveReturnUseCase.Mode.REDELIVER, null, 1L));

        verify(orders).cancelReturnOrder(company, returnOrder, user);
        verify(orders).redeliver(company, order, point, user);
    }

    @Test
    void BR06_autoAttachedReturnCanBeConfirmedOrMadeManual() {
        UUID returnOrder = UUID.randomUUID();
        var item = givenItem(returnOrder);
        when(cargo.cargoOf(company, item))
                .thenReturn(
                        Optional.of(new ReturnCargo.Cargo(order, UUID.randomUUID(), UUID.randomUUID(), null, null)));

        useCase.handle(new ResolveReturnUseCase.Command(workItem, ResolveReturnUseCase.Mode.ATTACH_TO_TRIP, null, 1L));
        verify(cargo, never()).attach(any(), any(), any(), any(), any());
        verify(orders, never()).cancelReturnOrder(any(), any(), any());

        useCase.handle(new ResolveReturnUseCase.Command(workItem, ResolveReturnUseCase.Mode.MANUAL, null, 1L));
        verify(orders).cancelReturnOrder(company, returnOrder, user);
    }

    @Test
    void BR06_resolveReturnRefusedWhenNoGoodsOnBoard() {
        var item = givenItem(null);
        when(cargo.cargoOf(company, item)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.handle(
                        new ResolveReturnUseCase.Command(workItem, ResolveReturnUseCase.Mode.ATTACH_TO_TRIP, null, 1L)))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(cargo, never()).attach(any(), any(), any(), any(), any());
    }
}
