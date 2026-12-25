package vn.anlogistics.tms.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.RequestIds;
import vn.anlogistics.tms.shared.application.IdempotencyStore;

/**
 * Chống gửi trùng cho POST có header {@code Idempotency-Key} (UUID): cùng người, cùng khoá trong 24 giờ trả lại kết
 * quả cũ; khác thân yêu cầu → 409 DUPLICATE (tab 4 § Quy ước API, Đ-05). Không có header thì xử lý bình thường
 * (Đ-31). Yêu cầu chưa có phản hồi quá 5 phút thì gửi lại được (Đ-72). Chạy sau Spring Security (order 0 &gt; -100) để biết người gọi.
 *
 * <p>Giới hạn đã biết: khi trả lại kết quả cũ chỉ có mã trạng thái và thân JSON, không có header của phản hồi gốc (DDL
 * Đ-05 không có cột cho header; API trả {@code Location} thì phải bổ sung). Thân yêu cầu được đọc vào bộ nhớ để băm; chỉ
 * dùng cho POST JSON nhỏ (ảnh đi thẳng lên S3 qua URL ký sẵn, tab 5).
 */
@Component
@Order(0)
class IdempotencyFilter extends OncePerRequestFilter {

    static final String HEADER = "Idempotency-Key";

    // UUID đầy đủ 8-4-4-4-12; UUID.fromString nhận cả "1-1-1-1-1" rồi đổi thành khoá khác
    private static final java.util.regex.Pattern CANONICAL_UUID = java.util.regex.Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final IdempotencyStore store;
    private final CompanyContext context;
    private final JsonMapper json;

    IdempotencyFilter(IdempotencyStore store, CompanyContext context, JsonMapper json) {
        this.store = store;
        this.context = context;
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || request.getHeader(HEADER) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var actor = context.currentActor().orElse(null);
        if (actor == null || actor.userId() == null || actor.companyId() == null) {
            chain.doFilter(request, response); // chưa đăng nhập: Spring Security quyết định (401), xét trước khoá
            return;
        }
        var header = request.getHeader(HEADER);
        if (!CANONICAL_UUID.matcher(header).matches()) {
            writeProblem(response, ErrorCode.MALFORMED_REQUEST);
            return;
        }
        var key = UUID.fromString(header);
        byte[] body = request.getInputStream().readAllBytes();
        var path = request.getRequestURI();
        var claim = store.claim(
                actor.userId(),
                key,
                actor.companyId(),
                request.getMethod(),
                path,
                hash(request.getMethod(), path, body));
        switch (claim) {
            case IdempotencyStore.Replay replay -> {
                response.setStatus(replay.status());
                if (replay.body() != null) {
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getOutputStream().write(replay.body().getBytes(StandardCharsets.UTF_8));
                }
            }
            case IdempotencyStore.Conflict conflict -> writeProblem(response, ErrorCode.DUPLICATE);
            case IdempotencyStore.Fresh fresh ->
                process(request, response, chain, body, actor.userId(), key, fresh.claimedAt());
        }
    }

    private void process(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain,
            byte[] body,
            UUID userId,
            UUID key,
            Instant claimedAt)
            throws ServletException, IOException {
        var cachedResponse = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(new CachedBodyRequest(request, body), cachedResponse);
        } catch (IOException | ServletException | RuntimeException e) {
            store.release(userId, key, claimedAt);
            throw e;
        }
        int status = cachedResponse.getStatus();
        if (status >= 500) {
            store.release(userId, key, claimedAt);
        } else {
            var contentType = cachedResponse.getContentType();
            byte[] responseBody = cachedResponse.getContentAsByteArray();
            boolean json = contentType != null && contentType.contains("json") && responseBody.length > 0;
            store.complete(
                    userId, key, claimedAt, status, json ? new String(responseBody, StandardCharsets.UTF_8) : null);
        }
        cachedResponse.copyBodyToResponse();
    }

    private void writeProblem(HttpServletResponse response, ErrorCode code) throws IOException {
        ProblemDetail problem = ProblemDetailsFactory.of(code, null, List.of(), RequestIds.current());
        response.setStatus(code.status());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write(json.writeValueAsBytes(problem));
    }

    private static String hash(String method, String path, byte[] body) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update((method + " " + path + "\n").getBytes(StandardCharsets.UTF_8));
            digest.update(body);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Cho phép đọc lại thân yêu cầu đã đọc để băm. */
    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            var in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return in.read();
                }

                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
