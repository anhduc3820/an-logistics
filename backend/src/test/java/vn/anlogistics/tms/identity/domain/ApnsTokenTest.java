package vn.anlogistics.tms.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApnsTokenTest {

    @Test
    void PLT03_acceptsHexTokens() {
        assertThat(ApnsToken.isAcceptable("ab".repeat(32))).isTrue();
        assertThat(ApnsToken.isAcceptable("AB12".repeat(20))).isTrue();
    }

    @Test
    void PLT03_rejectsOtherShapes() {
        assertThat(ApnsToken.isAcceptable("")).isFalse();
        assertThat(ApnsToken.isAcceptable("ab".repeat(10))).isFalse();
        assertThat(ApnsToken.isAcceptable("zz".repeat(32))).isFalse();
        assertThat(ApnsToken.isAcceptable("ab".repeat(32) + "/../x")).isFalse();
        assertThat(ApnsToken.isAcceptable("ab".repeat(101))).isFalse();
    }
}
