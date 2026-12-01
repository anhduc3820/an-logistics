package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import tools.jackson.databind.json.JsonMapper;

/** Mất Redis không được làm ứng dụng hỏng (ADR-20); tin cũ hoặc hỏng không làm nạp lại. Chạy không cần Docker. */
class RedisPolicyWatcherTest {

    static final class CountingSource implements PolicySource {
        int fetches;

        @Override
        public long currentVersion() {
            return 5;
        }

        @Override
        public List<PolicyRow> fetch() {
            fetches++;
            return List.of();
        }
    }

    final CountingSource source = new CountingSource();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    LettuceConnectionFactory connections;
    RedisMessageListenerContainer container;
    RedisPolicyWatcher watcher;

    @BeforeEach
    void connectToNothing() throws IOException {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort(); // vừa đóng: không ai nghe
        }
        connections = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", port),
                LettuceClientConfiguration.builder()
                        .commandTimeout(Duration.ofMillis(500))
                        .build());
        connections.afterPropertiesSet();
        connections.start();
        container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connections);
        container.setErrorHandler(error -> {});
        var adapter = new CasbinPolicyAdapter();
        var reloader = new PolicyReloader(source, adapter, CasbinConfig.newEnforcer(adapter));
        reloader.reload();
        watcher = new RedisPolicyWatcher(
                container, new StringRedisTemplate(connections), new JsonMapper(), reloader, "test", meters);
        container.afterPropertiesSet();
    }

    @AfterEach
    void close() throws Exception {
        container.destroy();
        connections.destroy();
    }

    @Test
    @Timeout(20)
    void publishWithRedisDownDoesNotThrow() {
        assertThatCode(() -> watcher.publish(6)).doesNotThrowAnyException();
        assertThat(meters.counter("tms.authz.publish.errors").count()).isEqualTo(1);
    }

    private void receive(String payload) {
        watcher.onMessage(
                new DefaultMessage(
                        "channel".getBytes(StandardCharsets.UTF_8), payload.getBytes(StandardCharsets.UTF_8)),
                null);
    }

    @Test
    void olderOrSameVersionDoesNotReload() {
        receive("{\"instanceId\":\"other\",\"version\":5}");
        receive("{\"instanceId\":\"other\",\"version\":4}");
        assertThat(source.fetches).isEqualTo(1);
    }

    @Test
    void newerVersionReloads() {
        receive("{\"instanceId\":\"other\",\"version\":6}");
        assertThat(source.fetches).isEqualTo(2);
    }

    @Test
    void malformedMessageIsIgnored() {
        assertThatCode(() -> receive("not json")).doesNotThrowAnyException();
        assertThat(source.fetches).isEqualTo(1);
    }

    @Test
    void resubscribingReloads() {
        watcher.onChannelSubscribed(new byte[0], 1);
        assertThat(source.fetches).isEqualTo(2);
    }
}
