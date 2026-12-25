package vn.anlogistics.tms.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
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

    /** Đơn có mã chứa {@code fragment}, không phân biệt hoa thường (tìm chứng từ theo mã đơn, Đ-59). */
    List<UUID> orderIdsByCode(UUID companyId, String fragment);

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
            UUID id,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg) {}

    /** Số liệu của đơn dùng cho dữ kiện phát sinh (tab 2 § Dữ kiện phát sinh). */
    record BillingView(
            UUID id,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets,
            boolean hasReturnOrder,
            boolean lateCancel,
            List<Redelivery> redeliveries) {}

    /** @param failureParty bên gây ra ở lượt trước; {@code null} khi chỉ hẹn lại */
    record Redelivery(UUID orderPointId, @Nullable String failureParty) {}

    List<BillingView> billingViews(UUID companyId, Collection<UUID> orderIds);

    /**
     * Đơn có được gán vào chuyến không (BR-03): đơn cha đã tách, đơn đã huỷ hoặc đã kết thúc, hoặc không tồn tại thì
     * {@code false}.
     */
    boolean isOrderAssignable(UUID companyId, UUID orderId);

    /**
     * Khoá các đơn tới hết giao dịch của người gọi, theo thứ tự mã, để đơn không bị huỷ hay vào chuyến khác giữa lúc xếp
     * hoặc gửi chuyến (BR-04). Gọi sau khi khoá chuyến, trước khi khoá xe và tài xế. Đơn không thuộc công ty bị bỏ qua.
     */
    List<LockedOrder> lockForPlanning(UUID companyId, Collection<UUID> orderIds);

    record LockedOrder(UUID id, String code, boolean cancelled) {}

    /**
     * Đơn đang chờ điều phối ({@code UNASSIGNED}, {@code RESCHEDULED}, hoặc đã chạy dở mà còn điểm chưa thuộc chuyến;
     * trừ đơn cha đã tách), cũ trước.
     * {@code pickup*} là điểm lấy đầu tiên, {@code delivery*} là điểm giao cuối cùng.
     */
    List<WaitingOrder> waitingOrders(UUID companyId, int limit);

    /** Số đơn khớp {@link #waitingOrders}, không giới hạn. */
    long countWaitingOrders(UUID companyId);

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

    /**
     * Đơn trả cho hàng đang nằm trên xe (Đ-17): không đòi lý do và ảnh vì tài xế đã ghi ở sự kiện gốc. Điểm lấy là
     * nơi hàng đang ở, điểm giao là nơi lấy của đơn gốc. Chạy trong giao dịch của người gọi.
     */
    OnBoardReturn createOnBoardReturnOrder(UUID companyId, OnBoardReturnRequest request);

    /** Các đơn trả còn hiệu lực (chưa huỷ) của đơn gốc, tạo từ việc cần xử lý lẫn tạo bằng tay. */
    List<UUID> activeReturnOrderIds(UUID companyId, UUID originalOrderId);

    /**
     * @param deliveryPointId điểm giao xảy ra ngoại lệ; {@code null} khi huỷ muộn (lấy theo nơi đã lấy hàng)
     * @param quantities số lượng theo dòng hàng của đơn gốc; {@code null} thì trả toàn bộ
     * @param deliveryLocationId nơi giao trả khác nơi lấy cũ
     * @param actorId {@code null} khi việc nền tự gắn
     */
    record OnBoardReturnRequest(
            UUID originalOrderId,
            @Nullable UUID deliveryPointId,
            @Nullable Map<UUID, BigDecimal> quantities,
            @Nullable UUID deliveryLocationId,
            @Nullable UUID actorId) {}

    record OnBoardReturn(UUID orderId, UUID pickupPointId, UUID deliveryPointId) {}

    /** Huỷ đơn trả vừa tự tạo khi điều phối chọn cách khác (Đ-17); không phải huỷ muộn. */
    void cancelReturnOrder(UUID companyId, UUID returnOrderId, UUID actorId);

    /** Lượt giao lại cho điểm giao còn hàng (BR-05, BR-06): điểm mới {@code attempt_no + 1}. */
    void redeliver(UUID companyId, UUID orderId, UUID deliveryPointId, UUID actorId);

    /** @param photoKeys khoá S3 ảnh bằng chứng; rỗng → 422 {@code PROOF_REQUIRED} */
    record ReturnOrderRequest(
            UUID originalOrderId,
            String reasonCode,
            @Nullable String reasonNote,
            List<String> photoKeys) {}
}
