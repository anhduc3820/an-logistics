package vn.anlogistics.tms.order;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Giao diện công khai duy nhất của phân hệ order cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface OrderApi {

    /**
     * Đơn có được gán vào chuyến không (BR-03): đơn cha đã tách, đơn đã huỷ hoặc đã kết thúc, hoặc không tồn tại thì
     * {@code false}.
     */
    boolean isOrderAssignable(UUID companyId, UUID orderId);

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
