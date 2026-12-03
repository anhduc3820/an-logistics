package vn.anlogistics.tms.identity.domain;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Chuẩn hoá số điện thoại Việt Nam về E.164 ({@code +84...}) bằng libphonenumber (PLT-01, tab 7). */
public final class PhoneNormalizer {

    private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();
    private static final String DEFAULT_REGION = "VN";

    private PhoneNormalizer() {}

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw invalid();
        }
        try {
            var parsed = UTIL.parse(raw.trim(), DEFAULT_REGION);
            if (!UTIL.isValidNumber(parsed)) {
                throw invalid();
            }
            return UTIL.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException ex) {
            throw invalid();
        }
    }

    private static BusinessRuleViolation invalid() {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED,
                List.of(new FieldViolation("phone", "INVALID_PHONE", "Số điện thoại không hợp lệ")));
    }
}
