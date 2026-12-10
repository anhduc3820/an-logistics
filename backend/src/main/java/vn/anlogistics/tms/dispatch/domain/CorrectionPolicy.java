package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Quy tắc sửa số liệu sau khi chuyến hoàn thành và duyệt vượt ngưỡng (BR-22, Đ-05, Đ-15). */
public final class CorrectionPolicy {

    private static final BigDecimal MAX_STORED_PCT = new BigDecimal("9999.99");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record TripSnapshot(
            TripStatus status,
            boolean periodLocked,
            @Nullable BigDecimal odometerStartKm,
            @Nullable BigDecimal odometerEndKm) {}

    public record StopSnapshot(
            UUID stopId,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable Instant doneAt,
            @Nullable Instant departedAt,
            @Nullable HandledBy handledBy) {}

    public record Evaluation(
            @Nullable String oldValue,
            String normalizedNewValue,
            @Nullable BigDecimal deviationPct,
            boolean requiresApproval,
            CorrectionStatus initialStatus) {}

    private CorrectionPolicy() {}

    public static void assertReasonProvided(
            @Nullable String reasonCode, boolean reasonActiveInEditGroup, boolean requiresNote, @Nullable String note) {
        if (reasonCode == null || reasonCode.isBlank() || !reasonActiveInEditGroup) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("reasonCode", "REASON_REQUIRED", "Bắt buộc chọn lý do sửa số liệu")));
        }
        if (requiresNote && (note == null || note.isBlank())) {
            throw new BusinessRuleViolation(
                    ErrorCode.REASON_REQUIRED,
                    List.of(new FieldViolation("reasonText", "NOTE_REQUIRED", "Lý do này bắt buộc nhập ghi chú")));
        }
    }

    public static Evaluation evaluate(
            TripSnapshot trip,
            @Nullable StopSnapshot stop,
            CorrectionField field,
            String rawNewValue,
            int approvalThresholdPct) {
        if (trip.periodLocked()) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        if (trip.status() != TripStatus.COMPLETED) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        if (rawNewValue == null || rawNewValue.isBlank()) {
            throw invalidValue("Giá trị mới không được để trống");
        }
        if (field.isStopScoped() && stop == null) {
            throw invalidValue("Trường cấp điểm dừng bắt buộc truyền stopId");
        }
        if (!field.isStopScoped() && stop != null) {
            throw invalidValue("Trường cấp chuyến không nhận stopId");
        }

        return switch (field) {
            case ODOMETER_START, ODOMETER_END -> evaluateOdometer(trip, field, rawNewValue, approvalThresholdPct);
            case ARRIVED_AT, WORK_STARTED_AT, DONE_AT, DEPARTED_AT ->
                evaluateTimestamp(Objects.requireNonNull(stop), field, rawNewValue, approvalThresholdPct);
            case HANDLED_BY -> evaluateHandledBy(Objects.requireNonNull(stop), rawNewValue);
        };
    }

    public static void assertCanDecide(
            CorrectionStatus currentStatus, UUID createdBy, UUID actorUserId, boolean periodLocked) {
        if (periodLocked) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        if (currentStatus != CorrectionStatus.PENDING_APPROVAL) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        if (actorUserId.equals(createdBy)) {
            throw new BusinessRuleViolation(ErrorCode.FORBIDDEN);
        }
    }

    private static Evaluation evaluateOdometer(
            TripSnapshot trip, CorrectionField field, String rawNewValue, int thresholdPct) {
        BigDecimal parsed;
        try {
            parsed = new BigDecimal(rawNewValue.trim()).setScale(1, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            throw invalidValue("Số km không hợp lệ");
        }
        if (parsed.signum() < 0) {
            throw invalidValue("Số km không được âm");
        }
        BigDecimal oldStart = trip.odometerStartKm();
        BigDecimal oldEnd = trip.odometerEndKm();
        BigDecimal newStart = field == CorrectionField.ODOMETER_START ? parsed : oldStart;
        BigDecimal newEnd = field == CorrectionField.ODOMETER_END ? parsed : oldEnd;
        if (newStart != null && newEnd != null && newEnd.compareTo(newStart) < 0) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "newValue", "ODOMETER_BELOW_START", "Km cuối phải lớn hơn hoặc bằng km đầu")));
        }

        BigDecimal oldFieldVal = field == CorrectionField.ODOMETER_START ? oldStart : oldEnd;
        String oldStr = oldFieldVal == null ? null : oldFieldVal.toPlainString();
        String newStr = parsed.toPlainString();
        if (oldFieldVal != null && oldFieldVal.compareTo(parsed) == 0) {
            return outcome(oldStr, newStr, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false);
        }

        BigDecimal oldDriven = (oldStart != null && oldEnd != null) ? oldEnd.subtract(oldStart) : null;
        BigDecimal newDriven = (newStart != null && newEnd != null) ? newEnd.subtract(newStart) : null;
        if (oldDriven == null || oldDriven.signum() <= 0 || newDriven == null) {
            return outcome(oldStr, newStr, HUNDRED.setScale(2, RoundingMode.HALF_UP), true);
        }

        BigDecimal diff = newDriven.subtract(oldDriven).abs();
        boolean over = diff.multiply(HUNDRED).compareTo(oldDriven.multiply(BigDecimal.valueOf(thresholdPct))) > 0;
        BigDecimal pct = diff.multiply(HUNDRED).divide(oldDriven, 2, RoundingMode.HALF_UP);
        if (pct.compareTo(MAX_STORED_PCT) > 0) {
            pct = MAX_STORED_PCT;
        }
        return outcome(oldStr, newStr, pct, over);
    }

    private static Evaluation evaluateTimestamp(
            StopSnapshot stop, CorrectionField field, String rawNewValue, int thresholdPct) {
        Instant parsed;
        try {
            parsed = Instant.parse(rawNewValue.trim());
        } catch (DateTimeParseException ex) {
            throw invalidValue("Mốc thời gian phải là chuẩn ISO-8601");
        }

        Instant newArrived = field == CorrectionField.ARRIVED_AT ? parsed : stop.arrivedAt();
        Instant newWorkStarted = field == CorrectionField.WORK_STARTED_AT ? parsed : stop.workStartedAt();
        Instant newDone = field == CorrectionField.DONE_AT ? parsed : stop.doneAt();
        Instant newDeparted = field == CorrectionField.DEPARTED_AT ? parsed : stop.departedAt();

        if (newArrived != null && newWorkStarted != null && newWorkStarted.isBefore(newArrived)) {
            throw invalidValue("Giờ bắt đầu bốc/dỡ không được trước giờ đến");
        }
        if (newWorkStarted != null && newDone != null && newDone.isBefore(newWorkStarted)) {
            throw invalidValue("Giờ hoàn thành không được trước giờ bắt đầu bốc/dỡ");
        }
        if (newArrived != null && newDeparted != null && newDeparted.isBefore(newArrived)) {
            throw invalidValue("Giờ rời điểm không được trước giờ đến");
        }

        Instant oldFieldVal = switch (field) {
            case ARRIVED_AT -> stop.arrivedAt();
            case WORK_STARTED_AT -> stop.workStartedAt();
            case DONE_AT -> stop.doneAt();
            case DEPARTED_AT -> stop.departedAt();
            default -> null;
        };
        String oldStr = oldFieldVal == null ? null : oldFieldVal.toString();
        String newStr = parsed.toString();

        if (field != CorrectionField.ARRIVED_AT && field != CorrectionField.WORK_STARTED_AT) {
            return outcome(oldStr, newStr, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false);
        }
        if (Objects.equals(oldFieldVal, parsed)) {
            return outcome(oldStr, newStr, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false);
        }

        Long oldWaitSec = (stop.arrivedAt() != null && stop.workStartedAt() != null)
                ? Duration.between(stop.arrivedAt(), stop.workStartedAt()).toSeconds()
                : null;
        Long newWaitSec = (newArrived != null && newWorkStarted != null)
                ? Duration.between(newArrived, newWorkStarted).toSeconds()
                : null;

        if (oldWaitSec == null || oldWaitSec <= 0 || newWaitSec == null) {
            return outcome(oldStr, newStr, HUNDRED.setScale(2, RoundingMode.HALF_UP), true);
        }
        BigDecimal oldDec = BigDecimal.valueOf(oldWaitSec);
        BigDecimal diffDec = BigDecimal.valueOf(Math.abs(newWaitSec - oldWaitSec));
        boolean over = diffDec.multiply(HUNDRED).compareTo(oldDec.multiply(BigDecimal.valueOf(thresholdPct))) > 0;
        BigDecimal pct = diffDec.multiply(HUNDRED).divide(oldDec, 2, RoundingMode.HALF_UP);
        if (pct.compareTo(MAX_STORED_PCT) > 0) {
            pct = MAX_STORED_PCT;
        }
        return outcome(oldStr, newStr, pct, over);
    }

    private static Evaluation evaluateHandledBy(StopSnapshot stop, String rawNewValue) {
        HandledBy parsed = HandledBy.parse(rawNewValue.trim());
        if (parsed == null) {
            throw invalidValue("Người bốc xếp không hợp lệ (DRIVER, WAREHOUSE, HIRED)");
        }
        String oldStr = stop.handledBy() == null ? null : stop.handledBy().name();
        return outcome(oldStr, parsed.name(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false);
    }

    private static Evaluation outcome(
            @Nullable String oldValue, String normalizedNewValue, BigDecimal deviationPct, boolean requiresApproval) {
        return new Evaluation(
                oldValue,
                normalizedNewValue,
                deviationPct,
                requiresApproval,
                requiresApproval ? CorrectionStatus.PENDING_APPROVAL : CorrectionStatus.APPLIED);
    }

    private static BusinessRuleViolation invalidValue(String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation("newValue", "INVALID_VALUE", message)));
    }
}
