package vn.anlogistics.tms.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** Redis không chạy lúc khởi động không được làm ứng dụng hỏng; đăng ký kênh được thử lại ở nền (ADR-20). */
class ListenerContainerStarterTest {

    @Test
    @Timeout(20)
    void startDoesNotFailWhenRedisIsDown() throws IOException {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort(); // vừa đóng: không ai nghe
        }
        var connections = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", port),
                LettuceClientConfiguration.builder()
                        .commandTimeout(Duration.ofMillis(500))
                        .build());
        connections.afterPropertiesSet();
        connections.start();
        var container = new RedisMessagingConfig().redisMessageListenerContainer(connections);
        container.addMessageListener((message, pattern) -> {}, ChannelTopic.of("test"));
        container.afterPropertiesSet();
        var starter = new ListenerContainerStarter(container, Duration.ofMillis(100));
        try {
            assertThatCode(starter::start).doesNotThrowAnyException();
            assertThat(starter.isRunning()).isTrue();
            assertThat(container.isAutoStartup()).isFalse();
            assertThat(container.isListening()).isFalse();
        } finally {
            starter.stop();
            assertThat(starter.isRunning()).isFalse();
            connections.destroy();
        }
    }

    @Test
    @Timeout(20)
    void retriesUntilTheSubscriptionStarts() {
        var container = mock(RedisMessageListenerContainer.class);
        var down = new IllegalStateException("redis down");
        doThrow(down).doThrow(down).doNothing().when(container).start();
        var starter = new ListenerContainerStarter(container, Duration.ofMillis(20));

        starter.start();

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(container, times(3)).start());
        verify(container, times(2)).stop(); // start() lỗi vẫn đánh dấu đã chạy: phải dừng mới thử lại được
        starter.stop();
        verify(container, times(3)).stop();
    }

    @Test
    @Timeout(20)
    void keepsRetryingWhenStoppingTheContainerFails() {
        var container = mock(RedisMessageListenerContainer.class);
        doThrow(new IllegalStateException("redis down"))
                .doNothing()
                .when(container)
                .start();
        doThrow(new IllegalStateException("cannot stop"))
                .doNothing()
                .when(container)
                .stop();
        var starter = new ListenerContainerStarter(container, Duration.ofMillis(20));

        starter.start();

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(container, times(2)).start());
        starter.stop();
    }

    @Test
    void startingTwiceSubscribesOnce() {
        var container = mock(RedisMessageListenerContainer.class);
        doNothing().when(container).start();
        var starter = new ListenerContainerStarter(container, Duration.ofSeconds(1));

        starter.start();
        starter.start();

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(container, times(1)).start());
        starter.stop();
    }
}
