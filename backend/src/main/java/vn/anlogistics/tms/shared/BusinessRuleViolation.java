package vn.anlogistics.tms.shared;

import java.util.List;

/**
 * Lỗi nghiệp vụ (vi phạm BR-xx): {@code BusinessRuleViolation(code, details)} được chuyển thành Problem Details
 * (tab 9 § Quy ước máy chủ). Không trả lỗi bằng {@code null} hay boolean.
 */
public class BusinessRuleViolation extends RuntimeException {

    private final ErrorCode code;
    private final List<FieldViolation> details;

    public BusinessRuleViolation(ErrorCode code, List<FieldViolation> details) {
        super(code.name());
        this.code = code;
        this.details = List.copyOf(details);
    }

    public BusinessRuleViolation(ErrorCode code) {
        this(code, List.of());
    }

    public ErrorCode code() {
        return code;
    }

    public List<FieldViolation> details() {
        return details;
    }
}
