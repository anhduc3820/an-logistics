package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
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
    private final OrderCreationService creation;

    CreateOrderUseCase(CompanyContext context, OrderCreationService creation) {
        this.context = context;
        this.creation = creation;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public OrderViews.OrderDetailView handle(CreateOrderCommand cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        return creation.create(companyId, actorId, cmd);
    }
}
