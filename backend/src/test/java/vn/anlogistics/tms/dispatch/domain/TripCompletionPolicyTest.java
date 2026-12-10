package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TripCompletionPolicyTest {

    @Test
    void BR14_completesWhenEveryStopIsFinished() {
        var stops = List.of(StopStatus.DONE, StopStatus.FAILED, StopStatus.SKIPPED, StopStatus.TRANSFERRED);

        assertThat(StopMilestonePolicy.canComplete(TripStatus.IN_PROGRESS, true, stops))
                .isTrue();
        assertThat(StopMilestonePolicy.canComplete(TripStatus.TRANSFERRED, true, stops))
                .isTrue();
    }

    @Test
    void BR14_refusesUnfinishedStopOrWrongTripState() {
        assertThat(StopMilestonePolicy.canComplete(TripStatus.IN_PROGRESS, true, List.of(StopStatus.IN_SERVICE)))
                .isFalse();
        assertThat(StopMilestonePolicy.canComplete(TripStatus.ACCEPTED, true, List.of()))
                .isFalse();
        assertThat(StopMilestonePolicy.canComplete(TripStatus.IN_PROGRESS, false, List.of()))
                .isFalse();
    }
}
