package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Khi nào việc giao được rút khỏi chuyến vì không lấy được hàng (Đ-63, DEC-08). */
class FailedPickupPolicyTest {

    private static final List<StopTaskStatus> NONE = List.of();

    @Test
    void DEC08_onlyPickupFailed() {
        assertThat(FailedPickupPolicy.nothingToDeliver(List.of(StopTaskStatus.FAILED), NONE))
                .isTrue();
    }

    @Test
    void DEC08_secondPickupStillOpenOnTheTripKeepsTheDeliveries() {
        assertThat(FailedPickupPolicy.nothingToDeliver(List.of(StopTaskStatus.FAILED, StopTaskStatus.PENDING), NONE))
                .isFalse();
    }

    @Test
    void DEC08_secondPickupSucceededKeepsTheDeliveries() {
        assertThat(FailedPickupPolicy.nothingToDeliver(
                        List.of(StopTaskStatus.FAILED, StopTaskStatus.DONE_WITH_ISSUES), NONE))
                .isFalse();
    }

    @Test
    void DEC08_bothPickupsFailed() {
        assertThat(FailedPickupPolicy.nothingToDeliver(List.of(StopTaskStatus.FAILED, StopTaskStatus.FAILED), NONE))
                .isTrue();
    }

    @Test
    void DEC08_anotherPickupSucceededOnAnEarlierTrip() {
        assertThat(FailedPickupPolicy.nothingToDeliver(List.of(StopTaskStatus.FAILED), List.of(StopTaskStatus.DONE)))
                .isFalse();
        assertThat(FailedPickupPolicy.nothingToDeliver(List.of(StopTaskStatus.FAILED), List.of(StopTaskStatus.FAILED)))
                .isTrue();
    }

    @Test
    void DEC08_noFailedPickupOnThisTrip() {
        assertThat(FailedPickupPolicy.nothingToDeliver(NONE, List.of(StopTaskStatus.FAILED)))
                .isFalse();
        assertThat(FailedPickupPolicy.nothingToDeliver(List.of(StopTaskStatus.CANCELLED), NONE))
                .isFalse();
    }
}
