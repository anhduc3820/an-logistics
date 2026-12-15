package vn.anlogistics.tms.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class TrackingCodeTest {

    @Test
    void TRK04_generatedCodeIsWellFormedAndUnique() {
        var random = new SecureRandom();
        var seen = new HashSet<String>();
        for (int i = 0; i < 200; i++) {
            String code = TrackingCode.generate(random);
            assertThat(TrackingCode.isWellFormed(code)).isTrue();
            assertThat(seen.add(code)).isTrue();
        }
    }

    @Test
    void TRK04_malformedCodesAreRejected() {
        assertThat(TrackingCode.isWellFormed("")).isFalse();
        assertThat(TrackingCode.isWellFormed("A".repeat(21))).isFalse();
        assertThat(TrackingCode.isWellFormed("A".repeat(23))).isFalse();
        assertThat(TrackingCode.isWellFormed("A".repeat(21) + "-")).isFalse();
        assertThat(TrackingCode.isWellFormed("A".repeat(21) + "é")).isFalse();
        assertThat(TrackingCode.isWellFormed("A".repeat(22))).isTrue();
    }
}
