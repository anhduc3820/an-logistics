package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Đ-64: chỉ hỏi cảnh báo BR-09 chưa ai xác nhận. */
class AssignmentCheckTest {

    private static final FieldViolation LEAVE = new FieldViolation("driverId", "DRIVER_ON_LEAVE", "");
    private static final FieldViolation OVERLAP = new FieldViolation("vehicleId", "SCHEDULE_OVERLAP", "");

    @Test
    void BR09_newWarningIsAskedTogetherWithTheKnownOnes() {
        assertThatThrownBy(() -> AssignmentCheck.acknowledge(
                        List.of(OVERLAP, LEAVE), Set.of("SCHEDULE_OVERLAP"), List.of("SCHEDULE_OVERLAP")))
                .isInstanceOfSatisfying(BusinessRuleViolation.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.WARNINGS_NOT_ACKNOWLEDGED);
                    assertThat(e.details()).containsExactly(OVERLAP, LEAVE);
                });
    }

    @Test
    void BR09_acknowledgedNewWarningIsStoredWithAllPresentCodes() {
        assertThat(AssignmentCheck.acknowledge(
                        List.of(OVERLAP, LEAVE), Set.of("SCHEDULE_OVERLAP"), List.of("DRIVER_ON_LEAVE")))
                .containsExactly("SCHEDULE_OVERLAP", "DRIVER_ON_LEAVE");
    }

    @Test
    void BR09_knownWarningOrNoneNeedsNoQuestion() {
        assertThat(AssignmentCheck.acknowledge(List.of(LEAVE), Set.of("DRIVER_ON_LEAVE"), List.of()))
                .isEmpty();
        assertThat(AssignmentCheck.acknowledge(List.of(), Set.of(), List.of())).isEmpty();
    }
}
