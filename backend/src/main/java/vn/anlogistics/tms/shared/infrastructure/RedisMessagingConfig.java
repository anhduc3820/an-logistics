package vn.anlogistics.tms.shared.infrastructure;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Một nơi nghe Redis pub/sub cho cả ứng dụng (ADR-20): tin đổi chính sách quyền, về sau là tin SSE. Mất Redis thì chỉ
 * ghi log và tự đăng ký lại; không nơi nhận nào được dựa riêng vào tin này.
 */
@Configuration(proxyBeanMethods = false)
class RedisMessagingConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisMessagingConfig.class);

    @Bean
    RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory connections) {
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connections);
        container.setErrorHandler(error -> log.warn("Redis subscription error", error));
        container.setAutoStartup(false); // start() ném lỗi khi Redis hỏng; ListenerContainerStarter lo việc đó
        return container;
    }

    @Bean
    ListenerContainerStarter listenerContainerStarter(RedisMessageListenerContainer container) {
        return new ListenerContainerStarter(container, Duration.ofSeconds(5)); // bằng chu kỳ khôi phục của Spring
    }
}
