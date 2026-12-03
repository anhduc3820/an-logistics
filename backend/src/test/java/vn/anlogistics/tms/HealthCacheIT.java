package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * {@code /actuator/health} công khai và không giới hạn tần suất, nên kết quả được đệm ngắn: gọi dồn dập không đập vào
 * cơ sở dữ liệu (tab 7 § Bảo mật ứng dụng, Đ-33).
 */
@Import(HealthCacheIT.Config.class)
class HealthCacheIT extends IntegrationTestBase {

    static class CountingIndicator implements HealthIndicator {
        private final AtomicInteger calls = new AtomicInteger();

        int calls() {
            return calls.get();
        }

        @Override
        public Health health() {
            calls.incrementAndGet();
            return Health.up().build();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        @Bean
        CountingIndicator countingHealthIndicator() {
            return new CountingIndicator();
        }
    }

    @Autowired
    CountingIndicator indicator;

    @LocalServerPort
    int port;

    @Test
    void repeatedCallsWithinTheCacheTimeCheckTheDependenciesOnce() {
        int before = indicator.calls();

        for (int i = 0; i < 5; i++) {
            given().port(port).get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
        }

        // đúng 1: lớp này có context riêng; 0 nghĩa là health không hỏi chỉ báo này
        assertThat(indicator.calls() - before).isEqualTo(1);
    }
}
