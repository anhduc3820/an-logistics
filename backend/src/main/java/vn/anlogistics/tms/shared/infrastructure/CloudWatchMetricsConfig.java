package vn.anlogistics.tms.shared.infrastructure;

import io.micrometer.cloudwatch2.CloudWatchConfig;
import io.micrometer.cloudwatch2.CloudWatchMeterRegistry;
import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.config.MeterFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient;

/**
 * Đẩy số đo lên CloudWatch để cảnh báo (tab 8 § Giám sát và cảnh báo). Spring Boot không tự cấu hình CloudWatch nên
 * khai báo ở đây. Chỉ số đo {@code tms.*} được gửi, vì mỗi số đo tính tiền riêng. Quyền lấy từ vai trò máy.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "tms.metrics.cloudwatch.enabled", havingValue = "true")
class CloudWatchMetricsConfig {

    @Bean(destroyMethod = "close")
    CloudWatchAsyncClient cloudWatchClient(@Value("${tms.metrics.cloudwatch.region}") String region) {
        return CloudWatchAsyncClient.builder().region(Region.of(region)).build();
    }

    @Bean(destroyMethod = "close")
    CloudWatchMeterRegistry cloudWatchMeterRegistry(
            @Value("${tms.metrics.cloudwatch.namespace}") String namespace,
            @Value("${tms.env}") String env,
            CloudWatchAsyncClient client) {
        return registry(namespace, env, client);
    }

    @Bean
    MeterBinder redisAvailabilityMeter(RedisConnectionFactory factory) {
        return redisAvailability(factory);
    }

    static CloudWatchMeterRegistry registry(String namespace, String env, CloudWatchAsyncClient client) {
        CloudWatchConfig config = key -> "cloudwatch.namespace".equals(key) ? namespace : null;
        var registry = new CloudWatchMeterRegistry(config, Clock.SYSTEM, client);
        registry.config()
                .meterFilter(MeterFilter.denyUnless(id -> id.getName().startsWith("tms.")))
                .commonTags("env", env);
        return registry;
    }

    // đếm lỗi cache là chưa đủ cho cảnh báo "mất Redis": không ai đọc cache thì không có lỗi (ADR-20)
    static MeterBinder redisAvailability(RedisConnectionFactory factory) {
        return meters -> Gauge.builder("tms.redis.unavailable", factory, CloudWatchMetricsConfig::unavailable)
                .strongReference(true)
                .register(meters);
    }

    private static double unavailable(RedisConnectionFactory factory) {
        try (RedisConnection connection = factory.getConnection()) {
            return "PONG".equalsIgnoreCase(connection.ping()) ? 0 : 1;
        } catch (RuntimeException e) {
            return 1;
        }
    }
}
