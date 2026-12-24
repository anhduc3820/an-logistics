package vn.anlogistics.tms.reporting.domain;

/** Các kiểm tra nhất quán ban đêm (tab 3 § View kiểm tra nhất quán); mỗi kiểm tra một view. */
public enum ConsistencyCheck {
    PENDING_TASKS("pending_tasks", true),
    CANCELLED_ORDERS("cancelled_orders", true),
    /** Không giới hạn tuổi: đơn bị bỏ quên lâu nhất là đơn cần thấy nhất. */
    LOST_ORDERS("lost_orders", false),
    TRIP_KM("trip_km", true),
    SHARED_RESOURCES("shared_resources", true);

    private final String tag;
    private final boolean recentOnly;

    ConsistencyCheck(String tag, boolean recentOnly) {
        this.tag = tag;
        this.recentOnly = recentOnly;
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
}
