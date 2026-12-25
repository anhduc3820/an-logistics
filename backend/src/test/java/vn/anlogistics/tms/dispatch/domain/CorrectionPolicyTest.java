package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class CorrectionPolicyTest {

    private static final LocalTime CUTOFF = LocalTime.of(4, 0);

    private static CorrectionPolicy.Evaluation evaluate(
            CorrectionPolicy.TripSnapshot trip,
            CorrectionPolicy.StopSnapshot stop,
            CorrectionField field,
            String newValue,
            int thresholdPct,
            CorrectionPolicy.AppliedCorrection... appliedNewestFirst) {
        return CorrectionPolicy.evaluate(
                new CorrectionPolicy.Snapshot(trip, stop),
                List.of(appliedNewestFirst),
                field,
                newValue,
                thresholdPct,
                CUTOFF);
    }

    private static CorrectionPolicy.TripSnapshot odometer(String start, String end) {
        return new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, false, new BigDecimal(start), new BigDecimal(end));
    }

    private static CorrectionPolicy.StopSnapshot stop(String arrivedAt, String workStartedAt, String doneAt) {
        return new CorrectionPolicy.StopSnapshot(
                UUID.randomUUID(),
                arrivedAt == null ? null : Instant.parse(arrivedAt),
                workStartedAt == null ? null : Instant.parse(workStartedAt),
                doneAt == null ? null : Instant.parse(doneAt),
                null,
                HandledBy.WAREHOUSE);
    }

    private static CorrectionPolicy.AppliedCorrection applied(CorrectionField field, String oldValue) {
        return new CorrectionPolicy.AppliedCorrection(field, oldValue, false);
    }

    private static CorrectionPolicy.AppliedCorrection approved(CorrectionField field, String oldValue) {
        return new CorrectionPolicy.AppliedCorrection(field, oldValue, true);
    }

    /** TC-409-U1: gốc 100 km; lần đầu +9 km đã áp, lần hai +9 km nữa là 18% so với gốc. */
    @Test
    void BR22_secondSmallEditNeedsApprovalBecauseChangesAddUp() {
        var eval = evaluate(
                odometer("100.0", "209.0"),
                null,
                CorrectionField.ODOMETER_END,
                "218.0",
                10,
                applied(CorrectionField.ODOMETER_END, "200.0"));

        assertThat(eval.requiresApproval()).isTrue();
        assertThat(eval.deviationPct()).isEqualByComparingTo("8.26");
        assertThat(eval.baseValue()).isEqualByComparingTo("100");
        assertThat(eval.totalDeviationPct()).isEqualByComparingTo("18.00");
    }

    /** TC-409-U1: km đầu và km cuối cùng đổi một quãng đường, giờ đến và giờ bốc cùng đổi một thời gian chờ. */
    @Test
    void BR22_editsOnBothEndsOfOneMeasureAddUp() {
        assertThat(evaluate(
                                odometer("91.0", "200.0"),
                                null,
                                CorrectionField.ODOMETER_END,
                                "209.0",
                                10,
                                applied(CorrectionField.ODOMETER_START, "100.0"))
                        .requiresApproval())
                .isTrue();

        // gốc chờ 100 phút: giờ đến sớm hơn 9 phút đã áp, nay giờ bốc muộn hơn 9 phút
        var waiting = evaluate(
                odometer("100.0", "200.0"),
                stop("2026-11-10T07:51:00Z", "2026-11-10T09:40:00Z", "2026-11-10T11:00:00Z"),
                CorrectionField.WORK_STARTED_AT,
                "2026-11-10T09:49:00Z",
                10,
                applied(CorrectionField.ARRIVED_AT, "2026-11-10T08:00:00Z"));
        assertThat(waiting.requiresApproval()).isTrue();
        assertThat(waiting.baseValue()).isEqualByComparingTo("100");
        assertThat(waiting.totalDeviationPct()).isEqualByComparingTo("18.00");
    }

    @Test
    void BR22_approvalStartsANewBase() {
        var eval = evaluate(
                odometer("100.0", "250.0"),
                null,
                CorrectionField.ODOMETER_END,
                "260.0",
                10,
                approved(CorrectionField.ODOMETER_END, "209.0"),
                applied(CorrectionField.ODOMETER_END, "200.0"));

        assertThat(eval.requiresApproval()).isFalse();
        assertThat(eval.baseValue()).isEqualByComparingTo("150");
    }

    @Test
    void BR22_changeBackToBaseNeedsNoApproval() {
        var eval = evaluate(
                odometer("100.0", "110.0"),
                null,
                CorrectionField.ODOMETER_END,
                "109.0",
                10,
                applied(CorrectionField.ODOMETER_END, "109.0"));

        assertThat(eval.requiresApproval()).isFalse();
        assertThat(eval.totalDeviationPct()).isEqualByComparingTo("0");
    }

    @Test
    void BR22_correctionsOfOtherMeasuresDoNotCount() {
        var eval = evaluate(
                odometer("100.0", "200.0"),
                stop("2026-11-10T08:00:00Z", "2026-11-10T09:40:00Z", "2026-11-10T11:00:00Z"),
                CorrectionField.WORK_STARTED_AT,
                "2026-11-10T09:45:00Z",
                10,
                applied(CorrectionField.DONE_AT, "2026-11-10T10:00:00Z"));

        assertThat(eval.requiresApproval()).isFalse();
        assertThat(eval.totalDeviationPct()).isEqualByComparingTo("5.00");
    }

    /** TC-410-U1: 04:00 giờ Việt Nam là 21:00Z hôm trước. */
    @Test
    void BR22_doneTimeOnSameBusinessDateAppliesAtOnce() {
        var stop = stop("2026-12-01T01:00:00Z", "2026-12-01T01:30:00Z", "2026-12-01T03:00:00Z");
        assertThat(evaluate(odometer("1", "2"), stop, CorrectionField.DONE_AT, "2026-12-01T20:59:00Z", 10)
                        .requiresApproval())
                .isFalse(); // 03:59 ngày 02/12 vẫn thuộc ngày 01/12
    }

    @Test
    void BR22_doneTimeOnAnotherBusinessDateNeedsApproval() {
        var stop = stop(null, null, "2026-12-01T03:00:00Z");
        assertThat(evaluate(odometer("1", "2"), stop, CorrectionField.DONE_AT, "2026-12-01T21:00:00Z", 10)
                        .requiresApproval())
                .isTrue(); // 04:00 ngày 02/12
        assertThat(evaluate(odometer("1", "2"), stop, CorrectionField.DONE_AT, "2026-11-30T03:00:00Z", 10)
                        .requiresApproval())
                .isTrue(); // sang kỳ tháng 11
        assertThat(evaluate(
                                odometer("1", "2"),
                                stop(null, null, null),
                                CorrectionField.DONE_AT,
                                "2026-12-01T03:00:00Z",
                                10)
                        .requiresApproval())
                .isTrue(); // chưa có giờ cũ để so
    }

    @Test
    void BR22_arrivalOnAnotherBusinessDateNeedsApprovalEvenUnderThreshold() {
        var stop = stop("2026-12-01T21:05:00Z", "2026-12-02T03:00:00Z", "2026-12-02T04:00:00Z");
        var eval = evaluate(odometer("1", "2"), stop, CorrectionField.ARRIVED_AT, "2026-12-01T20:55:00Z", 10);
        assertThat(eval.totalDeviationPct()).isLessThan(BigDecimal.TEN);
        assertThat(eval.requiresApproval()).isTrue();
    }

    @Test
    void BR22_requiresReason() {
        assertThatThrownBy(() -> CorrectionPolicy.assertReasonProvided(null, false, false, null))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.REASON_REQUIRED);

        assertThatThrownBy(() -> CorrectionPolicy.assertReasonProvided("OTHER", true, true, "   "))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.REASON_REQUIRED);
    }

    @Test
    void BR22_overThresholdNeedsApproval() {
        // Cũ: 100 -> 200 (100 km). Mới: 100 -> 225 (125 km, lệch 25% > ngưỡng 10%) -> PENDING_APPROVAL
        var trip = new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, false, new BigDecimal("100.0"), new BigDecimal("200.0"));

        var eval = evaluate(trip, null, CorrectionField.ODOMETER_END, "225.0", 10);

        assertThat(eval.requiresApproval()).isTrue();
        assertThat(eval.initialStatus()).isEqualTo(CorrectionStatus.PENDING_APPROVAL);
        assertThat(eval.deviationPct()).isEqualByComparingTo("25.00");
        assertThat(eval.oldValue()).isEqualTo("200.0");
        assertThat(eval.normalizedNewValue()).isEqualTo("225.0");

        // Thời gian chờ cũ = 0 phút (08:00 -> 08:00), đổi sang 08:15 -> giá trị cũ bằng 0 thì mọi thay đổi cần duyệt
        var stopZeroWait = new CorrectionPolicy.StopSnapshot(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T08:00:00Z"),
                Instant.parse("2026-11-10T08:00:00Z"),
                Instant.parse("2026-11-10T09:00:00Z"),
                Instant.parse("2026-11-10T09:05:00Z"),
                HandledBy.WAREHOUSE);
        var waitEval = evaluate(trip, stopZeroWait, CorrectionField.WORK_STARTED_AT, "2026-11-10T08:15:00Z", 10);
        assertThat(waitEval.requiresApproval()).isTrue();
        assertThat(waitEval.initialStatus()).isEqualTo(CorrectionStatus.PENDING_APPROVAL);
    }

    @Test
    void BR22_underThresholdAppliesImmediately() {
        // Cũ: 100 -> 200 (100 km). Mới: 100 -> 208 (108 km, lệch 8% <= ngưỡng 10%) -> APPLIED
        var trip = new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, false, new BigDecimal("100.0"), new BigDecimal("200.0"));

        var eval = evaluate(trip, null, CorrectionField.ODOMETER_END, "208.0", 10);

        assertThat(eval.requiresApproval()).isFalse();
        assertThat(eval.initialStatus()).isEqualTo(CorrectionStatus.APPLIED);
        assertThat(eval.deviationPct()).isEqualByComparingTo("8.00");

        // Thời gian chờ cũ 30 phút (08:00 -> 08:30), đổi thành 33 phút (08:00 -> 08:33, đúng 10%) -> APPLIED
        var stop = new CorrectionPolicy.StopSnapshot(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T08:00:00Z"),
                Instant.parse("2026-11-10T08:30:00Z"),
                Instant.parse("2026-11-10T09:00:00Z"),
                Instant.parse("2026-11-10T09:05:00Z"),
                HandledBy.WAREHOUSE);
        var waitEval = evaluate(trip, stop, CorrectionField.WORK_STARTED_AT, "2026-11-10T08:33:00Z", 10);
        assertThat(waitEval.requiresApproval()).isFalse();
        assertThat(waitEval.initialStatus()).isEqualTo(CorrectionStatus.APPLIED);
    }

    @Test
    void BR22_selfApprovalForbidden() {
        UUID user = UUID.randomUUID();
        assertThatThrownBy(
                        () -> CorrectionPolicy.assertCanApprove(CorrectionStatus.PENDING_APPROVAL, user, user, false))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Người khác duyệt thì hợp lệ
        CorrectionPolicy.assertCanApprove(CorrectionStatus.PENDING_APPROVAL, user, UUID.randomUUID(), false);
    }

    @Test
    void BR22_blockedWhenPeriodClosed() {
        var lockedTrip = new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, true, new BigDecimal("100.0"), new BigDecimal("200.0"));

        assertThatThrownBy(() -> evaluate(lockedTrip, null, CorrectionField.ODOMETER_END, "205.0", 10))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.PERIOD_CLOSED);

        assertThatThrownBy(() -> CorrectionPolicy.assertCanApprove(
                        CorrectionStatus.PENDING_APPROVAL, UUID.randomUUID(), UUID.randomUUID(), true))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.PERIOD_CLOSED);
    }

    /** TC-403-U1: kỳ đã chốt vẫn từ chối được, nhưng vẫn phải là người khác và lần sửa còn chờ duyệt (Đ-71). */
    @Test
    void BR22_rejectionIsAllowedInAClosedPeriodButNotByTheRequester() {
        UUID requester = UUID.randomUUID();
        CorrectionPolicy.assertCanReject(CorrectionStatus.PENDING_APPROVAL, requester, UUID.randomUUID());

        assertThatThrownBy(
                        () -> CorrectionPolicy.assertCanReject(CorrectionStatus.PENDING_APPROVAL, requester, requester))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(
                        () -> CorrectionPolicy.assertCanReject(CorrectionStatus.APPLIED, requester, UUID.randomUUID()))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void BR22_stopHandledByDoneDepartedAndValidationChecks() {
        var trip = new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, false, new BigDecimal("100.0"), new BigDecimal("200.0"));
        var stop = new CorrectionPolicy.StopSnapshot(
                UUID.randomUUID(),
                Instant.parse("2026-11-10T08:00:00Z"),
                Instant.parse("2026-11-10T08:30:00Z"),
                Instant.parse("2026-11-10T09:00:00Z"),
                Instant.parse("2026-11-10T09:10:00Z"),
                HandledBy.WAREHOUSE);

        var handled = evaluate(trip, stop, CorrectionField.HANDLED_BY, "DRIVER", 10);
        assertThat(handled.requiresApproval()).isFalse();
        assertThat(handled.normalizedNewValue()).isEqualTo("DRIVER");

        var done = evaluate(trip, stop, CorrectionField.DONE_AT, "2026-11-10T09:05:00Z", 10);
        assertThat(done.requiresApproval()).isFalse();

        // Chuyến chưa hoàn thành -> 409 INVALID_STATE_TRANSITION
        var inProgress =
                new CorrectionPolicy.TripSnapshot(TripStatus.IN_PROGRESS, false, new BigDecimal("100.0"), null);
        assertThatThrownBy(() -> evaluate(inProgress, null, CorrectionField.ODOMETER_START, "90", 10))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);

        // Km cuối < km đầu -> 422 VALIDATION_FAILED
        assertThatThrownBy(() -> evaluate(trip, null, CorrectionField.ODOMETER_END, "80", 10))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);

        // Quyết định lại bản đã xử lý -> 409 INVALID_STATE_TRANSITION
        assertThatThrownBy(() -> CorrectionPolicy.assertCanApprove(
                        CorrectionStatus.APPLIED, UUID.randomUUID(), UUID.randomUUID(), false))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }
}
