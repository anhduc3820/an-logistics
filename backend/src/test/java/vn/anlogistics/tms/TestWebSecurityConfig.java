package vn.anlogistics.tms;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Chỉ trong kiểm thử: mở controller thử nghiệm {@code /api/v1/test-*} và {@code /v3/api-docs*} để xuất OpenAPI. */
@TestConfiguration(proxyBeanMethods = false)
public class TestWebSecurityConfig {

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
                .requestCache(AbstractHttpConfigurer::disable);
        return http.build();
    }
}
