package vn.anlogistics.tms.order.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;

/** Cài đặt {@link OrderApi} cho {@code dispatch} (P09/P10/P13). */
@Component
class OrderFacade implements OrderApi {

    private final CompanyContext context;
    private final OrderStore store;
    private final OrderReturnService returnService;

    OrderFacade(CompanyContext context, OrderStore store, OrderReturnService returnService) {
        this.context = context;
        this.store = store;
        this.returnService = returnService;
    }

    @Override
    public boolean isOrderAssignable(UUID companyId, UUID orderId) {
        return store.findById(companyId, orderId)
                .map(o -> !o.status().isTerminal()
                        && o.status() != OrderStatus.CANCELLED
                        && !store.hasChildOrders(companyId, orderId))
                .orElse(false);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID createReturnOrder(UUID companyId, ReturnOrderRequest request) {
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        List<String> photos = request.photoKeys();
        return returnService
                .create(
                        companyId,
                        actorId,
                        request.originalOrderId(),
                        request.reasonCode(),
                        request.reasonNote(),
                        photos)
                .id();
    }
}
