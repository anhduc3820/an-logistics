package vn.anlogistics.tms.order.domain;

/** Trạng thái đơn hàng, tính tự động theo bảng tab 2 (không đặt tay). */
public enum OrderStatus {
    UNASSIGNED,
    RESCHEDULED,
    ASSIGNED,
    PICKING_UP,
    IN_TRANSIT,
    PARTIALLY_DONE,
    FAILED,
    DONE_WITH_ISSUES,
    DONE,
    CANCELLED;

    public boolean isTerminal() {
        return this == DONE || this == DONE_WITH_ISSUES || this == FAILED || this == CANCELLED;
    }
}
