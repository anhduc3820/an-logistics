package vn.anlogistics.tms.execution.domain;

import java.util.Optional;

/**
 * Kết quả từng sự kiện trong phản hồi {@code POST /api/v1/driver/events:batch} (5 giá trị, Đ-02). Khác với
 * {@link DriverEventStoredResult} (3 giá trị lưu trong DB).
 */
public enum DriverEventBatchResult {
    APPLIED,
    APPLIED_WITH_FLAGS,
    DUPLICATE,
    CONFLICT,
    REJECTED;

    public Optional<DriverEventStoredResult> toStoredResult() {
        return switch (this) {
            case APPLIED -> Optional.of(DriverEventStoredResult.APPLIED);
            case APPLIED_WITH_FLAGS -> Optional.of(DriverEventStoredResult.APPLIED_WITH_FLAGS);
            case CONFLICT -> Optional.of(DriverEventStoredResult.CONFLICT);
            case DUPLICATE, REJECTED -> Optional.empty();
        };
    }
}
