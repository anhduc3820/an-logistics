package vn.anlogistics.tms.dispatch.domain;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * BR-26: việc nào của chuyến cũ sang chuyến mới. Chỉ việc {@code PENDING} chuyển; việc đã kết thúc, đã huỷ hoặc đã
 * chuyển giữ nguyên ở chuyến cũ. Điểm mới giữ thứ tự thực tế của chuyến cũ. Hàm thuần.
 */
public final class TripTransferPlanner {

    private TripTransferPlanner() {}

    /** @param sortKey thứ tự thực tế của điểm trên chuyến cũ ({@code coalesce(actual_seq, seq)}) */
    public record StopItem(UUID stopId, int sortKey, int seq) {}

    public record TaskItem(UUID taskId, UUID stopId, StopTaskStatus status) {}

    /**
     * @param stopIds các điểm cũ có việc chuyển, theo thứ tự tạo điểm mới (thứ tự mới 1..n)
     * @param taskIds các việc cũ chuyển
     */
    public record Plan(List<UUID> stopIds, List<UUID> taskIds) {}

    public static Plan plan(List<StopItem> stops, List<TaskItem> tasks) {
        var pending =
                tasks.stream().filter(t -> t.status() == StopTaskStatus.PENDING).toList();
        if (pending.isEmpty()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("tripId", "NOTHING_TO_TRANSFER", "Chuyến không còn việc chưa làm")));
        }
        var withWork = pending.stream().map(TaskItem::stopId).distinct().toList();
        var orderedStops = stops.stream()
                .filter(s -> withWork.contains(s.stopId()))
                .sorted(Comparator.comparingInt(StopItem::sortKey).thenComparingInt(StopItem::seq))
                .map(StopItem::stopId)
                .toList();
        return new Plan(orderedStops, pending.stream().map(TaskItem::taskId).toList());
    }
}
