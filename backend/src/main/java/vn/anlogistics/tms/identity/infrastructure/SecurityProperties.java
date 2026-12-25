package vn.anlogistics.tms.identity.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ngưỡng bảo mật từ biến môi trường, không lưu trong bảng settings (Đ-12, tab 7).
 *
 * @param maxFailedLogins số lần sai của một tài khoản từ một địa chỉ trong {@code lockDuration}; quá thì chỉ chặn cặp đó
 * @param maxFailedLoginsPerAccount số lần sai của một tài khoản từ mọi địa chỉ trong {@code lockDuration}; đủ thì khoá
 */
@ConfigurationProperties(prefix = "tms.security")
public record SecurityProperties(
        int maxFailedLogins,
        int maxFailedLoginsPerAccount,
        Duration lockDuration,
        int loginRateLimitPerMinute,
        Duration webSessionTimeout,
        Duration driverSessionTimeout,
        Duration lastSeenUpdateInterval) {

    public SecurityProperties {
        if (maxFailedLogins <= 0) {
            maxFailedLogins = 5;
        }
        if (maxFailedLoginsPerAccount <= 0) {
            maxFailedLoginsPerAccount = 50;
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
