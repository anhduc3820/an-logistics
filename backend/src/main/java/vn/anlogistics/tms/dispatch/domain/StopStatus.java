package vn.anlogistics.tms.dispatch.domain;

/** Trạng thái điểm dừng (tab 2 § Điểm dừng, Đ-04). */
public enum StopStatus {
    PENDING,
    EN_ROUTE,
    ARRIVED,
    IN_SERVICE,
    DONE,
    DONE_WITH_ISSUES,
    FAILED,
    SKIPPED,
    CANCELLED,
    TRANSFERRED
}
