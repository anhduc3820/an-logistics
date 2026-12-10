package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class PhotoLinkCodeTest {

    @Test
    void generatesWellFormedUniqueCodesWithAtLeast128BitsOfEntropy() {
        var random = new SecureRandom();
        var seen = new HashSet<String>();
        for (int i = 0; i < 1000; i++) {
            String code = PhotoLinkCode.generate(random);
            assertThat(PhotoLinkCode.isWellFormed(code)).isTrue();
            seen.add(code);
        }
        assertThat(seen).hasSize(1000);
        // 62^22 > 2^128
        assertThat(Math.log(62) / Math.log(2) * PhotoLinkCode.LENGTH).isGreaterThan(128.0);
    }

    @Test
    void rejectsMalformedCodes() {
        assertThat(PhotoLinkCode.isWellFormed(null)).isFalse();
        assertThat(PhotoLinkCode.isWellFormed("abc")).isFalse();
        assertThat(PhotoLinkCode.isWellFormed("!".repeat(PhotoLinkCode.LENGTH))).isFalse();
    }
}
