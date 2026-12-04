package vn.anlogistics.tms.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.RequestIds;
import vn.anlogistics.tms.shared.RequestMetadata;

/**
 * Mỗi phản hồi có {@code X-Request-Id}; cùng mã có trong log (MDC) và nhật ký thao tác (tab 4 § Quy ước API). Nhận mã
 * do client gửi nếu hợp lệ, không thì sinh mới.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter extends OncePerRequestFilter {

    private static final Pattern ACCEPTED = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private final IdGenerator ids;

    RequestIdFilter(IdGenerator ids) {
        this.ids = ids;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var incoming = request.getHeader(RequestIds.HEADER);
        var requestId = incoming != null && ACCEPTED.matcher(incoming).matches()
                ? incoming
                : ids.newId().toString();
        MDC.put(RequestIds.MDC_KEY, requestId);
        RequestMetadata.set(request.getRemoteAddr(), request.getHeader("User-Agent"));
        response.setHeader(RequestIds.HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            RequestMetadata.clear();
            MDC.remove(RequestIds.MDC_KEY);
        }
    }
}
