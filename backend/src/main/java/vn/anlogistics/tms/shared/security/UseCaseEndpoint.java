package vn.anlogistics.tms.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Trên phương thức controller: use case mà endpoint này gọi. springdoc đọc đánh dấu quyền của use case đó để ghi
 * {@code x-permission} vào {@code api/openapi.yaml} (tab 4 § Quy ước API, Đ-32).
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface UseCaseEndpoint {

    Class<?> value();
}
