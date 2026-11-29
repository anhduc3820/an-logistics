package vn.anlogistics.tms.shared.infrastructure;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

/**
 * Redis lỗi thì ghi log, tăng {@code tms.cache.errors} rồi đọc thẳng PostgreSQL; không ném lỗi lên use case (báo cáo
 * công nghệ § 2.7). Không ghi khoá cache vào log vì khoá có thể chứa tham số.
 */
class LoggingCacheErrorHandler implements CacheErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(LoggingCacheErrorHandler.class);

    private final Counter errors;

    LoggingCacheErrorHandler(MeterRegistry meters) {
        this.errors = Counter.builder("tms.cache.errors")
                .description("Lỗi khi đọc/ghi cache Redis")
                .register(meters);
    }

    private void record(String operation, Cache cache, RuntimeException exception) {
        errors.increment();
        log.warn(
                "Cache {} failed on '{}': {}",
                operation,
                cache.getName(),
                exception.getClass().getSimpleName());
    }

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        record("get", cache, exception);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, @Nullable Object value) {
        record("put", cache, exception);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        record("evict", cache, exception);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        record("clear", cache, exception);
    }
}
