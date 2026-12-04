package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Phân loại phương tiện theo Đ-14: xe tải, đầu kéo, rơ-moóc. */
public enum VehicleKind {
    TRUCK,
    TRACTOR,
    TRAILER;

    public static VehicleKind parse(String raw) {
        try {
            return VehicleKind.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("kind", "INVALID_VEHICLE_KIND", "Loại phương tiện không hợp lệ")));
        }
    }
}
