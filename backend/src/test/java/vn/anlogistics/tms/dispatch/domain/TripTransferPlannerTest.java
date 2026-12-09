package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.dispatch.domain.TripTransferPlanner.StopItem;
import vn.anlogistics.tms.dispatch.domain.TripTransferPlanner.TaskItem;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** BR-26: xe hỏng giữa đường, chỉ việc chưa làm sang chuyến mới (tab 2, Đ-04). */
class TripTransferPlannerTest {

    private final UUID s1 = UUID.randomUUID();
    private final UUID s2 = UUID.randomUUID();
    private final UUID s3 = UUID.randomUUID();

    @Test
    void BR26_transfersUnfinishedTasksToNewDraftTrip() {
        var stops = List.of(new StopItem(s1, 1, 1), new StopItem(s2, 2, 2), new StopItem(s3, 3, 3));
        var done = new TaskItem(UUID.randomUUID(), s1, StopTaskStatus.DONE);
        var pending2 = new TaskItem(UUID.randomUUID(), s2, StopTaskStatus.PENDING);
        var pending3 = new TaskItem(UUID.randomUUID(), s3, StopTaskStatus.PENDING);
        var cancelled = new TaskItem(UUID.randomUUID(), s3, StopTaskStatus.CANCELLED);

        var plan = TripTransferPlanner.plan(stops, List.of(done, pending2, pending3, cancelled));

        assertThat(plan.taskIds()).containsExactly(pending2.taskId(), pending3.taskId());
        assertThat(plan.stopIds()).containsExactly(s2, s3); // điểm đã xong ở lại chuyến cũ
    }

    @Test
    void newStopsFollowActualOrderOfTheOldTrip() {
        var stops = List.of(new StopItem(s1, 2, 1), new StopItem(s2, 1, 2)); // tài xế đổi thứ tự: s2 trước s1
        var tasks = List.of(
                new TaskItem(UUID.randomUUID(), s1, StopTaskStatus.PENDING),
                new TaskItem(UUID.randomUUID(), s2, StopTaskStatus.PENDING));

        assertThat(TripTransferPlanner.plan(stops, tasks).stopIds()).containsExactly(s2, s1);
    }

    @Test
    void BR26_cannotTransferWhenNothingIsLeftToDo() {
        var stops = List.of(new StopItem(s1, 1, 1));
        var tasks = List.of(new TaskItem(UUID.randomUUID(), s1, StopTaskStatus.DONE));

        assertThatThrownBy(() -> TripTransferPlanner.plan(stops, tasks))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
