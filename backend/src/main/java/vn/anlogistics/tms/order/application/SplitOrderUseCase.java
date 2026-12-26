package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderSplitPolicy;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCreated;
import vn.anlogistics.tms.shared.events.order.OrderSplit;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * ORD-02: tách đơn ({@code POST /orders/{id}/split}). BR-03: đơn con kế thừa khách, hợp đồng, mã tham chiếu, điểm;
 * tổng kg/m³/kiện/pallet không vượt đơn cha, vượt → 422 {@code SPLIT_EXCEEDS_PARENT}.
 */
@Component
public class SplitOrderUseCase {

    public record ChildInput(
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets,
            @Nullable String notes) {}

    public record Command(UUID orderId, List<ChildInput> children) {}

    private final CompanyContext context;
    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final CodeGenerator codeGenerator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    SplitOrderUseCase(
            CompanyContext context,
            OrderStore store,
            OrderContentStore contentStore,
            CodeGenerator codeGenerator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.contentStore = contentStore;
        this.codeGenerator = codeGenerator;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public List<OrderViews.OrderSummaryView> handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var parent = store.findByIdForUpdate(companyId, cmd.orderId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.isPeriodLocked(companyId, parent.id())) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        if (cmd.children().isEmpty()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("children", "MIN_CHILDREN", "Phải có ít nhất một đơn con")));
        }
        for (int i = 0; i < cmd.children().size(); i++) {
            var c = cmd.children().get(i);
            OrderSupport.requireNonNegative(
                    "children[" + i + "].", c.weightKg(), c.volumeM3(), c.packages(), c.pallets());
        }
        var parentPoints = contentStore.findPoints(companyId, parent.id());
        // Đơn con không tách tiếp; đơn đã gán chuyến hoặc đã kết thúc không tách được
        boolean splittable = parent.parentOrderId() == null
                && parent.status() == OrderStatus.UNASSIGNED
                && parentPoints.stream().allMatch(p -> p.status() == OrderPointStatus.UNPLANNED);
        if (!splittable) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }

        var existing = store.findChildOrders(companyId, parent.id()).stream()
                .filter(c -> c.status() != OrderStatus.CANCELLED)
                .map(c -> new OrderSplitPolicy.Quantities(
                        c.totalWeightKg(), c.totalVolumeM3(), c.totalPackages(), c.totalPallets()))
                .toList();
        var added = cmd.children().stream()
                .map(c -> new OrderSplitPolicy.Quantities(c.weightKg(), c.volumeM3(), c.packages(), c.pallets()))
                .toList();
        var violations = OrderSplitPolicy.check(
                new OrderSplitPolicy.Quantities(
                        parent.totalWeightKg(), parent.totalVolumeM3(), parent.totalPackages(), parent.totalPallets()),
                existing,
                added);
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.SPLIT_EXCEEDS_PARENT, violations);
        }

        Instant now = Instant.now(clock);
        var children = new ArrayList<OrderStore.OrderRow>();
        for (ChildInput in : cmd.children()) {
            UUID childId = ids.newId();
            String code = codeGenerator.next(companyId, CodePrefix.DH);
            var child = new OrderStore.OrderRow(
                    childId,
                    companyId,
                    parent.branchId(),
                    code,
                    parent.type(),
                    parent.customerId(),
                    parent.contractId(),
                    parent.customerRef(),
                    parent.sourceChannel(),
                    parent.requestedBy(),
                    parent.requestedAt(),
                    parent.requiredVehicleTypeId(),
                    parent.requiredBodyType(),
                    parent.cargoDescription(),
                    in.weightKg(),
                    in.volumeM3(),
                    in.packages(),
                    in.pallets(),
                    parent.paperworkRequired(),
                    parent.paperworkReturnRequired(),
                    OrderStatus.UNASSIGNED,
                    parent.id(),
                    null,
                    null,
                    null,
                    false,
                    in.notes() != null ? in.notes() : parent.notes(),
                    now,
                    now,
                    0L);
            store.insertOrder(child, actorId);
            for (var p : parentPoints) {
                contentStore.insertPoint(
                        companyId,
                        new OrderStore.OrderPointRow(
                                ids.newId(),
                                childId,
                                p.seq(),
                                p.type(),
                                (short) 1,
                                null,
                                p.partyId(),
                                p.locationId(),
                                p.addressText(),
                                p.lat(),
                                p.lng(),
                                p.contactName(),
                                p.contactPhone(),
                                p.windowFrom(),
                                p.windowTo(),
                                OrderPointStatus.UNPLANNED,
                                null,
                                null),
                        now,
                        actorId);
            }
            children.add(child);
            events.publishEvent(new OrderCreated(
                    ids.newId(),
                    now,
                    companyId,
                    childId,
                    code,
                    child.type().name(),
                    child.customerId(),
                    child.paperworkRequired(),
                    child.paperworkReturnRequired(),
                    OrderSupport.pointInfos(contentStore.findPoints(companyId, childId))));
        }
        // Tăng version đơn cha để người đang sửa bản cũ nhận VERSION_CONFLICT
        store.updateStatus(companyId, parent.id(), parent.status(), now, actorId);
        events.publishEvent(new OrderSplit(
                ids.newId(),
                now,
                companyId,
                parent.id(),
                children.stream().map(OrderStore.OrderRow::id).toList()));
        events.publishEvent(new AuditRecord(
                companyId,
                "ORDER_SPLIT",
                "Order",
                parent.id(),
                null,
                children.stream().map(OrderStore.OrderRow::code).toList(),
                null,
                null));
        return children.stream().map(OrderViews.OrderSummaryView::from).toList();
    }
}
