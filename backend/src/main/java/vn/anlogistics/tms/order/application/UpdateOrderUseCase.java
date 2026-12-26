package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderSplitPolicy;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-01/ORD-03: sửa đơn ({@code PUT /orders/{id}}); BR-04: bắt buộc lý do nhóm {@code ORDER_EDIT}. */
@Component
public class UpdateOrderUseCase {

    public record UpdateOrderCommand(
            UUID orderId,
            @Nullable UUID branchId,
            @Nullable UUID contractId,
            @Nullable String customerRef,
            SourceChannel sourceChannel,
            @Nullable String requestedBy,
            @Nullable Instant requestedAt,
            @Nullable UUID requiredVehicleTypeId,
            @Nullable String requiredBodyType,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPackages,
            @Nullable Integer totalPallets,
            @Nullable String notes,
            List<CreateOrderUseCase.PointInput> points,
            List<CreateOrderUseCase.ItemInput> items,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            long version) {}

    private final CompanyContext context;
    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final MasterdataApi masterdataApi;
    private final SettingsApi settingsApi;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    UpdateOrderUseCase(
            CompanyContext context,
            OrderStore store,
            OrderContentStore contentStore,
            MasterdataApi masterdataApi,
            SettingsApi settingsApi,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.contentStore = contentStore;
        this.masterdataApi = masterdataApi;
        this.settingsApi = settingsApi;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public OrderViews.OrderDetailView handle(UpdateOrderCommand cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findByIdForUpdate(companyId, cmd.orderId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.isPeriodLocked(companyId, existing.id())) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        if (existing.status().isTerminal() || store.hasChildOrders(companyId, existing.id())) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        // BR-04: sửa đơn bắt buộc lý do thuộc nhóm ORDER_EDIT
        String reasonCode = OrderSupport.requireReason(
                        settingsApi, companyId, "ORDER_EDIT", cmd.reasonCode(), cmd.reasonNote())
                .code();
        OrderSupport.validate(
                masterdataApi, companyId, existing.customerId(), cmd.contractId(), cmd.points(), cmd.items());

        OrderSupport.requireNonNegative(
                "total.", cmd.totalWeightKg(), cmd.totalVolumeM3(), cmd.totalPackages(), cmd.totalPallets());
        requireWithinParent(companyId, existing, cmd);
        // Đ-35: đơn đã vào chuyến (hoặc đã hẹn lại) không đổi được điểm và dòng hàng
        boolean contentEditable = existing.status() == OrderStatus.UNASSIGNED;
        if (!contentEditable) {
            requireSameContent(companyId, existing.id(), cmd);
        }
        var before = contentOf(companyId, existing);

        Instant now = Instant.now(clock);
        var updatedRow = new OrderStore.OrderRow(
                existing.id(),
                companyId,
                cmd.branchId(),
                existing.code(),
                existing.type(),
                existing.customerId(),
                cmd.contractId(),
                cmd.customerRef(),
                cmd.sourceChannel(),
                cmd.requestedBy(),
                cmd.requestedAt(),
                cmd.requiredVehicleTypeId(),
                cmd.requiredBodyType(),
                cmd.cargoDescription(),
                cmd.totalWeightKg(),
                cmd.totalVolumeM3(),
                cmd.totalPackages(),
                cmd.totalPallets(),
                existing.paperworkRequired(),
                existing.paperworkReturnRequired(),
                existing.status(),
                existing.parentOrderId(),
                existing.returnOfOrderId(),
                existing.cancelledAt(),
                existing.cancelReasonCode(),
                existing.lateCancel(),
                cmd.notes(),
                existing.createdAt(),
                now,
                existing.version() + 1);
        if (store.updateOrder(updatedRow, cmd.version(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }

        if (contentEditable) {
            replacePoints(companyId, existing.id(), cmd.points(), now, actorId);
            replaceItems(companyId, existing.id(), cmd.items(), now, actorId);
        }

        events.publishEvent(new OrderUpdated(
                ids.newId(),
                now,
                companyId,
                existing.id(),
                reasonCode,
                existing.code(),
                OrderSupport.pointInfos(contentStore.findPoints(companyId, existing.id()))));
        var points = contentStore.findPoints(companyId, existing.id());
        var items = contentStore.findItems(companyId, existing.id());
        events.publishEvent(new AuditRecord(
                companyId,
                "ORDER_UPDATED",
                "Order",
                existing.id(),
                before,
                new OrderAudit(updatedRow, points.stream().map(AuditPoint::of).toList(), items),
                reasonCode,
                cmd.reasonNote()));
        return OrderViews.OrderDetailView.of(updatedRow, points, items);
    }

    /** BR-03: sửa đơn con không được làm tổng các đơn con vượt đơn cha. */
    private void requireWithinParent(UUID companyId, OrderStore.OrderRow order, UpdateOrderCommand cmd) {
        UUID parentId = order.parentOrderId();
        if (parentId == null) {
            return;
        }
        var parent = store.findByIdForUpdate(companyId, parentId).orElseThrow();
        var siblings = store.findChildOrders(companyId, parentId).stream()
                .filter(c -> !c.id().equals(order.id()) && c.status() != OrderStatus.CANCELLED)
                .map(c -> new OrderSplitPolicy.Quantities(
                        c.totalWeightKg(), c.totalVolumeM3(), c.totalPackages(), c.totalPallets()))
                .toList();
        var violations = OrderSplitPolicy.check(
                new OrderSplitPolicy.Quantities(
                        parent.totalWeightKg(), parent.totalVolumeM3(), parent.totalPackages(), parent.totalPallets()),
                siblings,
                List.of(new OrderSplitPolicy.Quantities(
                        cmd.totalWeightKg(), cmd.totalVolumeM3(), cmd.totalPackages(), cmd.totalPallets())));
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.SPLIT_EXCEEDS_PARENT, violations);
        }
    }

    /** Giá trị trước/sau trong nhật ký (BR-30); không ghi tên và số điện thoại người liên hệ. */
    record OrderAudit(OrderStore.OrderRow order, List<AuditPoint> points, List<OrderStore.OrderItemRow> items) {}

    record AuditPoint(
            short seq,
            String type,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {

        static AuditPoint of(OrderStore.OrderPointRow p) {
            return new AuditPoint(
                    p.seq(),
                    p.type().name(),
                    p.partyId(),
                    p.locationId(),
                    p.addressText(),
                    p.windowFrom(),
                    p.windowTo());
        }
    }

    private OrderAudit contentOf(UUID companyId, OrderStore.OrderRow order) {
        return new OrderAudit(
                order,
                contentStore.findPoints(companyId, order.id()).stream()
                        .map(AuditPoint::of)
                        .toList(),
                contentStore.findItems(companyId, order.id()));
    }

    private void replacePoints(
            UUID companyId, UUID orderId, List<CreateOrderUseCase.PointInput> inputs, Instant now, UUID actorId) {
        var bySeq = contentStore.findAllPoints(companyId, orderId).stream()
                .filter(p -> p.attemptNo() == 1)
                .collect(Collectors.toMap(OrderStore.OrderPointRow::seq, Function.identity()));
        for (var row : OrderSupport.pointRows(ids, orderId, inputs)) {
            var old = bySeq.remove(row.seq());
            if (old == null) {
                contentStore.insertPoint(companyId, row, now, actorId);
            } else {
                contentStore.updatePoint(companyId, OrderSupport.withId(row, old.id()), now, actorId);
            }
        }
        for (var removed : bySeq.values()) {
            if (removed.status() != OrderPointStatus.CANCELLED) {
                contentStore.cancelPoint(companyId, removed.id(), now, actorId);
            }
        }
    }

    private void replaceItems(
            UUID companyId, UUID orderId, List<CreateOrderUseCase.ItemInput> inputs, Instant now, UUID actorId) {
        var bySeq = contentStore.findItems(companyId, orderId).stream()
                .collect(Collectors.toMap(OrderStore.OrderItemRow::seq, Function.identity()));
        var added = new ArrayList<OrderStore.OrderItemRow>();
        for (var row : OrderSupport.itemRows(ids, orderId, inputs)) {
            var old = bySeq.remove(row.seq());
            if (old == null) {
                added.add(row);
            } else {
                contentStore.updateItem(companyId, OrderSupport.withId(row, old.id()), now, actorId);
            }
        }
        contentStore.insertItems(companyId, added, now, actorId);
        bySeq.values().forEach(removed -> contentStore.archiveItem(companyId, removed.id(), now, actorId));
    }

    private void requireSameContent(UUID companyId, UUID orderId, UpdateOrderCommand cmd) {
        var currentPoints = OrderSupport.latestAttempts(contentStore.findPoints(companyId, orderId)).stream()
                .map(OrderSupport::content)
                .toList();
        var requestedPoints = cmd.points().stream()
                .sorted(Comparator.comparingInt(CreateOrderUseCase.PointInput::seq))
                .map(OrderSupport::content)
                .toList();
        var currentItems = contentStore.findItems(companyId, orderId).stream()
                .map(OrderSupport::content)
                .toList();
        var requestedItems = cmd.items().stream()
                .sorted(Comparator.comparingInt(CreateOrderUseCase.ItemInput::seq))
                .map(OrderSupport::content)
                .toList();
        if (!currentPoints.equals(requestedPoints) || !currentItems.equals(requestedItems)) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
    }
}
