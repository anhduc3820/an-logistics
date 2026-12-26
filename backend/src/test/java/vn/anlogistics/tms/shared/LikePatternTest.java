package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Ký tự đại diện của {@code ilike} do người dùng gõ phải được hiểu là ký tự thường (Đ-77). */
class LikePatternTest {

    @Test
    void escapesWildcardsAndBackslash() {
        assertThat(LikePattern.contains(" 50%_a\\b ")).isEqualTo("%50\\%\\_a\\\\b%");
    }

    @Test
    void keepsOrdinaryTextIncludingVietnamese() {
        assertThat(LikePattern.contains("Cát Lái")).isEqualTo("%Cát Lái%");
    }
}
