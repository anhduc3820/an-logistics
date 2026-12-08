package vn.anlogistics.tms.dispatch.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Gộp và sắp điểm của các đơn thành điểm dừng (Đ-37): mọi điểm lấy theo thứ tự đầu vào, rồi mọi điểm giao; các điểm
 * cùng loại có cùng địa điểm trong danh mục gộp thành một điểm dừng, địa chỉ nhập tay không gộp. Hàm thuần.
 */
public final class StopPlanner {

    private StopPlanner() {}

    public record Candidate(
            UUID orderId,
            UUID orderPointId,
            boolean pickup,
            @Nullable UUID locationId) {}

    public record PlannedStop(List<Candidate> tasks) {}

    /** @param points điểm của các đơn theo thứ tự đơn được chọn */
    public static List<PlannedStop> plan(List<Candidate> points) {
        var stops = new ArrayList<PlannedStop>();
        stops.addAll(group(points.stream().filter(Candidate::pickup).toList()));
        stops.addAll(group(points.stream().filter(p -> !p.pickup()).toList()));
        return stops;
    }

    private static List<PlannedStop> group(List<Candidate> points) {
        var byKey = new LinkedHashMap<UUID, List<Candidate>>();
        for (var point : points) {
            UUID key = point.locationId() != null ? point.locationId() : point.orderPointId();
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(point);
        }
        return byKey.values().stream().map(PlannedStop::new).toList();
    }
}
