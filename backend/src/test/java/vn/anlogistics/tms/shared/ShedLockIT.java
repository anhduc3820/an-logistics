package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.anlogistics.tms.IntegrationTestBase;

/** Nhiều máy chủ thì mỗi việc nền chỉ chạy một nơi: ShedLock trên shared.shedlock (tab 1 § Việc chạy nền). */
class ShedLockIT extends IntegrationTestBase {

    @Autowired
    DataSource dataSource;

    private DefaultLockingTaskExecutor instance() {
        var provider = new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .withTableName("shared.shedlock")
                .usingDbTime()
                .build());
        return new DefaultLockingTaskExecutor(provider);
    }

    @Test
    void sameJobRunsOnlyOnceAcrossTwoInstances() throws Exception {
        var serverA = instance();
        var serverB = instance();
        var runs = new AtomicInteger();
        var insideA = new CountDownLatch(1);
        var releaseA = new CountDownLatch(1);
        var lock = new LockConfiguration(Instant.EPOCH, "shedlock-it", Duration.ofMinutes(1), Duration.ZERO);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> {
                serverA.executeWithLock(
                        (Runnable) () -> {
                            runs.incrementAndGet();
                            insideA.countDown();
                            try {
                                releaseA.await(10, TimeUnit.SECONDS);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            }
                        },
                        lock);
                return null;
            });
            assertThat(insideA.await(10, TimeUnit.SECONDS)).isTrue();
            serverB.executeWithLock((Runnable) runs::incrementAndGet, lock);
            releaseA.countDown();
            a.get(10, TimeUnit.SECONDS);
        }
        assertThat(runs.get()).isEqualTo(1);
    }
}
