package vn.anlogistics.tms.masterdata.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class CustomerDomainTest {

    @Test
    void defaultsAndValidProofRulesPass() {
        assertThat(CustomerProofPolicy.DEFAULT_PICKUP_MIN_PHOTOS).isEqualTo((short) 0);
        assertThat(CustomerProofPolicy.DEFAULT_DELIVERY_MIN_PHOTOS).isEqualTo((short) 1);
        assertThat(CustomerProofPolicy.DEFAULT_RECIPIENT_NAME_REQUIRED).isTrue();
        assertThatCode(() -> CustomerProofPolicy.validate((short) 0, (short) 2, (short) 24))
                .doesNotThrowAnyException();
        assertThat(PartyKind.parse("WAREHOUSE")).isEqualTo(PartyKind.WAREHOUSE);
    }

    @Test
    void rejectsInvalidPartyKindAndOutOfRangeProofRules() {
        assertThatThrownBy(() -> PartyKind.parse("INVALID"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> CustomerProofPolicy.validate((short) -1, (short) 25, (short) 0))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var v = (BusinessRuleViolation) ex;
                    assertThat(v.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(v.details()).hasSize(3);
                });
    }
}
