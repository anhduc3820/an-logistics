package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Quy tắc sửa số liệu sau khi chuyến hoàn thành và duyệt vượt ngưỡng (BR-22, Đ-05, Đ-15, Đ-69). */
public final class CorrectionPolicy {

    private static final BigDecimal MAX_STORED_PCT = new BigDecimal("9999.99");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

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

    /** Số liệu của chuyến và, với trường cấp điểm dừng, của điểm dừng đó tại một thời điểm. */
    public record Snapshot(TripSnapshot trip, @Nullable StopSnapshot stop) {

        private Snapshot with(CorrectionField field, @Nullable String value) {
            return switch (field) {
                case ODOMETER_START ->
                    new Snapshot(
                            new TripSnapshot(trip.status(), trip.periodLocked(), decimal(value), trip.odometerEndKm()),
                            stop);
                case ODOMETER_END ->
                    new Snapshot(
                            new TripSnapshot(
                                    trip.status(), trip.periodLocked(), trip.odometerStartKm(), decimal(value)),
                            stop);
                case ARRIVED_AT, WORK_STARTED_AT ->
                    new Snapshot(trip, withTime(Objects.requireNonNull(stop), field, value));
                case DONE_AT, DEPARTED_AT, HANDLED_BY -> this;
            };
        }

        private static StopSnapshot withTime(StopSnapshot stop, CorrectionField field, @Nullable String value) {
            Instant at = value == null ? null : Instant.parse(value);
            boolean arrived = field == CorrectionField.ARRIVED_AT;
            return new StopSnapshot(
                    stop.stopId(),
                    arrived ? at : stop.arrivedAt(),
                    arrived ? stop.workStartedAt() : at,
                    stop.doneAt(),
                    stop.departedAt(),
                    stop.handledBy());
        }

        private static @Nullable BigDecimal decimal(@Nullable String value) {
            return value == null ? null : new BigDecimal(value);
        }

        /** Km đã chạy hoặc số giây chờ; thiếu một đầu thì {@code null}. */
        private @Nullable BigDecimal measure(Measure measure) {
            if (measure == Measure.DRIVEN_KM) {
                var start = trip.odometerStartKm();
                var end = trip.odometerEndKm();
                return start == null || end == null ? null : end.subtract(start);
            }
            var arrived = stop == null ? null : stop.arrivedAt();
            var started = stop == null ? null : stop.workStartedAt();
            return arrived == null || started == null
                    ? null
                    : BigDecimal.valueOf(Duration.between(arrived, started).toSeconds());
        }
    }

    /** Một lần sửa đã áp; {@code approved} khi có người thứ hai duyệt. */
    public record AppliedCorrection(
            CorrectionField field, @Nullable String oldValue, boolean approved) {}

    /** Đại lượng bị ngưỡng khống chế. Hai trường cùng đổi một đại lượng nên cộng dồn chung (EP-015-V01). */
    private enum Measure {
        DRIVEN_KM,
        WAITING_TIME;

        static @Nullable Measure of(CorrectionField field) {
            return switch (field) {
                case ODOMETER_START, ODOMETER_END -> DRIVEN_KM;
                case ARRIVED_AT, WORK_STARTED_AT -> WAITING_TIME;
                case DONE_AT, DEPARTED_AT, HANDLED_BY -> null;
            };
        }
    }

    /**
     * @param deviationPct chênh so với giá trị ngay trước lần sửa
     * @param baseValue giá trị gốc của đại lượng: số km đã chạy, hoặc số phút chờ; {@code null} khi trường không có
     *     ngưỡng hoặc trước đó chưa đủ số liệu
     * @param totalDeviationPct chênh cộng dồn so với giá trị gốc; ngưỡng xét theo số này
     */
    public record Evaluation(
            @Nullable String oldValue,
            String normalizedNewValue,
            @Nullable BigDecimal deviationPct,
            @Nullable BigDecimal baseValue,
            @Nullable BigDecimal totalDeviationPct,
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

    /**
     * @param appliedNewestFirst các lần sửa đã áp của chuyến (và của điểm dừng), mới trước
     * @param cutoff giờ cắt ngày nghiệp vụ (Đ-48)
     */
    public static Evaluation evaluate(
            Snapshot current,
            List<AppliedCorrection> appliedNewestFirst,
            CorrectionField field,
            String rawNewValue,
            int approvalThresholdPct,
            LocalTime cutoff) {
        var trip = current.trip();
        var stop = current.stop();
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
            case ODOMETER_START, ODOMETER_END ->
                evaluateOdometer(current, appliedNewestFirst, field, rawNewValue, approvalThresholdPct);
            case ARRIVED_AT, WORK_STARTED_AT, DONE_AT, DEPARTED_AT ->
                evaluateTimestamp(current, appliedNewestFirst, field, rawNewValue, approvalThresholdPct, cutoff);
            case HANDLED_BY -> evaluateHandledBy(Objects.requireNonNull(stop), rawNewValue);
        };
    }

    /** Duyệt làm đổi số liệu nên bị chặn khi kỳ đã chốt. */
    public static void assertCanApprove(
            CorrectionStatus currentStatus, UUID createdBy, UUID actorUserId, boolean periodLocked) {
        if (periodLocked) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        assertCanReject(currentStatus, createdBy, actorUserId);
    }

    /** Từ chối không đổi số liệu nào nên kỳ đã chốt vẫn làm được; nếu không, lần sửa treo mãi (Đ-71). */
    public static void assertCanReject(CorrectionStatus currentStatus, UUID createdBy, UUID actorUserId) {
        if (currentStatus != CorrectionStatus.PENDING_APPROVAL) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        if (actorUserId.equals(createdBy)) {
            throw new BusinessRuleViolation(ErrorCode.FORBIDDEN);
        }
    }

