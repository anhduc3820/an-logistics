package vn.anlogistics.tms.dispatch.domain;

/** Trạng thái lần sửa số liệu sau hoàn thành ({@code dispatch.corrections.status}; BR-22, Đ-05). */
public enum CorrectionStatus {
    APPLIED,
    PENDING_APPROVAL,
    REJECTED
}
