package vn.anlogistics.tms.execution.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Giới hạn tần suất gửi log từ ứng dụng tài xế: tối đa 10 lần/phút/thiết bị (Đ-10). Giữ trong bộ nhớ cục bộ với cửa sổ
 * trượt 60 giây (giới hạn kích thước bảng để tránh rò rỉ bộ nhớ).
 */
@Component
class ClientLogRateLimiter {

    static final int MAX_REQUESTS_PER_MINUTE = 10;
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final int MAX_TRACKED_DEVICES = 10_000;

    private final ConcurrentHashMap<UUID, Deque<Instant>> buckets = new ConcurrentHashMap<>();

    boolean tryAcquire(UUID deviceId, Instant now) {
        if (buckets.size() > MAX_TRACKED_DEVICES) {
            evictExpired(now);
        }
        Deque<Instant> timestamps = buckets.computeIfAbsent(deviceId, ignored -> new ArrayDeque<>());
        Instant cutoff = now.minus(WINDOW);
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= MAX_REQUESTS_PER_MINUTE) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private void evictExpired(Instant now) {
        Instant cutoff = now.minus(WINDOW);
        buckets.entrySet().removeIf(entry -> {
            Deque<Instant> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && !q.peekFirst().isAfter(cutoff)) {
                    q.removeFirst();
                }
                return q.isEmpty();
            }
        });
    }
}
