package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class CorrectionPolicyTest {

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

        var eval = CorrectionPolicy.evaluate(trip, null, CorrectionField.ODOMETER_END, "225.0", 10);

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
        var waitEval = CorrectionPolicy.evaluate(
                trip, stopZeroWait, CorrectionField.WORK_STARTED_AT, "2026-11-10T08:15:00Z", 10);
        assertThat(waitEval.requiresApproval()).isTrue();
        assertThat(waitEval.initialStatus()).isEqualTo(CorrectionStatus.PENDING_APPROVAL);
    }

    @Test
    void BR22_underThresholdAppliesImmediately() {
        // Cũ: 100 -> 200 (100 km). Mới: 100 -> 208 (108 km, lệch 8% <= ngưỡng 10%) -> APPLIED
        var trip = new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, false, new BigDecimal("100.0"), new BigDecimal("200.0"));

        var eval = CorrectionPolicy.evaluate(trip, null, CorrectionField.ODOMETER_END, "208.0", 10);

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
        var waitEval =
                CorrectionPolicy.evaluate(trip, stop, CorrectionField.WORK_STARTED_AT, "2026-11-10T08:33:00Z", 10);
        assertThat(waitEval.requiresApproval()).isFalse();
        assertThat(waitEval.initialStatus()).isEqualTo(CorrectionStatus.APPLIED);
    }

    @Test
    void BR22_selfApprovalForbidden() {
        UUID user = UUID.randomUUID();
        assertThatThrownBy(() -> CorrectionPolicy.assertCanDecide(CorrectionStatus.PENDING_APPROVAL, user, user, false))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Người khác duyệt thì hợp lệ
        CorrectionPolicy.assertCanDecide(CorrectionStatus.PENDING_APPROVAL, user, UUID.randomUUID(), false);
    }

    @Test
    void BR22_blockedWhenPeriodClosed() {
        var lockedTrip = new CorrectionPolicy.TripSnapshot(
                TripStatus.COMPLETED, true, new BigDecimal("100.0"), new BigDecimal("200.0"));

        assertThatThrownBy(() -> CorrectionPolicy.evaluate(lockedTrip, null, CorrectionField.ODOMETER_END, "205.0", 10))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.PERIOD_CLOSED);

        assertThatThrownBy(() -> CorrectionPolicy.assertCanDecide(
                        CorrectionStatus.PENDING_APPROVAL, UUID.randomUUID(), UUID.randomUUID(), true))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.PERIOD_CLOSED);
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

        var handled = CorrectionPolicy.evaluate(trip, stop, CorrectionField.HANDLED_BY, "DRIVER", 10);
        assertThat(handled.requiresApproval()).isFalse();
        assertThat(handled.normalizedNewValue()).isEqualTo("DRIVER");

        var done = CorrectionPolicy.evaluate(trip, stop, CorrectionField.DONE_AT, "2026-11-10T09:05:00Z", 10);
        assertThat(done.requiresApproval()).isFalse();

        // Chuyến chưa hoàn thành -> 409 INVALID_STATE_TRANSITION
        var inProgress =
                new CorrectionPolicy.TripSnapshot(TripStatus.IN_PROGRESS, false, new BigDecimal("100.0"), null);
        assertThatThrownBy(() -> CorrectionPolicy.evaluate(inProgress, null, CorrectionField.ODOMETER_START, "90", 10))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);

        // Km cuối < km đầu -> 422 VALIDATION_FAILED
        assertThatThrownBy(() -> CorrectionPolicy.evaluate(trip, null, CorrectionField.ODOMETER_END, "80", 10))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);

        // Quyết định lại bản đã xử lý -> 409 INVALID_STATE_TRANSITION
        assertThatThrownBy(() -> CorrectionPolicy.assertCanDecide(
                        CorrectionStatus.APPLIED, UUID.randomUUID(), UUID.randomUUID(), false))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }
}
