package vn.anlogistics.tms;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;

/**
 * Chỉ trong kiểm thử: mở controller thử nghiệm {@code /api/v1/test-*} và {@code /v3/api-docs*}; header
 * {@value #TEST_USER_HEADER} (UUID) giả làm người đã đăng nhập cho tới khi có đăng nhập thật ở P04.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestWebSecurityConfig {

    public static final String TEST_USER_HEADER = "X-Test-User";
    public static final UUID TEST_COMPANY = UUID.fromString("00000000-0000-7000-8000-000000000001");

    record TestPrincipal(Actor actor) implements ActorPrincipal {}

    @Bean
    @Order(0)
    SecurityFilterChain testEndpoints(HttpSecurity http) throws Exception {
        http.securityMatcher(request -> {
                    var uri = request.getRequestURI();
                    return uri.startsWith("/api/v1/test-") || uri.startsWith("/v3/api-docs");
                })
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .addFilterBefore(new TestUserFilter(), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    static final class TestUserFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            var user = request.getHeader(TEST_USER_HEADER);
            if (user != null) {
                var actor = new Actor(UUID.fromString(user), TEST_COMPANY, Set.of("TEST"));
                SecurityContextHolder.getContext()
                        .setAuthentication(
                                new UsernamePasswordAuthenticationToken(new TestPrincipal(actor), null, List.of()));
            }
            chain.doFilter(request, response);
        }
    }
}
