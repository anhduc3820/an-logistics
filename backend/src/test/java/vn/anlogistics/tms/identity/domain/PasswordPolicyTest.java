package vn.anlogistics.tms.identity.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class PasswordPolicyTest {

    private final PasswordPolicy policy = PasswordPolicy.defaultPolicy();

    @Test
    void acceptsStrongPassword() {
        assertThatCode(() -> policy.validate("AnLog!2026#Safe", "password")).doesNotThrowAnyException();
    }

    @Test
    void rejectsShortOrNullPassword() {
        assertThatThrownBy(() -> policy.validate(null, "password")).isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> policy.validate("Ab1!xyz", "password"))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var violation = (BusinessRuleViolation) ex;
                    assert violation.code() == ErrorCode.VALIDATION_FAILED;
                    assert violation.details().getFirst().code().equals("PASSWORD_TOO_SHORT");
                });
    }

    @Test
    void rejectsCommonPasswordCaseInsensitive() {
        assertThatThrownBy(() -> policy.validate("Password123", "newPassword"))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var violation = (BusinessRuleViolation) ex;
                    assert violation.code() == ErrorCode.VALIDATION_FAILED;
                    assert violation.details().getFirst().field().equals("newPassword");
                    assert violation.details().getFirst().code().equals("COMMON_PASSWORD");
                });
    }
}
