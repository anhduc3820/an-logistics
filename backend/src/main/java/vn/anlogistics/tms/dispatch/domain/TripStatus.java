package vn.anlogistics.tms.dispatch.domain;

/** Trạng thái chuyến (tab 2 § Chuyến). */
public enum TripStatus {
    DRAFT,
    DISPATCHED,
    ACCEPTED,
    IN_PROGRESS,
    TRANSFERRED,
    COMPLETED,
    CANCELLED;

    /** Chuyến đang ở chỗ tài xế: đã gửi và chưa kết thúc. */
    public boolean isWithDriver() {
        return this == DISPATCHED || this == ACCEPTED || this == IN_PROGRESS || this == TRANSFERRED;
    }
}
