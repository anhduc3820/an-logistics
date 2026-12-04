package vn.anlogistics.tms.identity.domain;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Kiểm tra chính sách mật khẩu (PLT-01, tab 7 § Đăng nhập và phiên): tối thiểu 8 ký tự, không nằm trong danh sách
 * mật khẩu phổ biến.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    private static final String RESOURCE = "/identity/common-passwords.txt";

    private final Set<String> commonPasswords;

    public PasswordPolicy(Set<String> commonPasswords) {
        this.commonPasswords = commonPasswords.stream()
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public static PasswordPolicy defaultPolicy() {
        try (var stream = PasswordPolicy.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing common password list: " + RESOURCE);
            }
            try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                return new PasswordPolicy(reader.lines().collect(Collectors.toSet()));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot load common password list", ex);
        }
    }

    public void validate(String password, String fieldName) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(fieldName, "PASSWORD_TOO_SHORT", "Mật khẩu phải có ít nhất 8 ký tự")));
        }
        if (commonPasswords.contains(password.trim().toLowerCase(Locale.ROOT))) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            fieldName, "COMMON_PASSWORD", "Mật khẩu nằm trong danh sách mật khẩu phổ biến")));
        }
    }
}
