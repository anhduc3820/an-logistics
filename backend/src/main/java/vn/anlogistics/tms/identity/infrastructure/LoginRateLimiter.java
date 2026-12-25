package vn.anlogistics.tms.identity.infrastructure;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.postgresql.Bucket4jPostgreSQL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/**
 * Chống dò mật khẩu ở {@code POST /auth/login}: 20 lần/phút/IP; 5 lần sai/15 phút cho mỗi cặp tài khoản và địa chỉ; 50
 * lần sai/15 phút cho mỗi tài khoản. Bộ đếm lưu trong {@code shared.rate_limit_buckets} bằng Bucket4j module PostgreSQL
 * để dùng chung giữa nhiều máy chủ (tab 7, Đ-13, Đ-72).
 */
@Component
public class LoginRateLimiter {

    private final ProxyManager<Long> proxyManager;
    private final BucketConfiguration configuration;
    private final BucketConfiguration pairFailures;
    private final BucketConfiguration accountFailures;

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
        this.pairFailures = failures(properties.maxFailedLogins(), properties.lockDuration());
        this.accountFailures = failures(properties.maxFailedLoginsPerAccount(), properties.lockDuration());
    }

    /** Đầy lại một lần khi hết cửa sổ, không nhỏ giọt: cặp bị chặn không được thử thêm giữa chừng. */
    private static BucketConfiguration failures(int allowed, Duration window) {
        return BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(allowed)
                        .refillIntervally(allowed, window)
                        .build())
                .build();
    }

    /**
     * Một tài khoản từ một địa chỉ.
     *
     * @param passwordHash nằm trong khoá để mật khẩu mới do quản trị đặt dùng được ngay, không phải chờ hết 15 phút
     */
    public record Source(UUID userId, String clientIp, String passwordHash) {
        String key() {
            return "login-pair:" + userId + ":" + clientIp + ":" + passwordHash;
        }

        @Override
        public String toString() {
            return "Source[" + userId + "]";
        }
    }

    public boolean isBlocked(Source source) {
        return pairBucket(source).getAvailableTokens() <= 0;
    }

    /** Ghi một lần sai; {@code true} khi tài khoản vừa dùng hết số lần sai chung cho mọi địa chỉ. */
    public boolean recordFailure(Source source) {
        pairBucket(source).tryConsume(1);
        var account = proxyManager.getProxy(hash("login-account:" + source.userId()), () -> accountFailures);
        return !account.tryConsume(1) || account.getAvailableTokens() <= 0;
    }

    public void recordSuccess(Source source) {
        proxyManager.removeProxy(hash(source.key()));
    }

    private Bucket pairBucket(Source source) {
        return proxyManager.getProxy(hash(source.key()), () -> pairFailures);
    }

    public void checkOrThrow(String clientIp) {
        var bucket = proxyManager.getProxy(keyOf(clientIp), () -> configuration);
        if (!bucket.tryConsume(1)) {
            throw new BusinessRuleViolation(ErrorCode.RATE_LIMITED, List.of());
        }
    }

    static long keyOf(String clientIp) {
        return hash("login:" + clientIp);
    }

    private static long hash(String key) {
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
