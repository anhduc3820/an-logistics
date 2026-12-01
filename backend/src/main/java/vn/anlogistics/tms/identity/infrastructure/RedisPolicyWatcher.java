package vn.anlogistics.tms.identity.infrastructure;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;
import org.casbin.jcasbin.persist.Watcher;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.SubscriptionListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Watcher của jCasbin trên Spring Data Redis, dùng chung một client Redis (ADR-20, ADR-21): sau commit phát
 * {@code {instanceId, version}} lên {@code tms:{env}:authz:policy-changed}; máy nhận tin có phiên bản mới hơn thì nạp
 * lại, và nạp lại mỗi khi đăng ký lại kênh. Ứng dụng không gọi {@code enforcer.setWatcher}: hàm đó nạp không qua
 * {@link PolicyReloader}.
 */
@Component
public class RedisPolicyWatcher implements Watcher, MessageListener, SubscriptionListener {

    record PolicyChanged(String instanceId, long version) {}

    private static final Logger log = LoggerFactory.getLogger(RedisPolicyWatcher.class);

    private final String instanceId = UUID.randomUUID().toString();
    private final String channel;
    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final PolicyReloader reloader;
    private final Counter publishErrors;
    private volatile Consumer<String> callback;

    RedisPolicyWatcher(
            RedisMessageListenerContainer container,
            StringRedisTemplate redis,
            JsonMapper json,
            PolicyReloader reloader,
            @Value("${tms.env}") String env,
            MeterRegistry meters) {
        this.channel = "tms:" + env + ":authz:policy-changed";
        this.redis = redis;
        this.json = json;
        this.reloader = reloader;
        this.publishErrors = meters.counter("tms.authz.publish.errors");
        this.callback = payload -> reloader.reloadIfNewer(
                json.readValue(payload, PolicyChanged.class).version());
        container.addMessageListener(this, ChannelTopic.of(channel));
    }

    public void publish(long version) {
        try {
            redis.convertAndSend(channel, json.writeValueAsString(new PolicyChanged(instanceId, version)));
        } catch (RuntimeException e) { // Redis hỏng hoặc đang tắt: đã commit rồi, máy khác bắt kịp nhờ so phiên bản
            publishErrors.increment();
            log.warn("Could not announce authorization policy version {}", version, e);
        }
    }

    @Override
    public void update() {
        publish(reloader.loadedVersion());
    }

    @Override
    public void onMessage(Message message, byte @Nullable [] pattern) {
        try {
            callback.accept(new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            log.warn("Could not apply authorization policy message", e);
        }
    }

    /** Đăng ký lần đầu và mỗi lần nối lại: tin phát trong lúc mất kết nối đã mất, nên nạp lại ngay. */
    @Override
    public void onChannelSubscribed(byte[] subscribed, long count) {
        try {
            reloader.reload();
        } catch (RuntimeException e) {
            log.warn("Could not reload authorization policy after subscribing", e);
        }
    }

    @Override
    public void setUpdateCallback(Runnable runnable) {
        this.callback = payload -> runnable.run();
    }

    @Override
    public void setUpdateCallback(Consumer<String> consumer) {
        this.callback = consumer;
    }
}
