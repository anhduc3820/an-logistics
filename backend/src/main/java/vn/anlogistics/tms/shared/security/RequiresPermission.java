package vn.anlogistics.tms.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Use case cần quyền, do Casbin quyết định (ADR-18, ADR-23). {@link #value}: cần đủ mọi quyền liệt kê (thường chỉ
 * một); {@link #anyOf}: cần ít nhất một. Để trống cả hai thì bị từ chối (ArchUnit chặn từ lúc build).
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    Permission[] value() default {};

    Permission[] anyOf() default {};
}
