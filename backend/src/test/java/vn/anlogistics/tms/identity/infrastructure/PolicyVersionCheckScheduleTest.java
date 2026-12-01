package vn.anlogistics.tms.identity.infrastructure;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;
import vn.anlogistics.tms.identity.application.PolicyVersionCheck;

/**
 * Độ trễ tối đa 60 giây khi mất tin Redis (ADR-21): việc so phiên bản không được xếp hàng sau việc nền khác. Dùng đúng
 * loại scheduler mà Spring Boot tự cấu hình khi bật virtual threads.
 */
class PolicyVersionCheckScheduleTest {

    static final AtomicInteger CHECKS = new AtomicInteger();
    static final CountDownLatch RELEASE = new CountDownLatch(1);

    /** Một việc nền khác bị treo, chạy theo fixedDelay như EventRepublisher. */
    static class StuckJob {
        @Scheduled(fixedDelay = 10)
        public void run() throws InterruptedException {
            RELEASE.await();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Beans {
        @Bean(destroyMethod = "close")
        SimpleAsyncTaskScheduler taskScheduler() {
            var scheduler = new SimpleAsyncTaskScheduler();
            scheduler.setVirtualThreads(true);
            return scheduler;
        }

        @Bean
        StuckJob stuckJob() {
            return new StuckJob(); // đăng ký trước nên chạy trước việc so phiên bản
        }

        @Bean
        PolicyReloader reloader() {
            var source = new PolicySource() {
                @Override
                public long currentVersion() {
                    CHECKS.incrementAndGet();
                    return 1;
                }

                @Override
                public List<PolicyRow> fetch() {
                    return List.of();
                }
            };
            var adapter = new CasbinPolicyAdapter();
            return new PolicyReloader(source, adapter, CasbinConfig.newEnforcer(adapter));
        }
    }

    @Test
    @Timeout(30)
    void versionCheckKeepsRunningWhileAnotherJobIsStuck() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(new MapPropertySource(
                            "test", java.util.Map.of("tms.authz.version-check-interval", "PT0.1S")));
            context.register(Beans.class, PolicyVersionCheck.class);
            context.refresh();

            try {
                await().atMost(Duration.ofSeconds(5)).until(() -> CHECKS.get() >= 5);
            } finally {
                RELEASE.countDown(); // trước khi đóng context, để việc treo kết thúc bình thường
            }
        }
    }
}
