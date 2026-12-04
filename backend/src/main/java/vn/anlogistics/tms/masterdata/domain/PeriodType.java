package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Loại kỳ bảng kê của hợp đồng theo Đ-14 (MDM-05, BR-23). */
public enum PeriodType {
    WEEK,
    SEMI_MONTH,
    MONTH;

    public static PeriodType parse(String raw) {
        try {
            return PeriodType.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("periodType", "INVALID_PERIOD_TYPE", "Loại kỳ không hợp lệ")));
        }
    }
}
