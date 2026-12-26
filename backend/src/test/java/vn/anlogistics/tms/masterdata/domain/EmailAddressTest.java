package vn.anlogistics.tms.masterdata.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

class EmailAddressTest {

    @Test
    void BUG009_acceptsValidOrMissingEmail() {
        assertThat(EmailAddress.optional("contactEmail", " Kho.A@example.vn ")).isEqualTo("Kho.A@example.vn");
        assertThat(EmailAddress.optional("contactEmail", null)).isNull();
        assertThat(EmailAddress.optional("contactEmail", "  ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"khong-phai-email", "a@b", "a b@example.vn", "a@example.vn,b@example.vn", "@example.vn"})
    void BUG009_rejectsMalformedEmail(String raw) {
        assertThatThrownBy(() -> EmailAddress.optional("contactEmail", raw))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.details()).singleElement().satisfies(v -> {
                            assertThat(v.field()).isEqualTo("contactEmail");
                            assertThat(v.code()).isEqualTo("INVALID_EMAIL");
                        }));
    }
}
