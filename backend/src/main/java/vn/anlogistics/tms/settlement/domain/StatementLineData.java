package vn.anlogistics.tms.settlement.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Cấu trúc dữ liệu JSONB của {@code settlement.statement_lines.data} và từng phần tử trong
 * {@code settlement.statement_versions.lines} (RPT-01, RPT-02, ADR-13, Đ-07, Đ-08, Đ-43).
 */
public record StatementLineData(
        UUID orderId,
        String orderCode,
        @Nullable String customerRef,
        String orderType,
        String orderStatus,
        @Nullable Instant completedAt,
        boolean lateCancel,
        @Nullable String cancelReasonCode,
        @Nullable UUID parentOrderId,
        @Nullable UUID returnOfOrderId,
        List<UUID> returnOrderIds,
        @Nullable UUID tripId,
        @Nullable String tripCode,
        @Nullable String tripKind,
        boolean outsourced,
        @Nullable String vehiclePlate,
        @Nullable String vehicleTypeName,
        List<TripSummary> trips,
        List<String> pickupPlaces,
        List<String> deliveryPlaces,
        int stopCount,
        @Nullable BigDecimal totalKm,
        @Nullable BigDecimal loadedKm,
        @Nullable BigDecimal emptyKm,
        int overnightCount,
        @Nullable BigDecimal weightKg,
        @Nullable BigDecimal volumeM3,
        @Nullable Integer packages,
        @Nullable Integer pallets,
        int redeliveryCustomer,
        int redeliveryCompany,
        List<String> factFlags,
        @Nullable String paperworkStatus,
        @Nullable Instant paperworkReceivedAt,
        List<StopDetail> stops) {

    public StatementLineData {
        returnOrderIds = returnOrderIds == null ? List.of() : List.copyOf(returnOrderIds);
        trips = trips == null ? List.of() : List.copyOf(trips);
        pickupPlaces = pickupPlaces == null ? List.of() : List.copyOf(pickupPlaces);
        deliveryPlaces = deliveryPlaces == null ? List.of() : List.copyOf(deliveryPlaces);
        factFlags = factFlags == null ? List.of() : List.copyOf(factFlags);
        stops = stops == null ? List.of() : List.copyOf(stops);
    }

    /**
     * @param orderCount số đơn chạy chung chuyến, để người đọc không cộng km của chuyến nhiều lần (ENG-412); dòng chốt trước
     *     khi có trường này để trống và không ghi khoá ra JSON, nên mã băm cũ còn nguyên
     */
    public record TripSummary(
            UUID tripId,
            String tripCode,
            String kind,
            @Nullable String vehiclePlate,
            @Nullable String vehicleTypeName,
            @Nullable Instant completedAt,

            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable
            Integer orderCount) {}

    public record ProofRef(UUID proofId, String kind, String s3Key) {}

    public record StopDetail(
            UUID orderPointId,
            @Nullable UUID stopId,
            @Nullable UUID tripId,
            @Nullable String tripCode,
            @Nullable String vehiclePlate,
            String pointType,
            int seq,
            int attemptNo,
            String placeName,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable Instant completedAt,
            @Nullable Instant departedAt,
            @Nullable Integer waitMin,
            @Nullable Integer handlingMin,
            @Nullable String handledBy,
            @Nullable String recipientName,
            String result,
            boolean backfilled,
            List<ProofRef> proofs,
            @Nullable Integer palletsDelivered,
            @Nullable Integer palletsReturned) {

        public StopDetail {
            proofs = proofs == null ? List.of() : List.copyOf(proofs);
        }
    }
}
