package vn.anlogistics.tms;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Cấu hình tạm của P00: chỉ mở {@code /actuator/health}, chặn mọi đường dẫn khác.
 * Không tạo phiên và không lưu request bị chặn, vì bảng {@code shared.spring_session*} tới P01 mới có.
 * P04 (identity) thay bằng đăng nhập phiên cookie và Casbin (ADR-07, ADR-18).
 */
@Configuration(proxyBeanMethods = false)
class BootstrapSecurityConfig {

    @Bean
    SecurityFilterChain bootstrapFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.requestMatchers("/actuator/health", "/actuator/health/**")
                        .permitAll()
                        .anyRequest()
                        .denyAll())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable);
        return http.build();
    }
}
