package vn.anlogistics.tms.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.jspecify.annotations.Nullable;

/** Giới hạn của cột {@code numeric(precision, scale)}, để số quá lớn là lỗi của ô nhập chứ không phải lỗi CSDL (Đ-77). */
public enum NumericColumn {
    /** Khối lượng (kg): {@code numeric(12,2)}. */
    WEIGHT_KG(12, 2),
    /** Thể tích (m³) và số lượng: {@code numeric(12,3)}. */
    VOLUME_OR_QUANTITY(12, 3),
    /** Kích thước thùng (m): {@code numeric(5,2)}. */
    LENGTH_M(5, 2);

    private final int scale;
    private final BigDecimal limit;

    NumericColumn(int precision, int scale) {
        this.scale = scale;
        this.limit = BigDecimal.TEN.pow(precision - scale);
    }

    /** PostgreSQL làm tròn rồi mới kiểm giới hạn nên ở đây cũng vậy. */
    public boolean fits(@Nullable BigDecimal value) {
        return value == null
                || value.abs().compareTo(limit) < 0
                        && value.setScale(scale, RoundingMode.HALF_UP).abs().compareTo(limit) < 0;
    }
}
