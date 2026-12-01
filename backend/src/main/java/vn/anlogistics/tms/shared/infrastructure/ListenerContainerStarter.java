package vn.anlogistics.tms.shared.infrastructure;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Đăng ký kênh Redis ở luồng nền và thử lại tới khi được: {@code RedisMessageListenerContainer.start()} ném lỗi nếu
 * Redis không chạy lúc khởi động, trong khi ứng dụng phải chạy đúng khi mất Redis (ADR-20). Đã đăng ký rồi mà mất kết
 * nối thì container tự khôi phục.
 */
final class ListenerContainerStarter implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(ListenerContainerStarter.class);

    private final RedisMessageListenerContainer container;
    private final Duration retryAfter;
    private @Nullable Thread subscribing;
    private volatile boolean stopped;

    ListenerContainerStarter(RedisMessageListenerContainer container, Duration retryAfter) {
        this.container = container;
        this.retryAfter = retryAfter;
    }

    @Override
    public synchronized void start() {
        if (subscribing == null) {
            stopped = false;
            subscribing = Thread.ofVirtual().name("redis-subscribe").start(this::subscribeUntilStarted);
        }
    }

    private void subscribeUntilStarted() {
        boolean reported = false;
        while (!stopped) {
            try {
                container.start();
                if (stopped) {
                    container.stop(); // dừng đã được yêu cầu trong lúc đăng ký
                }
                return;
            } catch (RuntimeException e) {
                if (!reported) {
                    log.warn("Redis is unavailable; subscribing will be retried every {}", retryAfter, e);
                    reported = true;
                }
                resetAfterFailure();
            }
            try {
                Thread.sleep(retryAfter);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** start() lỗi vẫn đánh dấu container đã chạy: phải dừng mới thử lại được. */
    private void resetAfterFailure() {
        try {
            container.stop();
        } catch (RuntimeException e) {
            log.warn("Could not stop the Redis listener container before retrying", e);
        }
    }

    @Override
    public synchronized void stop() {
        var thread = subscribing;
        if (thread == null) {
            return;
        }
        stopped = true;
        thread.interrupt();
        try {
            thread.join(Duration.ofSeconds(5));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        subscribing = null;
        container.stop();
    }

    @Override
    public synchronized boolean isRunning() {
        return subscribing != null;
    }
}
