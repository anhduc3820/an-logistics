package vn.anlogistics.tms.shared.infrastructure;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import vn.anlogistics.tms.shared.security.PermissionChecker;

/** Đăng ký bước hỏi quyền trước khi đọc thân yêu cầu cho mọi endpoint (Đ-76). */
@Configuration(proxyBeanMethods = false)
class EndpointAuthorizationConfig implements WebMvcConfigurer {

    private final ObjectProvider<PermissionChecker> checker;

    EndpointAuthorizationConfig(ObjectProvider<PermissionChecker> checker) {
        this.checker = checker;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new EndpointAuthorizationInterceptor(new UseCaseAuthorizationManager(checker)));
    }
}
