package vn.anlogistics.tms.shared;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** Thời gian lưu UTC; ngày nghiệp vụ tính theo giờ Việt Nam (tab 9 § Quy ước máy chủ, tab 3 § Quy ước). */
public final class BusinessTime {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private BusinessTime() {}

    /**
     * Ngày nghiệp vụ của một thời điểm (Đ-48): trước giờ cắt thì thuộc ngày hôm trước, để ca đêm tính vào ngày bắt đầu
     * ca. Việt Nam không đổi giờ mùa nên trừ thẳng giờ cắt.
     */
    public static LocalDate businessDate(Instant at, LocalTime cutoff) {
        return at.atZone(BUSINESS_ZONE)
                .minusHours(cutoff.getHour())
                .minusMinutes(cutoff.getMinute())
                .toLocalDate();
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(BUSINESS_ZONE));
    }
}
