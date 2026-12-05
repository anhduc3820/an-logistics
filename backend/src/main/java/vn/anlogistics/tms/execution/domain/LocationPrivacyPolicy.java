package vn.anlogistics.tms.execution.domain;

import org.jspecify.annotations.Nullable;

/**
 * BR-28: chỉ ghi toạ độ điện thoại khi tài xế đang trong ca hoạt động VÀ có bản ghi đồng ý xử lý vị trí đang hiệu lực.
 * Nếu thiếu một trong hai điều kiện, bỏ toạ độ (không từ chối sự kiện nghiệp vụ).
 */
public final class LocationPrivacyPolicy {

    private LocationPrivacyPolicy() {}

    public static @Nullable EventLocation filter(
            @Nullable EventLocation location, boolean inActiveShift, boolean hasActiveConsent) {
        if (location == null || !inActiveShift || !hasActiveConsent) {
            return null;
        }
        return location.isValid() ? location : null;
    }
}
