package vn.anlogistics.tms.shared;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

/** Mã truy vết của yêu cầu hiện tại: header {@code X-Request-Id}, MDC {@code requestId} (tab 4 § Quy ước API). */
public final class RequestIds {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    private RequestIds() {}

    public static @Nullable String current() {
        return MDC.get(MDC_KEY);
    }
}
