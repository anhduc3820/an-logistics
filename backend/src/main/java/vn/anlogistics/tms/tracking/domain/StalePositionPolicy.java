package vn.anlogistics.tms.tracking.domain;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Xe đang có chuyến mà mất tín hiệu quá {@code tracking.stale_alert_min} phút; mỗi đợt mất báo một lần (Đ-42). */
public final class StalePositionPolicy {

    public enum Decision {
        NOTIFY,
        /** Đã có vị trí mới trở lại: lần mất sau báo tiếp. */
        CLEAR,
        NONE
    }

    private StalePositionPolicy() {}

    public static Decision decide(
            Instant startedAt,
            @Nullable Instant lastRecordedAt,
            @Nullable Instant notifiedAt,
            Duration threshold,
            Instant now) {
        Instant since = lastRecordedAt == null || lastRecordedAt.isBefore(startedAt) ? startedAt : lastRecordedAt;
        boolean stale = Duration.between(since, now).compareTo(threshold) > 0;
        if (stale) {
            return notifiedAt == null ? Decision.NOTIFY : Decision.NONE;
        }
        return notifiedAt == null ? Decision.NONE : Decision.CLEAR;
    }
}
