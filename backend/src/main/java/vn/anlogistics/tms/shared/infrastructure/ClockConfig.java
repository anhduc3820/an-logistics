package vn.anlogistics.tms.shared.infrastructure;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Nơi duy nhất lấy giờ hệ thống; mọi nơi khác tiêm {@link Clock} (ArchUnit cấm gọi now() ngoài lớp này). */
@Configuration(proxyBeanMethods = false)
class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
