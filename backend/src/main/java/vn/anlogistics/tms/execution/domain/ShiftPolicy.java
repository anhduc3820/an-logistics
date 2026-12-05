package vn.anlogistics.tms.execution.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * BR-27: quy tắc đóng ca làm việc của tài xế.
 *
 * <ul>
 *   <li>Đóng tay ({@code SHIFT_ENDED}): không cho đóng khi còn chuyến đang chạy ({@code IN_PROGRESS}).
 *   <li>Tự đóng khi nhàn rỗi: khi không có chuyến đang chạy và đã quá {@code shift.auto_close_idle_h} giờ kể từ thao
 *       tác cuối.
 * </ul>
 */
public final class ShiftPolicy {

    private ShiftPolicy() {}

    public static boolean canCloseManually(boolean hasTripInProgress) {
        return !hasTripInProgress;
    }

    public static boolean shouldAutoClose(
            Instant lastActivityAt, Instant now, int idleHours, boolean hasTripInProgress) {
        if (hasTripInProgress) {
            return false;
        }
        Duration idle = Duration.between(lastActivityAt, now);
        return idle.compareTo(Duration.ofHours(idleHours)) >= 0;
    }
}
