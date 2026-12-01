package vn.anlogistics.tms.shared;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import vn.anlogistics.tms.IntegrationTestBase;

/**
 * Redis chỉ là cache: mất Redis thì đọc thẳng nguồn, ghi số đo {@code tms.cache.errors}, health không DOWN (ADR-20,
 * báo cáo công nghệ § 2.7, tab 8 § Giám sát).
 */
@Import(CacheFallbackIT.Config.class)
// bài tạm dừng Redis chạy sau cùng: cả lớp dùng chung một kết nối Lettuce
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CacheFallbackIT extends IntegrationTestBase {

    static class CountingSource {
        private final AtomicInteger calls = new AtomicInteger();

        // đọc qua phương thức: bean được bọc proxy (@Cacheable), trường của proxy luôn rỗng
        public int calls() {
            return calls.get();
        }

        @Cacheable(cacheNames = "settings", key = "T(vn.anlogistics.tms.shared.CacheKeys).global(#key)")
        public String value(String key) {
            calls.incrementAndGet();
            return "value-of-" + key;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        @Bean
        CountingSource countingSource() {
            return new CountingSource();
        }
    }

    @Autowired
    CountingSource source;

    @Autowired
    MeterRegistry meters;

    @Autowired
    RedisConnectionFactory redis;

    @LocalServerPort
    int port;

    @Value("${tms.env}")
    String env;

    @Test
    @Order(1)
    void secondReadComesFromRedis() {
        var key = java.util.UUID.randomUUID().toString();
        int before = source.calls();
        source.value(key);
        // Spring Data Redis 4 ghi cache bất đồng bộ: lệnh ghi có thể chưa tới Redis khi value() đã trả về
        await().alias("lần đọc đầu đã ghi vào Redis")
                .atMost(Duration.ofSeconds(5))
                .until(() -> redisHasKey(CacheKeys.prefix(env, "settings") + CacheKeys.global(key)));
        source.value(key);
        assertThat(source.calls() - before).isEqualTo(1);
    }

    @Test
    @Order(2)
    void redisDownFallsBackToSourceAndHealthStaysUp() {
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            var downKey = java.util.UUID.randomUUID().toString();
            int before = source.calls();
            assertThat(source.value(downKey)).isEqualTo("value-of-" + downKey);
            assertThat(source.value(downKey)).isEqualTo("value-of-" + downKey);
            assertThat(source.calls() - before).isEqualTo(2);
            assertThat(meters.counter("tms.cache.errors").count()).isPositive();

            given().port(port).get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
            // kết nối Lettuce dùng chung cả ngữ cảnh: chờ Redis trả lời lại để bài sau không gặp lệnh quá hạn
            await().atMost(Duration.ofSeconds(15)).ignoreExceptions().until(this::redisAnswers);
        }
    }

    private boolean redisHasKey(String key) {
        try (var connection = redis.getConnection()) {
            return Boolean.TRUE.equals(connection.keyCommands().exists(key.getBytes(StandardCharsets.UTF_8)));
        }
    }

    private boolean redisAnswers() {
        try (var connection = redis.getConnection()) {
            return "PONG".equals(connection.ping());
        }
    }
}
