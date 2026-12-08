package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.anlogistics.tms.dispatch.domain.StopTaskStatus.CANCELLED;
import static vn.anlogistics.tms.dispatch.domain.StopTaskStatus.DONE;
import static vn.anlogistics.tms.dispatch.domain.StopTaskStatus.DONE_WITH_ISSUES;
import static vn.anlogistics.tms.dispatch.domain.StopTaskStatus.FAILED;
import static vn.anlogistics.tms.dispatch.domain.StopTaskStatus.PENDING;
import static vn.anlogistics.tms.dispatch.domain.StopTaskStatus.TRANSFERRED;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Trạng thái điểm dừng tính từ các việc của điểm (tab 2 § Điểm dừng, Đ-04). */
class StopStatusCalculatorTest {

    private static StopStatus from(StopStatus current, StopTaskStatus... tasks) {
        return StopStatusCalculator.compute(current, List.of(tasks));
    }

    @Test
    void keepsCurrentStatusWhileATaskIsPending() {
        assertThat(from(StopStatus.IN_SERVICE, DONE, PENDING)).isEqualTo(StopStatus.IN_SERVICE);
        assertThat(from(StopStatus.PENDING, PENDING)).isEqualTo(StopStatus.PENDING);
    }

    @Test
    void allDoneIsDone() {
        assertThat(from(StopStatus.IN_SERVICE, DONE, DONE)).isEqualTo(StopStatus.DONE);
    }

    @Test
    void anyIssueOrFailureIsDoneWithIssues() {
        assertThat(from(StopStatus.IN_SERVICE, DONE, DONE_WITH_ISSUES)).isEqualTo(StopStatus.DONE_WITH_ISSUES);
        assertThat(from(StopStatus.IN_SERVICE, DONE, FAILED)).isEqualTo(StopStatus.DONE_WITH_ISSUES);
    }

    @Test
    void allFailedIsFailed() {
        assertThat(from(StopStatus.ARRIVED, FAILED, FAILED)).isEqualTo(StopStatus.FAILED);
    }

    @Test
    void transferredAndCancelledTasksAreIgnored() {
        assertThat(from(StopStatus.IN_SERVICE, DONE, TRANSFERRED)).isEqualTo(StopStatus.DONE);
        assertThat(from(StopStatus.PENDING, PENDING, CANCELLED)).isEqualTo(StopStatus.PENDING);
    }

    @Test
    void stopWithOnlyTransferredOrCancelledTasksFollowsThem() {
        assertThat(from(StopStatus.PENDING, TRANSFERRED, TRANSFERRED)).isEqualTo(StopStatus.TRANSFERRED);
        assertThat(from(StopStatus.PENDING, CANCELLED, CANCELLED)).isEqualTo(StopStatus.CANCELLED);
        assertThat(from(StopStatus.PENDING, CANCELLED, TRANSFERRED)).isEqualTo(StopStatus.CANCELLED);
    }
}
