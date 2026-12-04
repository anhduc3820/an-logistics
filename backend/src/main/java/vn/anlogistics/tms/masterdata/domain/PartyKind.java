package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Loại bên gửi/nhận theo Đ-14 (MDM-04). */
public enum PartyKind {
    WAREHOUSE,
    FACTORY,
    DEALER,
    STORE,
    PORT,
    OTHER;

    public static PartyKind parse(String raw) {
        try {
            return PartyKind.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("kind", "INVALID_PARTY_KIND", "Loại bên gửi/nhận không hợp lệ")));
        }
    }
}
