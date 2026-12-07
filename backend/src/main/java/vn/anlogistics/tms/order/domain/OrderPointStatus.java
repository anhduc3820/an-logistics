package vn.anlogistics.tms.order.domain;

/** Bản chép trạng thái từng điểm đơn hàng từ sự kiện {@code StopTaskChanged} (Đ-29). */
public enum OrderPointStatus {
    UNPLANNED,
    PLANNED,
    IN_PROGRESS,
    DONE,
    DONE_WITH_ISSUES,
    FAILED,
    CANCELLED;

    public boolean isFinished() {
        return this == DONE || this == DONE_WITH_ISSUES || this == FAILED || this == CANCELLED;
    }
}
