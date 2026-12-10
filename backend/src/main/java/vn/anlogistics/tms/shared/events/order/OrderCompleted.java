package vn.anlogistics.tms.shared.events.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Đơn kết thúc (mọi trạng thái cuối). Mang đủ dữ liệu cho {@code settlement} dựng dòng bảng kê (Đ-07, ADR-22).
 *
 * @param status trạng thái cuối: {@code DONE, DONE_WITH_ISSUES, FAILED, CANCELLED}
 * @param parentOrderId đơn cha khi đây là đơn con; đơn cha đã tách không phát sự kiện này (Đ-35)
 * @param returnOfOrderId đơn gốc khi đây là đơn trả hàng
 * @param returnOrderIds các đơn trả hàng liên kết ({@code return_of_order_id})
 * @param paperworkRequired đơn có cần chứng từ gốc không (BR-20); trống ở sự kiện {@code schemaVersion} 1
 */
public record OrderCompleted(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        int schemaVersion,
        UUID orderId,
        String code,
        String type,
        String status,
        UUID customerId,
        @Nullable UUID contractId,
        @Nullable String customerRef,
        @Nullable UUID parentOrderId,
        @Nullable UUID returnOfOrderId,
        @Nullable BigDecimal totalWeightKg,
        @Nullable BigDecimal totalVolumeM3,
        @Nullable Integer totalPackages,
        @Nullable Integer totalPallets,
        boolean lateCancel,
        List<PointResult> points,
        List<UUID> returnOrderIds,
        @Nullable Boolean paperworkRequired)
        implements CarriedStateEvent {

    public static final int SCHEMA_VERSION = 2;

    public OrderCompleted {
        points = List.copyOf(points);
        returnOrderIds = List.copyOf(returnOrderIds);
    }

    /** Kết quả từng điểm: địa điểm, khung giờ, kết quả, {@code attempt_no}, bên gây ra. */
    public record PointResult(
            UUID orderPointId,
            String type,
            int seq,
            int attemptNo,
            @Nullable UUID locationId,
            @Nullable UUID partyId,
            @Nullable String addressText,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo,
            String result,
            @Nullable String failureParty) {}
}
