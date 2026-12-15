package vn.anlogistics.tms.execution.application;

import org.jspecify.annotations.Nullable;

/**
 * Số pallet giao và số vỏ thu về trong payload {@code TASK_COMPLETED} / {@code TASK_ISSUE_REPORTED} (Đ-50, BR-33).
 * Trường tuỳ chọn, chỉ cộng thêm: sự kiện cũ không có vẫn hợp lệ. Giá trị không phải số nguyên không âm coi như thiếu.
 */
record PalletCounts(@Nullable Integer delivered, @Nullable Integer returned) {

    static PalletCounts from(DriverEventContext ctx) {
        return new PalletCounts(
                count(ctx.event().payload().get("palletsDelivered")),
                count(ctx.event().payload().get("palletsReturned")));
    }

    static @Nullable Integer count(@Nullable Object value) {
        if (value instanceof Number n
                && n.doubleValue() >= 0
                && n.doubleValue() == Math.rint(n.doubleValue())
                && n.doubleValue() <= Integer.MAX_VALUE) {
            return n.intValue();
        }
        return null;
    }
}
