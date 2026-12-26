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

    /** Lúc thao tác theo giờ điện thoại, không sau giờ máy chủ và không trước lúc mở ca (Đ-73). */
    public static Instant activityAt(Instant deviceTime, Instant serverTime, Instant startedAt) {
        var at = deviceTime.isAfter(serverTime) ? serverTime : deviceTime;
        return at.isBefore(startedAt) ? startedAt : at;
    }

    /** Giờ kết thúc khi tài xế tự đóng ca: như trên, và không trước thao tác cuối (Đ-73). */
    public static Instant manualEnd(Instant deviceTime, Instant serverTime, Instant lastActivityAt) {
        return activityAt(deviceTime, serverTime, lastActivityAt);
    }
}
