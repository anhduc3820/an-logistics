package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/** Redis chỉ chạy sau khi ứng dụng đã khởi động: việc đăng ký ở nền phải tự thành công và nhận được tin. */
class ListenerContainerStarterIT {

    @Test
    @Timeout(120)
    void subscribesOnceRedisBecomesAvailable() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        // cổng cố định để biết trước địa chỉ khi container chưa chạy
        var redis = new GenericContainer<>(DockerImageName.parse("redis:8.12.0")).withExposedPorts(6379);
        redis.setPortBindings(List.of(port + ":6379"));
        var connections = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(DockerClientFactory.instance().dockerHostIpAddress(), port),
                LettuceClientConfiguration.builder()
                        .commandTimeout(Duration.ofMillis(500))
                        .build());
        connections.afterPropertiesSet();
        connections.start();
        var received = new CopyOnWriteArrayList<String>();
        var container = new RedisMessagingConfig().redisMessageListenerContainer(connections);
        container.addMessageListener(
                (message, pattern) -> received.add(new String(message.getBody(), StandardCharsets.UTF_8)),
                ChannelTopic.of("late"));
        container.afterPropertiesSet();
        var starter = new ListenerContainerStarter(container, Duration.ofSeconds(1));
        try {
            starter.start();
            Thread.sleep(2_000);
            assertThat(container.isListening()).isFalse();

            redis.start();

            await().atMost(Duration.ofSeconds(30)).until(container::isListening);
            new StringRedisTemplate(connections).convertAndSend("late", "hello");
            await().atMost(Duration.ofSeconds(5)).until(() -> received.contains("hello"));
        } finally {
            starter.stop();
            container.destroy();
            connections.destroy();
            redis.stop();
        }
    }
}
