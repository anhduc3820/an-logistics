package vn.anlogistics.tms.shared.infrastructure;

import java.util.List;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;

/**
 * Việc nền ({@code @Scheduled}) và nơi nhận sự kiện ({@code @ApplicationModuleListener}) chạy dưới
 * {@link Actor#system()} (tab 1 § Việc chạy nền). Chỉ đặt khi luồng chưa có ai đăng nhập: người dùng gọi tới thì giữ
 * nguyên người dùng, nên bị {@code @SystemOnly} chặn.
 */
final class SystemActorInterceptor implements MethodInterceptor {

    private record SystemPrincipal(Actor actor) implements ActorPrincipal {}

    @Override
    public @Nullable Object invoke(MethodInvocation invocation) throws Throwable {
        var holder = SecurityContextHolder.getContextHolderStrategy();
        var previous = holder.getContext();
        if (previous.getAuthentication() != null) {
            return invocation.proceed();
        }
        var context = holder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SystemPrincipal(Actor.system()), null, List.of()));
        holder.setContext(context);
        try {
            return invocation.proceed();
        } finally {
            holder.setContext(previous);
        }
    }
}
