package vn.anlogistics.tms.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class PhoneNormalizerTest {

    @Test
    void normalizesVietnameseLocalPhoneToE164() {
        assertThat(PhoneNormalizer.normalize("0901234567")).isEqualTo("+84901234567");
        assertThat(PhoneNormalizer.normalize(" 090 123 4567 ")).isEqualTo("+84901234567");
        assertThat(PhoneNormalizer.normalize("+84901234567")).isEqualTo("+84901234567");
    }

    @Test
    void rejectsInvalidOrBlankPhone() {
        assertThatThrownBy(() -> PhoneNormalizer.normalize(null))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> PhoneNormalizer.normalize(""))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> PhoneNormalizer.normalize("not-a-phone"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> PhoneNormalizer.normalize("123"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(ClientType.values()).containsExactly(ClientType.WEB, ClientType.DRIVER_PWA);
    }
}
