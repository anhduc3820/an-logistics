package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Hàng còn trên xe sau ngoại lệ, giao thất bại hoặc huỷ muộn (BR-06, Đ-17, Đ-41). Hàm thuần. */
public final class ReturnCargoPolicy {

    private ReturnCargoPolicy() {}

    /** Số lượng theo dòng hàng tài xế ghi ở một ngoại lệ. */
    public record Line(@Nullable UUID orderItemId, BigDecimal expectedQty, BigDecimal actualQty) {}

    /**
     * @param taskType {@code PICKUP} hoặc {@code DELIVERY}
     * @param issueType {@code null} khi giao thất bại toàn bộ
     */
    public static boolean goodsOnBoard(String taskType, @Nullable String issueType) {
        return taskType.equals("DELIVERY")
                && (issueType == null || issueType.equals("PARTIAL_REJECT") || issueType.equals("SHORT"));
    }

    /** Từ chối một phần hoặc giao thiếu: phần chênh {@code expected − actual} của từng dòng. */
    public static Map<UUID, BigDecimal> shortfall(List<Line> deliveryLines) {
        var result = new LinkedHashMap<UUID, BigDecimal>();
        for (var line : deliveryLines) {
            UUID item = line.orderItemId();
            BigDecimal missing = line.expectedQty().subtract(line.actualQty());
            if (item != null && missing.signum() > 0) {
                result.merge(item, missing, BigDecimal::add);
            }
        }
        return result;
    }

    /** Giao thất bại hoặc huỷ muộn: số kế hoạch, trừ phần thiếu (cộng phần thừa) đã ghi lúc lấy hàng. */
    public static Map<UUID, BigDecimal> loaded(Map<UUID, BigDecimal> planned, List<Line> pickupLines) {
        var result = new HashMap<>(planned);
        for (var line : pickupLines) {
            UUID item = line.orderItemId();
            if (item != null && result.containsKey(item)) {
                result.merge(item, line.actualQty().subtract(line.expectedQty()), BigDecimal::add);
            }
        }
        result.values().removeIf(q -> q.signum() <= 0);
        return result;
    }
}
