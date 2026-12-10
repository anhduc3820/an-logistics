package vn.anlogistics.tms.settlement.domain;

/** Trạng thái đề nghị mở lại kỳ ({@code settlement.period_reopen_requests.status}; BR-25, Đ-05). */
public enum ReopenRequestStatus {
    PENDING,
    APPROVED,
    REJECTED
}
