package vn.anlogistics.tms.dispatch.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * BR-29: lúc nào thì báo điều phối về một chuyến đã gửi. Chuyến gửi sát giờ đi được chừa thêm khoảng chờ mở xem, nếu
 * không việc sẽ mở ngay khi vừa gửi (Đ-74).
 */
public final class TripAlertPolicy {

    private TripAlertPolicy() {}

    public static boolean notAccepted(
            Instant plannedStart, Instant dispatchedAt, int minutesBefore, int unseenMinutes, Instant now) {
        return reached(plannedStart.minus(Duration.ofMinutes(minutesBefore)), dispatchedAt, unseenMinutes, now);
    }

    public static boolean notStarted(
            Instant plannedStart, Instant dispatchedAt, int minutesAfter, int unseenMinutes, Instant now) {
        return reached(plannedStart.plus(Duration.ofMinutes(minutesAfter)), dispatchedAt, unseenMinutes, now);
    }

    /** Nhiều đơn khác khung giờ ở một điểm thì lấy giờ kết thúc sớm nhất; không đơn nào có khung giờ thì không báo. */
    public static boolean stopLate(Collection<@Nullable Instant> windowEnds, int minutesLeft, Instant now) {
        Optional<Instant> earliest = windowEnds.stream()
                .filter(Objects::nonNull)
                .map(Objects::requireNonNull)
                .min(Instant::compareTo);
        return minutesLeft > 0
                && earliest.isPresent()
                && now.isAfter(earliest.get().minus(Duration.ofMinutes(minutesLeft)));
    }

    private static boolean reached(Instant limit, Instant dispatchedAt, int unseenMinutes, Instant now) {
        return !now.isBefore(limit) && !now.isBefore(dispatchedAt.plus(Duration.ofMinutes(unseenMinutes)));
    }
}
