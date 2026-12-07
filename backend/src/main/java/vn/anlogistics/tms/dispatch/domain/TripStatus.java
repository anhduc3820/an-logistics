package vn.anlogistics.tms.dispatch.domain;

/** Trạng thái chuyến (tab 2 § Chuyến). */
public enum TripStatus {
    DRAFT,
    DISPATCHED,
    ACCEPTED,
    IN_PROGRESS,
    TRANSFERRED,
    COMPLETED,
    CANCELLED
}
