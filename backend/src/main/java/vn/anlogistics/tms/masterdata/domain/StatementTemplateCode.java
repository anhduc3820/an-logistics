package vn.anlogistics.tms.masterdata.domain;

import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Mã mẫu bảng kê ghi trên hợp đồng (MDM-05). {@code settlement} mới là nơi dựng mẫu, nhưng {@code masterdata} không
 * được gọi nó, nên giữ bản sao danh sách mã; test giữ hai bên khớp nhau (Đ-76).
 */
public enum StatementTemplateCode {
    STANDARD,
    BY_STOP;

    /** Để trống thì dùng mẫu chuẩn. */
    public static StatementTemplateCode parse(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return STANDARD;
        }
        try {
            return StatementTemplateCode.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "statementTemplate", "INVALID_STATEMENT_TEMPLATE", "Mẫu bảng kê không có trong hệ thống")));
        }
    }
}
