package vn.anlogistics.tms.shared.infrastructure;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.PermissionChecker;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Điểm kiểm tra quyền ở tầng use case (ADR-18, ADR-23): đọc đúng một đánh dấu của phương thức. Chưa đăng nhập thì ném
 * lỗi xác thực (401), thiếu quyền thì từ chối (403).
 */
final class UseCaseAuthorizationManager implements AuthorizationManager<MethodInvocation> {

    private static final AuthorizationDecision GRANTED = new AuthorizationDecision(true);
    private static final AuthorizationDecision DENIED = new AuthorizationDecision(false);

    private final ObjectProvider<PermissionChecker> checker; // lấy lười: advisor được tạo trước bean của identity

    UseCaseAuthorizationManager(ObjectProvider<PermissionChecker> checker) {
        this.checker = checker;
    }

    @Override
    public AuthorizationResult authorize(
            Supplier<? extends @Nullable Authentication> authentication, MethodInvocation invocation) {
        var target = invocation.getThis();
        var method = AopUtils.getMostSpecificMethod(
                invocation.getMethod(), target == null ? null : AopUtils.getTargetClass(target));
        return decide(authentication, method);
    }

    static boolean isMarked(Method method) {
        return method.isAnnotationPresent(RequiresPermission.class)
                || method.isAnnotationPresent(AuthenticatedOnly.class)
                || method.isAnnotationPresent(PublicEndpoint.class)
                || method.isAnnotationPresent(SystemOnly.class);
    }

    /** Quyết định cho một phương thức có đánh dấu; cũng được hỏi ở cửa web trước khi đọc thân yêu cầu (Đ-76). */
    AuthorizationDecision decide(Supplier<? extends @Nullable Authentication> authentication, Method method) {
        var required = method.getAnnotation(RequiresPermission.class);
        boolean authenticatedOnly = method.isAnnotationPresent(AuthenticatedOnly.class);
        boolean publicEndpoint = method.isAnnotationPresent(PublicEndpoint.class);
        boolean systemOnly = method.isAnnotationPresent(SystemOnly.class);
        long markers = Stream.of(required != null, authenticatedOnly, publicEndpoint, systemOnly)
                .filter(Boolean::booleanValue)
                .count();
        if (markers != 1) {
            return DENIED; // ArchUnit chặn từ lúc build; lúc chạy thì đóng cửa
        }
        var actor = actorOf(authentication);
        if (publicEndpoint) {
            return actor != null && actor.isSystem() ? DENIED : GRANTED;
        }
        if (actor == null) {
            throw new AuthenticationCredentialsNotFoundException("Login required");
        }
        if (systemOnly) {
            return actor.isSystem() ? GRANTED : DENIED;
        }
        if (actor.isSystem() || actor.userId() == null) {
            return DENIED;
        }
        if (authenticatedOnly) {
            return GRANTED;
        }
        return allowed(actor, Objects.requireNonNull(required)) ? GRANTED : DENIED;
    }

    /** Người gọi; {@code null} khi chưa đăng nhập (ẩn danh hoặc luồng không có ngữ cảnh bảo mật). */
    private static @Nullable Actor actorOf(Supplier<? extends @Nullable Authentication> authentication) {
        Authentication caller;
        try {
            caller = authentication.get();
        } catch (AuthenticationCredentialsNotFoundException e) {
            return null; // endpoint công khai không cần đăng nhập; đánh dấu khác ném lại ở trên
        }
        return caller != null && caller.getPrincipal() instanceof ActorPrincipal principal ? principal.actor() : null;
    }

    private boolean allowed(Actor actor, RequiresPermission required) {
        if (required.value().length == 0 && required.anyOf().length == 0) {
            return false;
        }
        var permissions = checker.getObject();
        return Arrays.stream(required.value()).allMatch(p -> permissions.isAllowed(actor, p))
                && (required.anyOf().length == 0
                        || Arrays.stream(required.anyOf()).anyMatch(p -> permissions.isAllowed(actor, p)));
    }
}
