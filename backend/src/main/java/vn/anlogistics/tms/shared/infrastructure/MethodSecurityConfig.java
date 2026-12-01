package vn.anlogistics.tms.shared.infrastructure;

import java.lang.annotation.Annotation;
import org.springframework.aop.Advisor;
import org.springframework.aop.Pointcut;
import org.springframework.aop.support.ComposablePointcut;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.Schedules;
import org.springframework.security.authorization.method.AuthorizationInterceptorsOrder;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.PermissionChecker;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Method security theo bốn đánh dấu của use case; không dùng {@code @PreAuthorize} (ADR-18, ADR-23). */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity(prePostEnabled = false)
class MethodSecurityConfig {

    /** Sau {@code @Async} (ngoài cùng), trước kiểm quyền và giao dịch. */
    static final int SYSTEM_ACTOR_ORDER = 100;

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor useCaseAuthorization(ObjectProvider<PermissionChecker> checker) {
        var interceptor = new AuthorizationManagerBeforeMethodInterceptor(
                annotatedWithAny(
                        RequiresPermission.class, AuthenticatedOnly.class, PublicEndpoint.class, SystemOnly.class),
                new UseCaseAuthorizationManager(checker));
        interceptor.setOrder(AuthorizationInterceptorsOrder.PRE_AUTHORIZE.getOrder());
        return interceptor;
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor systemActorForBackgroundMethods() {
        var advisor = new DefaultPointcutAdvisor(
                annotatedWithAny(Scheduled.class, Schedules.class, ApplicationModuleListener.class),
                new SystemActorInterceptor());
        advisor.setOrder(SYSTEM_ACTOR_ORDER);
        return advisor;
    }

    @SafeVarargs
    private static Pointcut annotatedWithAny(Class<? extends Annotation>... annotations) {
        var pointcut = new ComposablePointcut(methodAnnotation(annotations[0]));
        for (int i = 1; i < annotations.length; i++) {
            pointcut.union(methodAnnotation(annotations[i]));
        }
        return pointcut;
    }

    private static Pointcut methodAnnotation(Class<? extends Annotation> annotation) {
        return AnnotationMatchingPointcut.forMethodAnnotation(annotation);
    }
}
