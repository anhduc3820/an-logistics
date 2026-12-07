package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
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
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * ORD-01: tạo đơn hàng ({@code POST /orders}). BR-01, BR-02, Đ-24. Chống gửi trùng do {@code IdempotencyFilter} lo
 * (header {@code Idempotency-Key}).
 */
@Component
public class CreateOrderUseCase {

    public record PointInput(
            short seq,
            OrderPointType type,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {}

    public record ItemInput(
            short seq,
            @Nullable String sku,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {}

    public record CreateOrderCommand(
            @Nullable UUID branchId,
            OrderType type,
            UUID customerId,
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
            List<PointInput> points,
            List<ItemInput> items) {}

    private final CompanyContext context;
    private final OrderStore store;
    private final MasterdataApi masterdataApi;
    private final CodeGenerator codeGenerator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    CreateOrderUseCase(
            CompanyContext context,
            OrderStore store,
            MasterdataApi masterdataApi,
            CodeGenerator codeGenerator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.masterdataApi = masterdataApi;
        this.codeGenerator = codeGenerator;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public OrderViews.OrderDetailView handle(CreateOrderCommand cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (cmd.type() == OrderType.RETURN) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "type", "USE_RETURN_ENDPOINT", "Đơn trả hàng tạo qua /orders/{id}/return")));
        }
        OrderSupport.validate(masterdataApi, companyId, cmd.customerId(), cmd.contractId(), cmd.points(), cmd.items());

        OrderSupport.requireNonNegative(
                "total.", cmd.totalWeightKg(), cmd.totalVolumeM3(), cmd.totalPackages(), cmd.totalPallets());

        var proofRules = masterdataApi.findCustomerProofRules(companyId, cmd.customerId());
        boolean paperworkRequired = proofRules
                .map(MasterdataApi.CustomerProofRules::paperworkRequired)
                .orElse(false);
        boolean paperworkReturnRequired = proofRules
                .map(MasterdataApi.CustomerProofRules::paperworkReturnRequired)
                .orElse(false);

        Instant now = Instant.now(clock);
        UUID orderId = ids.newId();
        String code = codeGenerator.next(companyId, CodePrefix.DH);

        var orderRow = new OrderStore.OrderRow(
                orderId,
                companyId,
                cmd.branchId(),
                code,
                cmd.type(),
                cmd.customerId(),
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
                paperworkRequired,
                paperworkReturnRequired,
                OrderStatus.UNASSIGNED,
                null,
                null,
                null,
                null,
                false,
                cmd.notes(),
                now,
                now,
                0L);
        var pointRows = OrderSupport.pointRows(ids, orderId, cmd.points());
        var itemRows = OrderSupport.itemRows(ids, orderId, cmd.items());

        store.insertOrder(orderRow, actorId);
        store.insertPoints(companyId, pointRows, now, actorId);
        store.insertItems(companyId, itemRows, now, actorId);

        events.publishEvent(new OrderCreated(
                ids.newId(),
                now,
                companyId,
                orderId,
                code,
                cmd.type().name(),
                cmd.customerId(),
                paperworkRequired,
                paperworkReturnRequired));
        events.publishEvent(new AuditRecord(companyId, "ORDER_CREATED", "Order", orderId, null, orderRow, null, null));
        return OrderViews.OrderDetailView.of(orderRow, pointRows, itemRows);
    }
}
