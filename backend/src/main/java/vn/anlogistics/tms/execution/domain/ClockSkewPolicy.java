package vn.anlogistics.tms.execution.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * BR-17: phát hiện lệch đồng hồ thiết bị so với giờ máy chủ vượt ngưỡng {@code sync.clock_skew_min}. Không từ chối sự
 * kiện; chỉ gắn cờ {@code clock_skew} để điều phối kiểm tra.
 */
public final class ClockSkewPolicy {

    public static final String FLAG_CLOCK_SKEW = "clock_skew";

    /** Không xét lệch đồng hồ: giờ do điều phối nhập bù, không phải giờ trên máy tài xế (Đ-42). */
    public static final int NO_CHECK = -1;

    private ClockSkewPolicy() {}

    public static boolean isSkewed(Instant deviceTime, Instant serverTime, int maxSkewMinutes) {
        if (maxSkewMinutes == NO_CHECK) {
            return false;
        }
        Duration diff = Duration.between(deviceTime, serverTime).abs();
        return diff.compareTo(Duration.ofMinutes(maxSkewMinutes)) > 0;
    }
}
