package vn.anlogistics.tms.shared.web;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Giá trị {@code x-permission} của một use case: {@code public}, {@code authenticated} hoặc {@code {allOf, anyOf}}. */
final class UseCasePermission {

    private UseCasePermission() {}

    static Object describe(Class<?> useCase) {
        var marked = Arrays.stream(useCase.getDeclaredMethods())
                .filter(method -> !method.isSynthetic() && isMarked(method))
                .toList();
        if (marked.size() != 1) {
            throw new IllegalStateException(
                    useCase.getName() + " must have exactly one marked method, found " + marked.size());
        }
        var method = marked.getFirst();
        if (method.isAnnotationPresent(SystemOnly.class)) {
            throw new IllegalStateException(useCase.getName() + " is @SystemOnly and cannot be an endpoint");
        }
        if (method.isAnnotationPresent(PublicEndpoint.class)) {
            return "public";
        }
        if (method.isAnnotationPresent(AuthenticatedOnly.class)) {
            return "authenticated";
        }
        var required = method.getAnnotation(RequiresPermission.class);
        var value = new LinkedHashMap<String, List<String>>();
        put(value, "allOf", required.value());
        put(value, "anyOf", required.anyOf());
        return value;
    }

    private static boolean isMarked(Method method) {
        return method.isAnnotationPresent(RequiresPermission.class)
                || method.isAnnotationPresent(AuthenticatedOnly.class)
                || method.isAnnotationPresent(PublicEndpoint.class)
                || method.isAnnotationPresent(SystemOnly.class);
    }

    private static void put(LinkedHashMap<String, List<String>> target, String key, Permission[] permissions) {
        if (permissions.length > 0) {
            target.put(key, Arrays.stream(permissions).map(Permission::code).toList());
        }
    }
}
