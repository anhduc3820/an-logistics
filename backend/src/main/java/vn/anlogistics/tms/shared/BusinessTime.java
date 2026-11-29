package vn.anlogistics.tms.shared;

import java.time.ZoneId;

/** Thời gian lưu UTC; ngày nghiệp vụ tính theo giờ Việt Nam (tab 9 § Quy ước máy chủ, tab 3 § Quy ước). */
public final class BusinessTime {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private BusinessTime() {}
}
