package vn.anlogistics.tms.shared.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Log không chứa số điện thoại đầy đủ; che thành +84****5678 (tab 7 § Bảo mật ứng dụng). */
class PhoneMaskerTest {

    @Test
    void masksE164Number() {
        assertThat(PhoneMasker.mask("+84901234567")).isEqualTo("+84****4567");
    }

    @Test
    void masksLocalNumberStartingWithZero() {
        assertThat(PhoneMasker.mask("0901234567")).isEqualTo("+84****4567");
    }

    @Test
    void masksNumberInsideSentence() {
        assertThat(PhoneMasker.mask("login failed for +84912345678 from app"))
                .isEqualTo("login failed for +84****5678 from app");
    }

    @Test
    void masksSeveralNumbers() {
        assertThat(PhoneMasker.mask("0901234567, 0387654321")).isEqualTo("+84****4567, +84****4321");
    }

    @Test
    void leavesOtherDigitsAlone() {
        assertThat(PhoneMasker.mask("order DH-2611-00123 weighs 123456789 g"))
                .isEqualTo("order DH-2611-00123 weighs 123456789 g");
    }

    @Test
    void masksNumberWrittenWithSpaces() {
        assertThat(PhoneMasker.mask("call +84 90 123 4567 now")).isEqualTo("call +84****4567 now");
    }

    @Test
    void masksNumberWrittenWithDotsOrDashes() {
        assertThat(PhoneMasker.mask("090.123.4567")).isEqualTo("+84****4567");
        assertThat(PhoneMasker.mask("090-123-4567")).isEqualTo("+84****4567");
    }

    @Test
    void leavesElevenDigitAmountStartingWith84Alone() {
        assertThat(PhoneMasker.mask("amount 84901234567 VND")).isEqualTo("amount 84901234567 VND");
    }

    @Test
    void leavesDecimalFractionAlone() {
        assertThat(PhoneMasker.mask("ratio 1.0901234567")).isEqualTo("ratio 1.0901234567");
    }

    @Test
    void leavesUuidAlone() {
        var text = "trip 0190a5c4-0901-7234-8567-0123456789ab";
        assertThat(PhoneMasker.mask(text)).isEqualTo(text);
    }
}
