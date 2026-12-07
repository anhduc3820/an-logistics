package vn.anlogistics.tms.order.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.order.application.CreateOrderUseCase;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;

/** DTO yêu cầu và phản hồi cho API đơn hàng (đặt tên duy nhất để tránh đụng schema OpenAPI). */
public final class OrderDtos {

    private OrderDtos() {}

    public record OrderPointRequest(
            short seq,
            @NotNull OrderPointType type,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {

        CreateOrderUseCase.PointInput toInput() {
            return new CreateOrderUseCase.PointInput(
                    seq,
                    type,
                    partyId,
                    locationId,
                    addressText,
                    lat,
                    lng,
                    contactName,
                    contactPhone,
                    windowFrom,
                    windowTo);
        }
    }

    public record OrderItemRequest(
            short seq,
            @Nullable String sku,
            @NotBlank String name,
            @NotBlank String unit,
            @NotNull BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {

        CreateOrderUseCase.ItemInput toInput() {
            return new CreateOrderUseCase.ItemInput(seq, sku, name, unit, quantity, weightKg, volumeM3);
        }
    }

    public record CreateOrderRequest(
            @Nullable UUID branchId,
            @NotNull OrderType type,
            @NotNull UUID customerId,
            @Nullable UUID contractId,
            @Nullable String customerRef,
            @NotNull SourceChannel sourceChannel,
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
            @NotEmpty List<@Valid OrderPointRequest> points,
            @Nullable List<@Valid OrderItemRequest> items) {}

    public record UpdateOrderRequest(
            @Nullable UUID branchId,
            @Nullable UUID contractId,
            @Nullable String customerRef,
            @NotNull SourceChannel sourceChannel,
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
            @NotEmpty List<@Valid OrderPointRequest> points,
            @Nullable List<@Valid OrderItemRequest> items,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            long version) {}

    public record CancelOrderRequest(
            @Nullable String reasonCode, @Nullable String reasonNote, long version) {}

    public record RescheduleOrderRequest(
            @NotNull UUID pointId,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            long version) {}

    public record SplitChildRequest(
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets,
            @Nullable String notes) {}

    public record SplitOrderRequest(@NotEmpty List<@Valid SplitChildRequest> children) {}

    public record ReturnOrderRequest(
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            @Nullable List<String> photoKeys) {}

    public record ExportOrdersView(UUID jobId, String status) {}

    public record OrderUploadRequest(
            @NotBlank String contentType, @Positive long contentLength) {}

    public record OrderUploadView(String key, String url, Map<String, String> headers, Instant expiresAt) {}
}
