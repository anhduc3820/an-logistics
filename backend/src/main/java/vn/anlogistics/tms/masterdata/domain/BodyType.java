package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Kiểu thùng xe theo Đ-14 (MDM-01). */
public enum BodyType {
    CLOSED,
    CANVAS,
    OPEN,
    REFRIGERATED,
    FLATBED,
    CONTAINER_CHASSIS,
    OTHER;

    public static @Nullable BodyType parseOptional(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return BodyType.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("bodyType", "INVALID_BODY_TYPE", "Kiểu thùng không hợp lệ")));
        }
    }
}
