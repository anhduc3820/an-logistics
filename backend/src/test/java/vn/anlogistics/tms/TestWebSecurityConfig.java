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
 * Chỉ trong kiểm thử: mở {@code /api/v1/**} và {@code /v3/api-docs*} ở tầng bộ lọc (quyền vẫn kiểm ở use case);
 * header {@value #TEST_USER_HEADER} (UUID) giả làm người đã đăng nhập, kèm công ty và vai trò, cho tới khi có đăng
 * nhập thật ở P04.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestWebSecurityConfig {

    public static final String TEST_USER_HEADER = "X-Test-User";
    public static final String TEST_COMPANY_HEADER = "X-Test-Company";
    public static final String TEST_ROLES_HEADER = "X-Test-Roles";
    public static final UUID TEST_COMPANY = UUID.fromString("00000000-0000-7000-8000-000000000001");

    record TestPrincipal(Actor actor) implements ActorPrincipal {}

    @Bean
    @Order(0)
    SecurityFilterChain testEndpoints(HttpSecurity http) throws Exception {
        http.securityMatcher(request -> {
                    var uri = request.getRequestURI();
                    return uri.startsWith("/api/v1/") || uri.startsWith("/v3/api-docs");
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
                var company = request.getHeader(TEST_COMPANY_HEADER);
                var roles = request.getHeader(TEST_ROLES_HEADER);
                var actor = new Actor(
                        UUID.fromString(user),
                        company == null ? TEST_COMPANY : UUID.fromString(company),
                        Set.of((roles == null ? "TEST" : roles).split(",")));
                SecurityContextHolder.getContext()
                        .setAuthentication(
                                new UsernamePasswordAuthenticationToken(new TestPrincipal(actor), null, List.of()));
            }
            chain.doFilter(request, response);
        }
    }
}
