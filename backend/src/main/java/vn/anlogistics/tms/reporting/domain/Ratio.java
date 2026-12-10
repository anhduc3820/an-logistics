package vn.anlogistics.tms.reporting.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.jspecify.annotations.Nullable;

/** Một chỉ số dạng tử số trên mẫu số. Mẫu số 0 thì không có tỷ lệ (hiện "—"). */
public record Ratio(
        BigDecimal numerator,
        BigDecimal denominator,
        @Nullable BigDecimal percent) {

    public static Ratio of(BigDecimal numerator, BigDecimal denominator) {
        BigDecimal percent = denominator.signum() == 0
                ? null
                : numerator.multiply(BigDecimal.valueOf(100)).divide(denominator, 1, RoundingMode.HALF_UP);
        return new Ratio(numerator, denominator, percent);
    }

    public static Ratio of(long numerator, long denominator) {
        return of(BigDecimal.valueOf(numerator), BigDecimal.valueOf(denominator));
    }
}
