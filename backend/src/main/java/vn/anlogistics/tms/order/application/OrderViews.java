package vn.anlogistics.tms.order.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.OrderStore;

/** Dữ liệu đơn trả về cho {@code web/} (tên record duy nhất để không đụng schema OpenAPI). */
public final class OrderViews {

    private OrderViews() {}

    public record OrderPointView(
            UUID id,
            short seq,
            OrderPointType type,
            short attemptNo,
            @Nullable UUID previousPointId,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo,
            OrderPointStatus status,
            @Nullable UUID tripId,
            @Nullable FailureParty failureParty) {

        static OrderPointView from(OrderStore.OrderPointRow r) {
            return new OrderPointView(
                    r.id(),
                    r.seq(),
                    r.type(),
                    r.attemptNo(),
                    r.previousPointId(),
                    r.partyId(),
                    r.locationId(),
                    r.addressText(),
                    r.lat(),
                    r.lng(),
                    r.contactName(),
                    r.contactPhone(),
                    r.windowFrom(),
                    r.windowTo(),
                    r.status(),
                    r.tripId(),
                    r.failureParty());
        }
    }

    public record OrderItemView(
            UUID id,
            short seq,
            @Nullable String sku,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {

        static OrderItemView from(OrderStore.OrderItemRow r) {
            return new OrderItemView(
                    r.id(), r.seq(), r.sku(), r.name(), r.unit(), r.quantity(), r.weightKg(), r.volumeM3());
        }
    }

    public record OrderSummaryView(
            UUID id,
            @Nullable UUID branchId,
            String code,
            OrderType type,
            UUID customerId,
            @Nullable UUID contractId,
            @Nullable String customerRef,
            SourceChannel sourceChannel,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPackages,
            @Nullable Integer totalPallets,
            boolean paperworkRequired,
            boolean paperworkReturnRequired,
            OrderStatus status,
            @Nullable UUID parentOrderId,
            @Nullable UUID returnOfOrderId,
            boolean lateCancel,
            Instant createdAt,
            long version,
            @Nullable UUID recurringOrderId) {

        /** Đơn sinh từ mẫu định kỳ nào (ORD-06); chỉ các use case đọc điền. */
        OrderSummaryView withRecurringOrderId(@Nullable UUID recurringId) {
            return new OrderSummaryView(
                    id,
                    branchId,
                    code,
                    type,
                    customerId,
                    contractId,
                    customerRef,
                    sourceChannel,
                    totalWeightKg,
                    totalVolumeM3,
                    totalPackages,
                    totalPallets,
                    paperworkRequired,
                    paperworkReturnRequired,
                    status,
                    parentOrderId,
                    returnOfOrderId,
                    lateCancel,
                    createdAt,
                    version,
                    recurringId);
        }

        static OrderSummaryView from(OrderStore.OrderRow r) {
            return new OrderSummaryView(
                    r.id(),
                    r.branchId(),
                    r.code(),
                    r.type(),
                    r.customerId(),
                    r.contractId(),
                    r.customerRef(),
                    r.sourceChannel(),
                    r.totalWeightKg(),
                    r.totalVolumeM3(),
                    r.totalPackages(),
                    r.totalPallets(),
                    r.paperworkRequired(),
                    r.paperworkReturnRequired(),
                    r.status(),
                    r.parentOrderId(),
                    r.returnOfOrderId(),
                    r.lateCancel(),
                    r.createdAt(),
                    r.version(),
                    null);
        }
    }

    public record OrderDetailView(
            OrderSummaryView order,
            @Nullable String requestedBy,
            @Nullable Instant requestedAt,
            @Nullable UUID requiredVehicleTypeId,
            @Nullable String requiredBodyType,
            @Nullable String cargoDescription,
            @Nullable Instant cancelledAt,
            @Nullable String cancelReasonCode,
            @Nullable String notes,
            List<OrderPointView> points,
            List<OrderItemView> items,
            List<OrderSummaryView> children) {

        static OrderDetailView of(
                OrderStore.OrderRow r, List<OrderStore.OrderPointRow> points, List<OrderStore.OrderItemRow> items) {
            return new OrderDetailView(
                    OrderSummaryView.from(r),
                    r.requestedBy(),
                    r.requestedAt(),
                    r.requiredVehicleTypeId(),
                    r.requiredBodyType(),
                    r.cargoDescription(),
                    r.cancelledAt(),
                    r.cancelReasonCode(),
                    r.notes(),
                    points.stream().map(OrderPointView::from).toList(),
                    items.stream().map(OrderItemView::from).toList(),
                    List.of());
        }

        OrderDetailView withRecurringOrderId(@Nullable UUID recurringId) {
            return new OrderDetailView(
                    order.withRecurringOrderId(recurringId),
                    requestedBy,
                    requestedAt,
                    requiredVehicleTypeId,
                    requiredBodyType,
                    cargoDescription,
                    cancelledAt,
                    cancelReasonCode,
                    notes,
                    points,
                    items,
                    children);
        }

        /** Đơn con của đơn đã tách; chỉ {@code GET /orders/{id}} điền, để giao diện tính phần còn lại (BR-03). */
        OrderDetailView withChildren(List<OrderStore.OrderRow> rows) {
            return new OrderDetailView(
                    order,
                    requestedBy,
                    requestedAt,
                    requiredVehicleTypeId,
                    requiredBodyType,
                    cargoDescription,
                    cancelledAt,
                    cancelReasonCode,
                    notes,
                    points,
                    items,
                    rows.stream().map(OrderSummaryView::from).toList());
        }
    }
}
