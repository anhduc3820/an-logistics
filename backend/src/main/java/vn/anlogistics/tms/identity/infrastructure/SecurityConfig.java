package vn.anlogistics.tms.identity.infrastructure;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.identity.domain.PasswordPolicy;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.RequestIds;

/**
 * Cấu hình xác thực Spring Security (ADR-07, tab 7): phiên cookie Spring Session JDBC, CSRF {@code XSRF-TOKEN},
 * Argon2id, tắt người dùng mặc định của Spring Boot. Phân quyền do jCasbin ở tầng use case (ADR-18).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecurityProperties.class)
class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    PasswordPolicy passwordPolicy() {
        return PasswordPolicy.defaultPolicy();
    }

    /** Tắt UserDetailsServiceAutoConfiguration để log khởi động không in mật khẩu ngẫu nhiên mặc định. */
    @Bean
    UserDetailsService noDefaultUserDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Interactive login goes through LoginUseCase");
        };
    }

    @Bean
    SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            UserSessionStore sessionStore,
            SecurityProperties properties,
            Clock clock,
            JsonMapper json)
            throws Exception {
        var csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookiePath("/");
        var requestHandler = new CsrfTokenRequestAttributeHandler();
        requestHandler.setCsrfRequestAttributeName(null);
        // Chỉ đòi CSRF khi đã có phiên đăng nhập; yêu cầu ẩn danh chưa có phiên đi qua để trả 401 UNAUTHENTICATED
        RequestMatcher csrfRequired = request -> CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request)
                && !"/api/v1/auth/login".equals(request.getRequestURI())
                && request.getSession(false) != null;

        http.csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(requestHandler)
                        .requireCsrfProtectionMatcher(csrfRequired))
                .authorizeHttpRequests(auth -> auth.dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/api/v1/auth/login",
                                "/p/**",
                                "/t/**")
                        .permitAll()
                        .requestMatchers("/api/v1/**")
                        .authenticated()
                        .anyRequest()
                        .denyAll())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                                (req, res, e) -> writeProblem(res, ErrorCode.UNAUTHENTICATED, json))
                        .accessDeniedHandler((req, res, e) -> writeProblem(res, ErrorCode.FORBIDDEN, json)))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                .addFilterAfter(
                        new SessionTrackingFilter(sessionStore, properties, clock, json),
                        AnonymousAuthenticationFilter.class);
        return http.build();
    }

    private static void writeProblem(HttpServletResponse response, ErrorCode code, JsonMapper json) throws IOException {
        var problem = ProblemDetail.forStatus(code.status());
        problem.setType(code.type());
        problem.setProperty("code", code.name());
        problem.setProperty("errors", java.util.List.of());
        var requestId = RequestIds.current();
        if (requestId != null) {
            problem.setProperty("requestId", requestId);
        }
        response.setStatus(code.status());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }

    /** Bảo đảm cookie {@code XSRF-TOKEN} luôn được gửi kèm phản hồi để SPA đọc và gửi lại qua {@code X-XSRF-TOKEN}. */
    static final class CsrfCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                throws ServletException, IOException {
            var token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            if (token != null) {
                token.getToken();
            }
            filterChain.doFilter(request, response);
        }
    }

    /**
     * Kiểm tra phiên đã bị thu hồi ({@code 401 SESSION_REVOKED}), buộc đổi mật khẩu do quản trị đặt
     * ({@code 403 PASSWORD_CHANGE_REQUIRED}, Đ-67) và cập nhật {@code last_seen_at} tối đa 5 phút/lần
     * (tab 7, Đ-13).
     */
    static final class SessionTrackingFilter extends OncePerRequestFilter {
        private static final RequestMatcher API = path(null, "/api/v1/**");
        private static final RequestMatcher LOGIN = path(HttpMethod.POST, "/api/v1/auth/login");

        /** Đủ để đổi mật khẩu, ra khỏi phiên, và không làm mất việc hay SOS tài xế đã ghi trên máy. */
        private static final RequestMatcher BEFORE_PASSWORD_CHANGE = new OrRequestMatcher(
                path(HttpMethod.GET, "/api/v1/me"),
                path(HttpMethod.POST, "/api/v1/me/password"),
                LOGIN,
                path(HttpMethod.POST, "/api/v1/auth/logout"),
                path(HttpMethod.POST, "/api/v1/driver/events:batch"),
                path(HttpMethod.POST, "/api/v1/driver/events/undeliverable"),
                path(HttpMethod.POST, "/api/v1/driver/uploads"));

        private static RequestMatcher path(@Nullable HttpMethod method, String pattern) {
            return PathPatternRequestMatcher.withDefaults().matcher(method, pattern);
        }

        private final UserSessionStore sessionStore;
        private final SecurityProperties properties;
        private final Clock clock;
        private final JsonMapper json;

        SessionTrackingFilter(
                UserSessionStore sessionStore, SecurityProperties properties, Clock clock, JsonMapper json) {
            this.sessionStore = sessionStore;
            this.properties = properties;
            this.clock = clock;
            this.json = json;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                throws ServletException, IOException {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof TmsUserPrincipal principal) {
                var primaryId = principal.sessionPrimaryId();
                var state = sessionStore.stateOf(principal.userId(), primaryId);
                if (state.revoked()) {
                    SecurityContextHolder.clearContext();
                    var session = request.getSession(false);
                    if (session != null) {
                        session.invalidate();
                    }
                    writeProblem(response, ErrorCode.SESSION_REVOKED, json);
                    return;
                }
                if (state.mustChangePassword() && API.matches(request) && !BEFORE_PASSWORD_CHANGE.matches(request)) {
                    writeProblem(response, ErrorCode.PASSWORD_CHANGE_REQUIRED, json);
                    return;
                }
                if (primaryId != null && !primaryId.isBlank()) {
                    sessionStore.touchIfStale(primaryId, clock.instant().minus(properties.lastSeenUpdateInterval()));
                }
            } else if (!LOGIN.matches(request)) {
                // Phiên đã bị thu hồi và xoá khỏi shared.spring_session: kiểm tra cookie SESSION trong user_sessions.
                // Trừ đăng nhập, nếu không máy còn giữ cookie đó sẽ không đăng nhập lại được (Đ-67)
                var cookieSessionId = extractSessionIdFromCookie(request);
                if (cookieSessionId != null && sessionStore.isRevoked(cookieSessionId)) {
                    writeProblem(response, ErrorCode.SESSION_REVOKED, json);
                    return;
                }
            }
            filterChain.doFilter(request, response);
        }

        private static @Nullable String extractSessionIdFromCookie(HttpServletRequest request) {
            var cookies = request.getCookies();
            if (cookies == null) {
                return null;
            }
            for (var cookie : cookies) {
                if ("SESSION".equals(cookie.getName())) {
                    var value = cookie.getValue();
                    if (value == null || value.isBlank()) {
                        return null;
                    }
                    try {
                        var decoded = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
                        if (!decoded.isBlank()) {
                            return decoded;
                        }
                    } catch (IllegalArgumentException ignored) {
                        return value;
                    }
                    return value;
                }
            }
            return null;
        }
    }
}
