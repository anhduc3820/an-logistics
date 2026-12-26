package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Dạng địa chỉ email mà danh mục chấp nhận; dùng chung cho email liên hệ và email nhận thông báo (MDM-04, Đ-76). */
public final class EmailAddress {

    public static final int MAX_LENGTH = 120;

    private static final Pattern FORMAT = Pattern.compile("^[^@\\s,;<>]+@[^@\\s,;<>]+\\.[^@\\s,;<>]{2,}$");

    private EmailAddress() {}

    public static boolean isValid(String email) {
        return email.length() <= MAX_LENGTH && FORMAT.matcher(email).matches();
    }

    /** Email tuỳ chọn: bỏ khoảng trắng hai đầu, để trống thì là không có, sai dạng thì báo lỗi ở {@code field}. */
    public static @Nullable String optional(String field, @Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        var email = raw.trim();
        if (!isValid(email)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(field, "INVALID_EMAIL", "Địa chỉ email không hợp lệ")));
        }
        return email;
    }
}
