package vn.anlogistics.tms.settlement.domain;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Máy trạng thái và quy tắc chốt kỳ, đề nghị mở lại, Ban giám đốc duyệt mở lại (RPT-02, BR-24, BR-25). */
public final class SettlementPeriodPolicy {

    private SettlementPeriodPolicy() {}

    public static int nextVersionOnClose(SettlementPeriodStatus currentStatus, int currentVersion) {
        if (currentStatus != SettlementPeriodStatus.OPEN) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        return currentVersion + 1;
    }

    public static void assertCanRequestReopen(
            SettlementPeriodStatus currentStatus,
            @Nullable String reasonCode,
            boolean activeInReopenGroup,
            boolean requiresNote,
            @Nullable String reasonText) {
        if (currentStatus != SettlementPeriodStatus.CLOSED) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        if (reasonCode == null || reasonCode.isBlank() || !activeInReopenGroup) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("reasonCode", "REASON_REQUIRED", "Bắt buộc chọn lý do mở lại kỳ")));
        }
        if (requiresNote && (reasonText == null || reasonText.isBlank())) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("reasonText", "NOTE_REQUIRED", "Lý do này bắt buộc nhập ghi chú")));
        }
    }

    /** Bỏ qua sai lệch của kỳ đã chốt cần ghi chú, và chỉ khi sai lệch còn mở (BR-24, Đ-68). */
    public static void assertCanIgnoreDiscrepancy(DiscrepancyStatus status, @Nullable String note) {
        if (status != DiscrepancyStatus.OPEN) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        if (note == null || note.isBlank()) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("note", "NOTE_REQUIRED", "Bắt buộc ghi lý do bỏ qua sai lệch")));
        }
    }

    public static void assertCanDecideReopen(
            SettlementPeriodStatus periodStatus,
            ReopenRequestStatus requestStatus,
            UUID requestedBy,
            UUID actorUserId) {
        if (periodStatus != SettlementPeriodStatus.REOPEN_REQUESTED || requestStatus != ReopenRequestStatus.PENDING) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        if (actorUserId.equals(requestedBy)) {
            throw new BusinessRuleViolation(ErrorCode.FORBIDDEN);
        }
    }
}
