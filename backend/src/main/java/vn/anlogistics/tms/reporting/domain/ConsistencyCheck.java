package vn.anlogistics.tms.reporting.domain;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Các kiểm tra nhất quán ban đêm (tab 3 § View kiểm tra nhất quán); mỗi kiểm tra một view. */
public enum ConsistencyCheck {
    PENDING_TASKS("pending_tasks", true, "StopTask"),
    CANCELLED_ORDERS("cancelled_orders", true, "Order"),
    /** Không giới hạn tuổi: đơn bị bỏ quên lâu nhất là đơn cần thấy nhất. */
    LOST_ORDERS("lost_orders", false, "Order"),
    TRIP_KM("trip_km", true, "Trip"),
    SHARED_RESOURCES("shared_resources", true, "Trip");

    private final String tag;
    private final boolean recentOnly;
    private final String entityType;

    ConsistencyCheck(String tag, boolean recentOnly, String entityType) {
        this.tag = tag;
        this.recentOnly = recentOnly;
        this.entityType = entityType;
    }

    /** Giá trị nhãn {@code check} của số đo, cũng là tên cảnh báo trong Terraform. */
    public String tag() {
        return tag;
    }

    public String view() {
        return "reporting.v_check_" + tag;
    }

    public boolean recentOnly() {
        return recentOnly;
    }

    /** Loại của {@code item_id} trong view. */
    public String entityType() {
        return entityType;
    }

    /** Chuyến để mở xem: chính bản ghi, hoặc bản ghi liên quan khi view ghi chuyến ở đó. */
    public @Nullable UUID tripOf(UUID itemId, @Nullable UUID relatedId) {
        return "Trip".equals(entityType) ? itemId : relatedId;
    }

    public @Nullable UUID orderOf(UUID itemId) {
        return "Order".equals(entityType) ? itemId : null;
    }
}
