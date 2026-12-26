package vn.anlogistics.tms.masterdata.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.NumericColumn;

/** Quy tắc kiểm tra thông số loại xe (MDM-01, Đ-14): không cho phép số âm hoặc số vượt cột lưu. */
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
        checkMetric(violations, "payloadKg", payloadKg, NumericColumn.WEIGHT_KG);
        checkMetric(violations, "grossWeightKg", grossWeightKg, NumericColumn.WEIGHT_KG);
        checkMetric(violations, "volumeM3", volumeM3, NumericColumn.VOLUME_OR_QUANTITY);
        if (palletCapacity != null && palletCapacity < 0) {
            violations.add(new FieldViolation("palletCapacity", "NEGATIVE_VALUE", "Số pallet không được âm"));
        }
        checkMetric(violations, "innerLengthM", innerLengthM, NumericColumn.LENGTH_M);
        checkMetric(violations, "innerWidthM", innerWidthM, NumericColumn.LENGTH_M);
        checkMetric(violations, "innerHeightM", innerHeightM, NumericColumn.LENGTH_M);
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
    }

    private static void checkMetric(
            List<FieldViolation> violations, String field, @Nullable BigDecimal value, NumericColumn column) {
        if (value != null && value.signum() < 0) {
            violations.add(new FieldViolation(field, "NEGATIVE_VALUE", "Giá trị không được âm"));
        } else if (!column.fits(value)) {
            violations.add(new FieldViolation(field, "TOO_LARGE", "Giá trị quá lớn"));
        }
    }
}
