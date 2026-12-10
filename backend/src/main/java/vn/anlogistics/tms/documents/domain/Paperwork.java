package vn.anlogistics.tms.documents.domain;

import static vn.anlogistics.tms.documents.domain.PaperworkStatus.COLLECTED_BY_DRIVER;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.NOT_COLLECTED;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.NOT_REQUIRED;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.RECEIVED_BY_OFFICE;
import static vn.anlogistics.tms.documents.domain.PaperworkStatus.RETURNED_TO_CUSTOMER;

import java.util.List;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/**
 * Vòng đời chứng từ gốc (BR-20, Đ-42): {@code NOT_COLLECTED → COLLECTED_BY_DRIVER → RECEIVED_BY_OFFICE →
 * RETURNED_TO_CUSTOMER}, không bỏ bước. Mỗi hàm trả các trạng thái đi qua, theo thứ tự.
 */
public final class Paperwork {

    private Paperwork() {}

    public static PaperworkStatus initial(boolean required) {
        return required ? NOT_COLLECTED : NOT_REQUIRED;
    }

    /** Tài xế báo đã thu; báo lại hoặc đơn không cần chứng từ thì không đổi. */
    public static List<PaperworkStatus> collect(PaperworkStatus from) {
        return from == NOT_COLLECTED ? List.of(COLLECTED_BY_DRIVER) : List.of();
    }

    /** Văn phòng đã nhận; từ {@code NOT_COLLECTED} thì ghi đủ hai bước (Đ-42). */
    public static List<PaperworkStatus> receive(PaperworkStatus from) {
        return switch (from) {
            case NOT_COLLECTED -> List.of(COLLECTED_BY_DRIVER, RECEIVED_BY_OFFICE);
            case COLLECTED_BY_DRIVER -> List.of(RECEIVED_BY_OFFICE);
            case NOT_REQUIRED, RECEIVED_BY_OFFICE, RETURNED_TO_CUSTOMER -> throw illegal();
        };
    }

    public static PaperworkStatus returnToCustomer(PaperworkStatus from, boolean returnRequired) {
        if (from != RECEIVED_BY_OFFICE || !returnRequired) {
            throw illegal();
        }
        return RETURNED_TO_CUSTOMER;
    }

    /** Đơn huỷ hoặc đã tách thành đơn con: đơn này không còn nợ chứng từ nếu chưa thu (Đ-42). */
    public static List<PaperworkStatus> waive(PaperworkStatus from) {
        return from == NOT_COLLECTED ? List.of(NOT_REQUIRED) : List.of();
    }

    private static BusinessRuleViolation illegal() {
        return new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
    }
}
