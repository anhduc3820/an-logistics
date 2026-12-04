package vn.anlogistics.tms.identity.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Ngưỡng bảo mật từ biến môi trường, không lưu trong bảng settings (Đ-12, tab 7). */
@ConfigurationProperties(prefix = "tms.security")
public record SecurityProperties(
        int maxFailedLogins,
        Duration lockDuration,
        int loginRateLimitPerMinute,
        Duration webSessionTimeout,
        Duration driverSessionTimeout,
        Duration lastSeenUpdateInterval) {

    public SecurityProperties {
        if (maxFailedLogins <= 0) {
            maxFailedLogins = 5;
        }
        if (lockDuration == null) {
            lockDuration = Duration.ofMinutes(15);
        }
        if (loginRateLimitPerMinute <= 0) {
            loginRateLimitPerMinute = 20;
        }
        if (webSessionTimeout == null) {
            webSessionTimeout = Duration.ofHours(8);
        }
        if (driverSessionTimeout == null) {
            driverSessionTimeout = Duration.ofDays(30);
        }
        if (lastSeenUpdateInterval == null) {
            lastSeenUpdateInterval = Duration.ofMinutes(5);
        }
    }
}
