package vn.anlogistics.tms.shared.infrastructure;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Việc nền: {@code @Scheduled} + ShedLock (khoá trong PostgreSQL, bảng shared.shedlock) để nhiều máy chủ thì mỗi việc
 * chỉ chạy một nơi (tab 1 § Việc chạy nền, nguyên tắc 6), trừ việc so phiên bản chính sách quyền chạy ở mọi máy (Đ-32). Giờ khoá lấy từ DB để không lệch giờ giữa các máy.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
class SchedulingConfig {

    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .withTableName("shared.shedlock")
                .usingDbTime()
                .build());
    }
}
