package vn.anlogistics.tms.identity.infrastructure;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.postgresql.Bucket4jPostgreSQL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/**
 * Giới hạn tốc độ gọi {@code POST /auth/login}: 20 lần/phút/IP, bộ đếm lưu trong {@code shared.rate_limit_buckets}
 * bằng Bucket4j module PostgreSQL để dùng chung giữa nhiều máy chủ (tab 7, Đ-13).
 */
@Component
public class LoginRateLimiter {

    private final ProxyManager<Long> proxyManager;
    private final BucketConfiguration configuration;

    public LoginRateLimiter(DataSource dataSource, SecurityProperties properties) {
        this.proxyManager = Bucket4jPostgreSQL.selectForUpdateBasedBuilder(dataSource)
                .table("shared.rate_limit_buckets")
                .build();
        this.configuration = BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(properties.loginRateLimitPerMinute())
                        .refillGreedy(properties.loginRateLimitPerMinute(), Duration.ofMinutes(1))
                        .build())
                .build();
    }

    public void checkOrThrow(String clientIp) {
        var bucket = proxyManager.getProxy(keyOf(clientIp), () -> configuration);
        if (!bucket.tryConsume(1)) {
            throw new BusinessRuleViolation(ErrorCode.RATE_LIMITED, List.of());
        }
    }

    static long keyOf(String clientIp) {
        try {
            var digest =
                    MessageDigest.getInstance("SHA-256").digest(("login:" + clientIp).getBytes(StandardCharsets.UTF_8));
            long value = 0;
            for (int i = 0; i < 8; i++) {
                value = (value << 8) | (digest[i] & 0xffL);
            }
            return value;
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
