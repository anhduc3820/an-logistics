package vn.anlogistics.tms.execution.domain;

/**
 * Kết quả được lưu trong cột {@code execution.driver_events.result} (chỉ 3 giá trị, Đ-02). {@code DUPLICATE} và
 * {@code REJECTED} không bao giờ lưu vào DB.
 */
public enum DriverEventStoredResult {
    APPLIED,
    APPLIED_WITH_FLAGS,
    CONFLICT
}
