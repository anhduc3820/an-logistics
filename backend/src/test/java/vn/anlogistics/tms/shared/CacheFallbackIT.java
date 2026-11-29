package vn.anlogistics.tms.shared;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import vn.anlogistics.tms.IntegrationTestBase;

/**
 * Redis chỉ là cache: mất Redis thì đọc thẳng nguồn, ghi số đo {@code tms.cache.errors}, health không DOWN (ADR-20,
 * báo cáo công nghệ § 2.7, tab 8 § Giám sát).
 */
@Import(CacheFallbackIT.Config.class)
class CacheFallbackIT extends IntegrationTestBase {

    static class CountingSource {
        final AtomicInteger calls = new AtomicInteger();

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

    @LocalServerPort
    int port;

    @Test
    void secondReadComesFromRedis() {
        source.value("a");
        source.value("a");
        assertThat(source.calls.get()).isEqualTo(1);
    }

    @Test
    void redisDownFallsBackToSourceAndHealthStaysUp() {
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            int before = source.calls.get();
            assertThat(source.value("b")).isEqualTo("value-of-b");
            assertThat(source.value("b")).isEqualTo("value-of-b");
            assertThat(source.calls.get() - before).isEqualTo(2);
            assertThat(meters.counter("tms.cache.errors").count()).isPositive();

            given().port(port).get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
    }
}
