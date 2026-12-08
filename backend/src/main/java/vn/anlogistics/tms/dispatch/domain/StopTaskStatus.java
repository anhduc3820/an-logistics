package vn.anlogistics.tms.dispatch.domain;

/** Trạng thái việc tại điểm (tab 2 § Điểm dừng và việc tại điểm). */
public enum StopTaskStatus {
    PENDING,
    DONE,
    DONE_WITH_ISSUES,
    FAILED,
    CANCELLED,
    TRANSFERRED
}
