package vn.anlogistics.tms.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Giao diện công khai duy nhất của phân hệ order cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface OrderApi {

    /**
     * Dữ liệu của các đơn để lập chuyến và dựng chuyến cho tài xế: điểm ở lượt mới nhất (kèm người liên hệ, là dữ
     * liệu cá nhân: không cache, không ghi log, không đưa vào sự kiện) và dòng hàng. Giữ thứ tự {@code orderIds};
     * đơn không thuộc công ty bị bỏ qua.
     */
    List<DispatchOrder> dispatchViews(UUID companyId, Collection<UUID> orderIds);

    record DispatchOrder(
            UUID id,
            String code,
            @Nullable UUID branchId,
            UUID customerId,
            @Nullable UUID contractId,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPackages,
            @Nullable Integer totalPallets,
            @Nullable String requiredBodyType,
            List<DispatchPoint> points,
            List<DispatchPoint> earlierPoints,
            List<DispatchItem> items) {}

    /**
     * {@code points} là lượt mới nhất của từng điểm; {@code earlierPoints} là các lượt đã được hẹn lại, để việc cũ
     * trên chuyến vẫn hiện được loại và người liên hệ.
     *
     * @param type {@code PICKUP} hoặc {@code DELIVERY}
     * @param status {@code order_points.status} (Đ-29)
     */
    record DispatchPoint(
            UUID id,
            int seq,
            String type,
            String status,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {}

    record DispatchItem(
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg) {}

    /**
     * Đơn có được gán vào chuyến không (BR-03): đơn cha đã tách, đơn đã huỷ hoặc đã kết thúc, hoặc không tồn tại thì
     * {@code false}.
     */
    boolean isOrderAssignable(UUID companyId, UUID orderId);

    /**
     * Đơn đang chờ điều phối ({@code UNASSIGNED}, {@code RESCHEDULED}, trừ đơn cha đã tách), cũ trước.
     * {@code pickup*} là điểm lấy đầu tiên, {@code delivery*} là điểm giao cuối cùng.
     */
    List<WaitingOrder> waitingOrders(UUID companyId, int limit);

    record WaitingOrder(
            UUID id,
            String code,
            String status,
            UUID customerId,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPallets,
            @Nullable String pickupAddress,
            @Nullable UUID pickupLocationId,
            @Nullable String deliveryAddress,
            @Nullable UUID deliveryLocationId) {}

    /**
     * Tạo đơn trả hàng cho đơn gốc (ORD-04, BR-06, Đ-17): bắt buộc lý do nhóm {@code FAILED} và ít nhất một ảnh. Chạy
     * trong giao dịch của người gọi; người thực hiện lấy từ ngữ cảnh hiện tại.
     *
     * @return ID đơn trả hàng
     */
    UUID createReturnOrder(UUID companyId, ReturnOrderRequest request);

    /** @param photoKeys khoá S3 ảnh bằng chứng; rỗng → 422 {@code PROOF_REQUIRED} */
    record ReturnOrderRequest(
            UUID originalOrderId,
            String reasonCode,
            @Nullable String reasonNote,
            List<String> photoKeys) {}
}