    private static Evaluation evaluateOdometer(
            Snapshot current,
            List<AppliedCorrection> applied,
            CorrectionField field,
            String rawNewValue,
            int thresholdPct) {
        var trip = current.trip();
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
        boolean unchanged = oldFieldVal != null && oldFieldVal.compareTo(parsed) == 0;
        return measured(
                current,
                applied,
                Measure.DRIVEN_KM,
                field,
                oldStr,
                parsed.toPlainString(),
                unchanged,
                thresholdPct,
                false);
    }

    private static Evaluation evaluateTimestamp(
            Snapshot current,
            List<AppliedCorrection> applied,
            CorrectionField field,
            String rawNewValue,
            int thresholdPct,
            LocalTime cutoff) {
        var stop = Objects.requireNonNull(current.stop());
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

        boolean unchanged = Objects.equals(oldFieldVal, parsed);
        // giờ rời điểm không quyết định đơn thuộc kỳ nào
        boolean businessDateMoves = field != CorrectionField.DEPARTED_AT
                && field != CorrectionField.WORK_STARTED_AT
                && (oldFieldVal == null
                        || !BusinessTime.businessDate(oldFieldVal, cutoff)
                                .equals(BusinessTime.businessDate(parsed, cutoff)));
        if (Measure.of(field) == null) {
            return outcome(oldStr, newStr, ZERO, null, null, businessDateMoves);
        }
        return measured(
                current,
                applied,
                Measure.WAITING_TIME,
                field,
                oldStr,
                newStr,
                unchanged,
                thresholdPct,
                businessDateMoves);
    }

    /** Ngưỡng xét theo mức thay đổi cộng dồn, để nhiều lần sửa nhỏ không tránh được người duyệt (Đ-69). */
    private static Evaluation measured(
            Snapshot current,
            List<AppliedCorrection> applied,
            Measure measure,
            CorrectionField field,
            @Nullable String oldStr,
            String newStr,
            boolean unchanged,
            int thresholdPct,
            boolean approvalAnyway) {
        BigDecimal before = current.measure(measure);
        BigDecimal base = base(current, applied, measure).measure(measure);
        BigDecimal after = current.with(field, newStr).measure(measure);
        if (unchanged) {
            return outcome(oldStr, newStr, ZERO, display(measure, base), deviation(base, before), false);
        }
        return outcome(
                oldStr,
                newStr,
                deviation(before, after),
                display(measure, base),
                deviation(base, after),
                approvalAnyway || exceeds(base, after, thresholdPct));
    }

    /** Lùi các lần sửa chưa ai duyệt, tới lần được duyệt gần nhất hoặc tới số liệu gốc. */
    private static Snapshot base(Snapshot current, List<AppliedCorrection> newestFirst, Measure measure) {
        var base = current;
        for (var correction : newestFirst) {
            if (Measure.of(correction.field()) != measure) {
                continue;
            }
            if (correction.approved()) {
                break;
            }
            base = base.with(correction.field(), correction.oldValue());
        }
        return base;
    }

    private static boolean exceeds(@Nullable BigDecimal base, @Nullable BigDecimal value, int thresholdPct) {
        if (base == null || value == null) {
            return true;
        }
        var diff = value.subtract(base).abs();
        if (diff.signum() == 0) {
            return false;
        }
        return base.signum() <= 0
                || diff.multiply(HUNDRED).compareTo(base.multiply(BigDecimal.valueOf(thresholdPct))) > 0;
    }

    private static BigDecimal deviation(@Nullable BigDecimal from, @Nullable BigDecimal to) {
        if (from != null && to != null && from.compareTo(to) == 0) {
            return ZERO;
        }
        if (from == null || from.signum() <= 0 || to == null) {
            return HUNDRED.setScale(2, RoundingMode.HALF_UP);
        }
        return to.subtract(from)
                .abs()
                .multiply(HUNDRED)
                .divide(from, 2, RoundingMode.HALF_UP)
                .min(MAX_STORED_PCT);
    }

    private static @Nullable BigDecimal display(Measure measure, @Nullable BigDecimal value) {
        return value == null || measure == Measure.DRIVEN_KM
                ? value
                : value.divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP);
    }

    private static Evaluation evaluateHandledBy(StopSnapshot stop, String rawNewValue) {
        HandledBy parsed = HandledBy.parse(rawNewValue.trim());
        if (parsed == null) {
            throw invalidValue("Người bốc xếp không hợp lệ (DRIVER, WAREHOUSE, HIRED)");
        }
        String oldStr = stop.handledBy() == null ? null : stop.handledBy().name();
        return outcome(oldStr, parsed.name(), ZERO, null, null, false);
    }

    private static Evaluation outcome(
            @Nullable String oldValue,
            String normalizedNewValue,
            BigDecimal deviationPct,
            @Nullable BigDecimal baseValue,
            @Nullable BigDecimal totalDeviationPct,
            boolean requiresApproval) {
        return new Evaluation(
                oldValue,
                normalizedNewValue,
                deviationPct,
                baseValue,
                totalDeviationPct,
                requiresApproval,
                requiresApproval ? CorrectionStatus.PENDING_APPROVAL : CorrectionStatus.APPLIED);
    }

    private static BusinessRuleViolation invalidValue(String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation("newValue", "INVALID_VALUE", message)));
    }
}
