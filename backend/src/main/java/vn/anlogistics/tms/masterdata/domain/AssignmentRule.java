package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Quy tắc xếp đơn vào kỳ bảng kê theo Đ-14 (MDM-05, BR-23). */
public enum AssignmentRule {
    LAST_DELIVERY_DONE,
    FIRST_PICKUP_DONE,
    PAPERWORK_RECEIVED;

    public static AssignmentRule parse(String raw) {
        try {
            return AssignmentRule.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "assignmentRule", "INVALID_ASSIGNMENT_RULE", "Quy tắc xếp kỳ không hợp lệ")));
        }
    }
}
