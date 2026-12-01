package vn.anlogistics.tms.shared.web;

import io.swagger.v3.oas.models.Operation;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/**
 * Công bố quyền của mỗi API qua {@code x-permission} (ADR-18, tab 4). Endpoint thiếu {@link UseCaseEndpoint} không có
 * trường này và làm {@code EndpointPermissionIT} lỗi.
 */
@Component
class PermissionOperationCustomizer implements OperationCustomizer {

    @Override
    public Operation customize(Operation operation, HandlerMethod handler) {
        var endpoint = handler.getMethodAnnotation(UseCaseEndpoint.class);
        if (endpoint != null) {
            operation.addExtension("x-permission", UseCasePermission.describe(endpoint.value()));
        }
        return operation;
    }
}
