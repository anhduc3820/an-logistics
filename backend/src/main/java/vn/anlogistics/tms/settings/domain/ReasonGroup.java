package vn.anlogistics.tms.settings.domain;

import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** 11 nhóm lý do theo Đ-12 và DDL {@code settings.reason_codes} (Đ-13). */
public enum ReasonGroup {
    ORDER_EDIT,
    CANCEL,
    RESCHEDULE,
    FAILED,
    REJECT,
    ISSUE,
    SKIP,
    INCIDENT,
    BACKFILL,
    EDIT,
    REOPEN;

    public static ReasonGroup parse(String raw) {
        try {
            return ReasonGroup.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("groupCode", "INVALID_REASON_GROUP", "Nhóm lý do không hợp lệ")));
        }
    }
}
