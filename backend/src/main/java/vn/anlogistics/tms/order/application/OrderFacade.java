package vn.anlogistics.tms.order.application;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderSearchStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;

/** Cài đặt {@link OrderApi} cho {@code dispatch} (P09/P10/P13). */
@Component
class OrderFacade implements OrderApi {

    private final CompanyContext context;
    private final OrderStore store;
    private final OrderSearchStore searchStore;
    private final OrderContentStore contentStore;
    private final OrderReturnService returnService;

    OrderFacade(
            CompanyContext context,
            OrderStore store,
            OrderSearchStore searchStore,
            OrderContentStore contentStore,
            OrderReturnService returnService) {
        this.context = context;
        this.store = store;
        this.searchStore = searchStore;
        this.contentStore = contentStore;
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
    public List<LockedOrder> lockForPlanning(UUID companyId, Collection<UUID> orderIds) {
        return store.lockAll(companyId, orderIds).stream()
                .map(o -> new LockedOrder(o.id(), o.code(), o.status() == OrderStatus.CANCELLED))
                .toList();
    }

    @Override
    public List<DispatchOrder> dispatchViews(UUID companyId, Collection<UUID> orderIds) {
        return orderIds.stream()
                .flatMap(id -> store.findById(companyId, id).stream())
                .map(o -> view(companyId, o))
                .toList();
    }

    @Override
    public List<UUID> orderIdsByCode(UUID companyId, String fragment) {
        return searchStore.findIdsByCode(companyId, fragment);
    }

    @Override
    public List<BillingView> billingViews(UUID companyId, Collection<UUID> orderIds) {
        return orderIds.stream()
                .flatMap(id -> store.findById(companyId, id).stream())
                .map(o -> billingView(companyId, o))
                .toList();
    }

    private BillingView billingView(UUID companyId, OrderStore.OrderRow order) {
        var points = contentStore.findPoints(companyId, order.id());
        var redeliveries = points.stream()
                .filter(p -> p.type() == OrderPointType.DELIVERY && p.attemptNo() > 1)
                .map(p -> new Redelivery(
                        p.id(),
                        points.stream()
                                .filter(prev -> prev.id().equals(p.previousPointId()))
                                .map(OrderStore.OrderPointRow::failureParty)
                                .filter(java.util.Objects::nonNull)
                                .map(Enum::name)
                                .findFirst()
                                .orElse(null)))
                .toList();
        return new BillingView(
                order.id(),
                order.totalWeightKg(),
                order.totalVolumeM3(),
                order.totalPackages(),
                order.totalPallets(),
                store.hasReturnOrder(companyId, order.id()),
                order.lateCancel(),
                redeliveries);
    }

    @Override
    public long countWaitingOrders(UUID companyId) {
        return searchStore.countWaiting(companyId);
    }

    @Override
    public List<WaitingOrder> waitingOrders(UUID companyId, int limit) {
        return searchStore.findWaiting(companyId, limit).stream()
                .map(w -> new WaitingOrder(
                        w.id(),
                        w.code(),
                        w.status(),
                        w.customerId(),
                        w.cargoDescription(),
                        w.totalWeightKg(),
                        w.totalVolumeM3(),
                        w.totalPallets(),
                        w.pickupAddress(),
                        w.pickupLocationId(),
                        w.deliveryAddress(),
                        w.deliveryLocationId()))
                .toList();
    }

    private DispatchOrder view(UUID companyId, OrderStore.OrderRow order) {
        var all = contentStore.findPoints(companyId, order.id());
        var latest = OrderSupport.latestAttempts(all);
        return new DispatchOrder(
                order.id(),
                order.code(),
                order.branchId(),
                order.customerId(),
                order.contractId(),
                order.cargoDescription(),
                order.totalWeightKg(),
                order.totalVolumeM3(),
                order.totalPackages(),
                order.totalPallets(),
                order.requiredBodyType(),
                latest.stream().map(OrderFacade::point).toList(),
                all.stream()
                        .filter(p -> !latest.contains(p))
                        .map(OrderFacade::point)
                        .toList(),
                contentStore.findItems(companyId, order.id()).stream()
                        .map(i -> new DispatchItem(i.id(), i.name(), i.unit(), i.quantity(), i.weightKg()))
                        .toList());
    }

    private static DispatchPoint point(OrderStore.OrderPointRow p) {
        return new DispatchPoint(
                p.id(),
                p.seq(),
                p.type().name(),
                p.status().name(),
                p.locationId(),
                p.addressText(),
                p.lat(),
                p.lng(),
                p.contactName(),
                p.contactPhone(),
                p.windowFrom(),
                p.windowTo());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public OnBoardReturn createOnBoardReturnOrder(UUID companyId, OnBoardReturnRequest request) {
        return returnService.createOnBoard(companyId, request);
    }

    @Override
    public List<UUID> activeReturnOrderIds(UUID companyId, UUID originalOrderId) {
        return store.findActiveReturnOrderIds(companyId, originalOrderId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelReturnOrder(UUID companyId, UUID returnOrderId, UUID actorId) {
        returnService.cancel(companyId, returnOrderId, actorId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void redeliver(UUID companyId, UUID orderId, UUID deliveryPointId, UUID actorId) {
        returnService.redeliver(companyId, orderId, deliveryPointId, actorId);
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
