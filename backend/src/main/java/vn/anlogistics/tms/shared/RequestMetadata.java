package vn.anlogistics.tms.shared;

import org.jspecify.annotations.Nullable;

/**
 * Thông tin IP và User-Agent của yêu cầu HTTP hiện tại để ghi {@code audit.audit_log} (P04-T02).
 * Rỗng khi chạy việc nền hoặc nơi nhận sự kiện.
 */
public final class RequestMetadata {

    public record Snapshot(
            @Nullable String clientIp, @Nullable String userAgent) {}

    private static final ThreadLocal<Snapshot> CURRENT = new ThreadLocal<>();

    private RequestMetadata() {}

    public static void set(@Nullable String clientIp, @Nullable String userAgent) {
        CURRENT.set(new Snapshot(clientIp, userAgent));
    }

    public static @Nullable String clientIp() {
        var snap = CURRENT.get();
        return snap == null ? null : snap.clientIp();
    }

    public static @Nullable String userAgent() {
        var snap = CURRENT.get();
        return snap == null ? null : snap.userAgent();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
