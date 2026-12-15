package vn.anlogistics.tms.execution.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessTime;

/**
 * Hạn lưu ảnh bằng chứng trên S3 (Đ-45, Đ-51): hạn riêng của khách chép vào việc lúc gửi chuyến, trống thì dùng
 * {@code retention.photo_months}. Tính theo tháng lịch giờ Việt Nam.
 */
public final class ProofRetentionPolicy {

    private ProofRetentionPolicy() {}

    /** Mốc cũ hơn nó là quá {@code months} tháng tính từ {@code now}. */
    public static Instant cutoff(Instant now, int months) {
        return now.atZone(BusinessTime.BUSINESS_ZONE).minusMonths(months).toInstant();
    }

    public static boolean isDue(Instant capturedAt, Instant now, @Nullable Short overrideMonths, int defaultMonths) {
        int months = overrideMonths != null ? overrideMonths : defaultMonths;
        return capturedAt.isBefore(cutoff(now, months));
    }
}
