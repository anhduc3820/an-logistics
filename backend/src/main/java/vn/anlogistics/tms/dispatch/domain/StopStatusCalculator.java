package vn.anlogistics.tms.dispatch.domain;

import java.util.List;

/** Trạng thái điểm dừng tính từ các việc của điểm (tab 2, Đ-04). Hàm thuần. */
public final class StopStatusCalculator {

    private StopStatusCalculator() {}

    /**
     * Việc {@code TRANSFERRED} và {@code CANCELLED} không tính. Còn việc {@code PENDING} thì giữ trạng thái hiện tại
     * (do mốc giờ của tài xế quyết định). Không còn việc nào để tính: {@code TRANSFERRED} nếu mọi việc đã chuyển xe,
     * ngược lại {@code CANCELLED}.
     */
    public static StopStatus compute(StopStatus current, List<StopTaskStatus> tasks) {
        var live = tasks.stream()
                .filter(t -> t != StopTaskStatus.TRANSFERRED && t != StopTaskStatus.CANCELLED)
                .toList();
        if (live.isEmpty()) {
            return tasks.stream().allMatch(t -> t == StopTaskStatus.TRANSFERRED)
                    ? StopStatus.TRANSFERRED
                    : StopStatus.CANCELLED;
        }
        if (live.contains(StopTaskStatus.PENDING)) {
            return current;
        }
        if (live.stream().allMatch(t -> t == StopTaskStatus.DONE)) {
            return StopStatus.DONE;
        }
        if (live.stream().allMatch(t -> t == StopTaskStatus.FAILED)) {
            return StopStatus.FAILED;
        }
        return StopStatus.DONE_WITH_ISSUES;
    }
}
