package vn.anlogistics.tms.notification.application;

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
 * Giới hạn {@code /t/{code}}: 30 lần/phút/IP và 30 lần/phút/mã (tab 4, Đ-47). Bộ đếm nằm trong
 * {@code shared.rate_limit_buckets} (Bucket4j PostgreSQL), khoá có tiền tố riêng và băm nên không lưu IP hay mã.
 */
@Component
class TrackingRateLimiter {

    static final int REQUESTS_PER_MINUTE = 30;

    private final ProxyManager<Long> proxyManager;
    private final BucketConfiguration configuration;

    TrackingRateLimiter(DataSource dataSource) {
        this.proxyManager = Bucket4jPostgreSQL.selectForUpdateBasedBuilder(dataSource)
                .table("shared.rate_limit_buckets")
                .build();
        this.configuration = BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(REQUESTS_PER_MINUTE)
                        .refillGreedy(REQUESTS_PER_MINUTE, Duration.ofMinutes(1))
                        .build())
                .build();
    }

    void checkIp(String clientIp) {
        consume("tracking-ip:" + clientIp);
    }

    /** Chỉ gọi với mã đã có thật, để kẻ đoán mã không tạo vô hạn bộ đếm. */
    void checkCode(String code) {
        consume("tracking-code:" + code);
    }

    private void consume(String key) {
        var bucket = proxyManager.getProxy(keyOf(key), () -> configuration);
        if (!bucket.tryConsume(1)) {
            throw new BusinessRuleViolation(ErrorCode.RATE_LIMITED, List.of());
        }
    }

    static long keyOf(String key) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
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
