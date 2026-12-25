package vn.anlogistics.tms.settlement.domain;

/** Trạng thái sai lệch của kỳ đã chốt ({@code settlement.period_discrepancies}; BR-24, Đ-68). */
public enum DiscrepancyStatus {
    OPEN,
    RESOLVED,
    IGNORED
}
