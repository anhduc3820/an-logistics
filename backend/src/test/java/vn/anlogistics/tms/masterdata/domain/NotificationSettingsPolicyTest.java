package vn.anlogistics.tms.masterdata.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** PLT-07: kiểm tra cấu hình thông báo email của khách (Đ-47, Đ-54). */
class NotificationSettingsPolicyTest {

    @Test
    void PLT07_normalizesLowercaseAndDeduplicates() {
        var clean = NotificationSettingsPolicy.normalize(
                true, List.of(" A@Kho.VN ", "a@kho.vn", "b@kho.vn"), List.of("DELIVERED", "DELIVERED", "PICKED_UP"));
        assertThat(clean.emails()).containsExactly("a@kho.vn", "b@kho.vn");
        assertThat(clean.events()).containsExactly("DELIVERED", "PICKED_UP");
    }

    @Test
    void PLT07_allowsDisabledWithNoEmails() {
        var clean = NotificationSettingsPolicy.normalize(false, List.of(), List.of());
        assertThat(clean.emails()).isEmpty();
    }

    @Test
    void PLT07_rejectsInvalidEmail() {
        assertThatThrownBy(() -> NotificationSettingsPolicy.normalize(true, List.of("khong-phai-email"), List.of()))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void PLT07_rejectsMoreThanFiveEmails() {
        var emails = List.of("a@x.vn", "b@x.vn", "c@x.vn", "d@x.vn", "e@x.vn", "f@x.vn");
        assertThatThrownBy(() -> NotificationSettingsPolicy.normalize(true, emails, List.of()))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolation) ex).details())
                        .extracting("code")
                        .contains("TOO_MANY"));
    }

    @Test
    void PLT07_rejectsUnknownEvent() {
        assertThatThrownBy(() -> NotificationSettingsPolicy.normalize(false, List.of(), List.of("CANCELLED")))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void PLT07_requiresEmailWhenEnabled() {
        assertThatThrownBy(() -> NotificationSettingsPolicy.normalize(true, List.of(), List.of("DELIVERED")))
                .isInstanceOf(BusinessRuleViolation.class);
    }
}
