package vn.anlogistics.tms.shared;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Thời gian lưu UTC; ngày nghiệp vụ tính theo giờ Việt Nam (tab 9 § Quy ước máy chủ, tab 3 § Quy ước). */
public final class BusinessTime {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private BusinessTime() {}

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(BUSINESS_ZONE));
    }
}
