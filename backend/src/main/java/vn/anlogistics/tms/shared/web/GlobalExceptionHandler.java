package vn.anlogistics.tms.shared.web;

import jakarta.persistence.OptimisticLockException;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.PropertyBindingException;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.RequestIds;
import vn.anlogistics.tms.shared.StorageUnavailableException;

/**
 * Chuyển mọi lỗi thành Problem Details RFC 9457 có {@code code} và {@code requestId} (tab 4 § Quy ước API, § Mã lỗi).
 * Lỗi 500 chỉ trả {@code requestId} (tab 7 § Bảo mật ứng dụng).
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String RETRY_AFTER_SECONDS = "20";
    private static final int MAX_CAUSES = 20;

    /** SQLState của PostgreSQL: {@code lock_not_available}, {@code deadlock_detected}. */
    private static final Set<String> LOCK_FAILURES = Set.of("55P03", "40P01");

    /**
     * SQLState khi PostgreSQL không nhận chính giá trị được gửi: chữ quá dài, số quá lớn, U+0000, JSON sai. Vi phạm ràng
     * buộc không nằm ở đây: đó là lỗi của ứng dụng và phải là 500.
     */
    private static final Set<String> REFUSED_VALUES = Set.of("22001", "22003", "22021", "22023", "22P02", "22P05");

    private static final String REFUSED_VALUE_DETAIL =
            "Dữ liệu gửi lên có giá trị quá lớn, sai dạng hoặc chứa ký tự không lưu được";

    @ExceptionHandler(BusinessRuleViolation.class)
    ResponseEntity<ProblemDetail> businessRule(BusinessRuleViolation violation) {
        return respond(ProblemDetailsFactory.of(violation.code(), null, violation.details(), RequestIds.current()));
    }

    /** Kho tệp tạm thời hỏng: máy gọi được gửi lại sau (503 kèm {@code Retry-After}, tab 4 § Mã lỗi). */
    @ExceptionHandler(StorageUnavailableException.class)
    ResponseEntity<ProblemDetail> storageUnavailable(StorageUnavailableException ex) {
        log.error("File storage unavailable", ex);
        return respond(ProblemDetailsFactory.of(ErrorCode.SERVICE_UNAVAILABLE, null, List.of(), RequestIds.current()));
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    ResponseEntity<ProblemDetail> versionConflict(RuntimeException ex) {
        return respond(ProblemDetailsFactory.of(ErrorCode.VERSION_CONFLICT, null, List.of(), RequestIds.current()));
    }

    /** Thiếu quyền khi use case kiểm (P02 trở đi) → 403 FORBIDDEN, không rơi vào 500 (tab 4 § Mã lỗi). */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> forbidden(AccessDeniedException ex) {
        return respond(ProblemDetailsFactory.of(ErrorCode.FORBIDDEN, null, List.of(), RequestIds.current()));
    }

    /** Chưa đăng nhập khi lỗi xác thực ném ra trong controller → 401 UNAUTHENTICATED (tab 4 § Mã lỗi). */
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> unauthenticated(AuthenticationException ex) {
        return respond(ProblemDetailsFactory.of(ErrorCode.UNAUTHENTICATED, null, List.of(), RequestIds.current()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception ex) {
        if (hasSqlState(ex, REFUSED_VALUES)) {
            // thông điệp của CSDL có thể chứa dữ liệu người dùng nên không ghi
            log.warn("Database refused a value: {}", ex.getClass().getName());
            return respond(ProblemDetailsFactory.of(
                    ErrorCode.VALIDATION_FAILED, REFUSED_VALUE_DETAIL, List.of(), RequestIds.current()));
        }
        // đợi khoá quá hạn hoặc khoá chéo: giao dịch đã huỷ, gửi lại nguyên yêu cầu thì có thể thành công
        if (hasSqlState(ex, LOCK_FAILURES)) {
            log.warn("Database lock not available", ex);
            return respond(
                    ProblemDetailsFactory.of(ErrorCode.SERVICE_UNAVAILABLE, null, List.of(), RequestIds.current()));
        }
        log.error("Unhandled exception", ex);
        return respond(ProblemDetailsFactory.internalError(RequestIds.current()));
    }

    private static boolean hasSqlState(Throwable error, Set<String> states) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < MAX_CAUSES; depth++) {
            if (current instanceof SQLException sql && states.contains(String.valueOf(sql.getSQLState()))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return asObject(
                ProblemDetailsFactory.of(ErrorCode.MALFORMED_REQUEST, null, unreadableField(ex), RequestIds.current()));
    }

    /** Nêu trường JSON thiếu hoặc sai kiểu nếu biết (Đ-76); chỉ nêu tên trường, không lặp lại giá trị đã gửi. */
    private static List<FieldViolation> unreadableField(HttpMessageNotReadableException ex) {
        if (!(ex.getCause() instanceof MismatchedInputException mismatch)
                || mismatch instanceof PropertyBindingException) {
            return List.of();
        }
        var field = new StringBuilder();
        for (var step : mismatch.getPath()) {
            if (step.getPropertyName() == null) {
                field.append('[').append(step.getIndex()).append(']');
            } else {
                field.append(field.isEmpty() ? "" : ".").append(step.getPropertyName());
            }
        }
        return field.isEmpty()
                ? List.of()
                : List.of(new FieldViolation(
                        field.toString(),
                        "MISSING_OR_INVALID",
                        "Trường " + field + " còn thiếu hoặc sai kiểu dữ liệu"));
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldViolation(e.getField(), codeOf(e.getCode()), messageOf(e.getDefaultMessage())))
                .toList();
        return asObject(ProblemDetailsFactory.of(ErrorCode.VALIDATION_FAILED, null, errors, RequestIds.current()));
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolation(
                                result.getMethodParameter().getParameterName() == null
                                        ? ""
                                        : result.getMethodParameter().getParameterName(),
                                codeOf(
                                        error.getCodes() == null || error.getCodes().length == 0
                                                ? null
                                                : error.getCodes()[error.getCodes().length - 1]),
                                messageOf(error.getDefaultMessage()))))
                .toList();
        return asObject(ProblemDetailsFactory.of(ErrorCode.VALIDATION_FAILED, null, errors, RequestIds.current()));
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        var name = ex.getParameterName();
        var error = new FieldViolation(name, "MISSING_OR_INVALID", "Thiếu tham số " + name);
        return asObject(
                ProblemDetailsFactory.of(ErrorCode.MALFORMED_REQUEST, null, List.of(error), RequestIds.current()));
    }

    /** Lỗi chuẩn khác của Spring MVC (404, 405, 415…): giữ thân của Spring, thêm code và requestId. */
    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        // Spring để trống thân và tự dựng ở lớp cha; dựng ở đây để thân nào cũng có code và requestId (Đ-77)
        var content = body == null && ex instanceof ErrorResponse error ? error.getBody() : body;
        if (content instanceof ProblemDetail problem) {
            var code = codeForStatus(statusCode.value());
            if (code != null) {
                problem.setProperty("code", code.name());
            }
            var requestId = RequestIds.current();
            if (requestId != null) {
                problem.setProperty("requestId", requestId);
            }
        }
        return super.handleExceptionInternal(ex, content, headers, statusCode, request);
    }

    private static @Nullable ErrorCode codeForStatus(int status) {
        return switch (status) {
            case 400 -> ErrorCode.MALFORMED_REQUEST;
            case 401 -> ErrorCode.UNAUTHENTICATED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 422 -> ErrorCode.VALIDATION_FAILED;
            case 500 -> ErrorCode.INTERNAL_ERROR;
            default -> null;
        };
    }

    private static String codeOf(@Nullable String code) {
        return code == null ? "INVALID" : code;
    }

    private static String messageOf(@Nullable String message) {
        return message == null ? "" : message;
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        var response = ResponseEntity.status(problem.getStatus());
        if (problem.getStatus() == ErrorCode.SERVICE_UNAVAILABLE.status()) {
            response.header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
        }
        return response.body(problem);
    }

    private static ResponseEntity<Object> asObject(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
