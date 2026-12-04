package vn.anlogistics.tms.fleet.domain;

import java.util.List;
import java.util.Locale;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Chuẩn hoá biển số xe để kiểm trùng (MDM-02): bỏ khoảng trắng, dấu gạch ngang, dấu chấm và viết hoa. Ví dụ
 * {@code "51C-123.45"} và {@code "51c 12345"} đều cho {@code "51C12345"}.
 */
public final class PlateNormalizer {

    private PlateNormalizer() {}

    public static String normalize(String plate) {
        if (plate == null || plate.isBlank()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("plate", "INVALID_PLATE", "Biển số xe không được để trống")));
        }
        var normalized = plate.replaceAll("[\\s.\\-]+", "").toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("plate", "INVALID_PLATE", "Biển số xe không được để trống")));
        }
        return normalized;
    }
}
