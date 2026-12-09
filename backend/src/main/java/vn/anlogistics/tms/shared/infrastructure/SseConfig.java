package vn.anlogistics.tms.shared.infrastructure;

import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import tools.jackson.databind.json.JsonMapper;

/** Nối {@link SseHub} với kênh Redis {@code tms:{env}:sse} (ADR-20). */
@Configuration(proxyBeanMethods = false)
class SseConfig {

    @Bean
    SseHub sseHub(
            StringRedisTemplate redis,
            RedisMessageListenerContainer container,
            JsonMapper json,
            @Value("${tms.env}") String env) {
        var channel = "tms:" + env + ":sse";
        var hub = new SseHub(payload -> redis.convertAndSend(channel, payload), json);
        container.addMessageListener(
                (message, pattern) -> hub.deliver(new String(message.getBody(), StandardCharsets.UTF_8)),
                ChannelTopic.of(channel));
        return hub;
    }
}
