package vn.anlogistics.tms.masterdata.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Quy tắc kiểm tra thông số loại xe (MDM-01, Đ-14): không cho phép số âm. */
public final class VehicleTypePolicy {

    private VehicleTypePolicy() {}

    public static void validateMetrics(
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable BigDecimal innerLengthM,
            @Nullable BigDecimal innerWidthM,
            @Nullable BigDecimal innerHeightM) {
        var violations = new ArrayList<FieldViolation>();
        checkNonNegative(violations, "payloadKg", payloadKg);
        checkNonNegative(violations, "grossWeightKg", grossWeightKg);
        checkNonNegative(violations, "volumeM3", volumeM3);
        if (palletCapacity != null && palletCapacity < 0) {
            violations.add(new FieldViolation("palletCapacity", "NEGATIVE_VALUE", "Số pallet không được âm"));
        }
        checkNonNegative(violations, "innerLengthM", innerLengthM);
        checkNonNegative(violations, "innerWidthM", innerWidthM);
        checkNonNegative(violations, "innerHeightM", innerHeightM);
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
    }

    private static void checkNonNegative(List<FieldViolation> violations, String field, @Nullable BigDecimal value) {
        if (value != null && value.signum() < 0) {
            violations.add(new FieldViolation(field, "NEGATIVE_VALUE", "Giá trị không được âm"));
        }
    }
}
