package vn.anlogistics.tms.shared.infrastructure;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/**
 * Hỏi quyền của use case mà endpoint khai báo ({@link UseCaseEndpoint}) trước khi đọc thân yêu cầu, để người thiếu
 * quyền luôn nhận 403 thay vì lỗi kiểm dữ liệu (Đ-76). Chốt chặn ở use case vẫn giữ nguyên và vẫn là nơi quyết định
 * cuối; lớp này dùng chung đúng một cách quyết định với nó.
 */
final class EndpointAuthorizationInterceptor implements HandlerInterceptor {

    private final UseCaseAuthorizationManager authorization;
    private final Map<Class<?>, List<Method>> markedMethods = new ConcurrentHashMap<>();

    EndpointAuthorizationInterceptor(UseCaseAuthorizationManager authorization) {
        this.authorization = authorization;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // Luồng SSE quay lại đây lần nữa khi kết thúc; lúc đó quyền đã được hỏi rồi
        if (request.getDispatcherType() != DispatcherType.REQUEST || !(handler instanceof HandlerMethod method)) {
            return true;
        }
        var endpoint = method.getMethodAnnotation(UseCaseEndpoint.class);
        if (endpoint == null) {
            return true; // ArchUnit bắt mọi endpoint nghiệp vụ khai báo use case; use case vẫn tự kiểm
        }
        for (var useCase : markedMethods.computeIfAbsent(endpoint.value(), EndpointAuthorizationInterceptor::marked)) {
            var decision = authorization.decide(
                    () -> SecurityContextHolder.getContext().getAuthentication(), useCase);
            if (!decision.isGranted()) {
                throw new AccessDeniedException("Access Denied");
            }
        }
        return true;
    }

    private static List<Method> marked(Class<?> useCase) {
        return Arrays.stream(useCase.getDeclaredMethods())
                .filter(m -> !m.isSynthetic() && UseCaseAuthorizationManager.isMarked(m))
                .toList();
    }
}
