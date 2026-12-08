package vn.anlogistics.tms.shared.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Dựng Problem Details RFC 9457 {@code {type,title,status,detail,code,errors[],requestId}} (tab 4 § Quy ước API).
 * {@code title} là cụm chuẩn của mã HTTP; giao diện hiển thị tiếng Việt theo {@code code}.
 */
final class ProblemDetailsFactory {

    private ProblemDetailsFactory() {}

    static ProblemDetail of(
            ErrorCode code, @Nullable String detail, List<FieldViolation> errors, @Nullable String requestId) {
        var problem = ProblemDetail.forStatus(code.status());
        problem.setType(code.type());
        problem.setTitle(HttpStatus.valueOf(code.status()).getReasonPhrase());
        if (detail != null) {
            problem.setDetail(detail);
        }
        problem.setProperty("code", code.name());
        if (!errors.isEmpty()) {
            // cảnh báo chưa xác nhận không phải lỗi: trả ở warnings[] (tab 4 § Mã lỗi, Đ-27)
            problem.setProperty(
                    code == ErrorCode.WARNINGS_NOT_ACKNOWLEDGED ? "warnings" : "errors",
                    errors.stream().map(ProblemDetailsFactory::toMap).toList());
        }
        if (requestId != null) {
            problem.setProperty("requestId", requestId);
        }
        return problem;
    }

    /** Lỗi không lường trước: chỉ trả {@code requestId}, không lộ chi tiết (tab 4, tab 7). */
    static ProblemDetail internalError(@Nullable String requestId) {
        var problem = ProblemDetail.forStatus(ErrorCode.INTERNAL_ERROR.status());
        problem.setType(ErrorCode.INTERNAL_ERROR.type());
        problem.setTitle(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
        problem.setProperty("code", ErrorCode.INTERNAL_ERROR.name());
        if (requestId != null) {
            problem.setProperty("requestId", requestId);
        }
        return problem;
    }

    private static Map<String, String> toMap(FieldViolation violation) {
        var map = new LinkedHashMap<String, String>();
        map.put("field", violation.field());
        map.put("code", violation.code());
        map.put("message", violation.message());
        return map;
    }
}
