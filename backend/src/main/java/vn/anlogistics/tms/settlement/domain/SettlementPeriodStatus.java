package vn.anlogistics.tms.settlement.domain;

/** Trạng thái kỳ đối soát ({@code settlement.settlement_periods.status}; tab 3). */
public enum SettlementPeriodStatus {
    OPEN,
    CLOSED,
    REOPEN_REQUESTED;

    /** Kỳ đã chốt (kể cả đang chờ duyệt mở lại) không nhận thêm đơn mới và không cho sửa dữ liệu thuộc kỳ (BR-23, BR-24). */
    public boolean isClosed() {
        return this != OPEN;
    }
}
