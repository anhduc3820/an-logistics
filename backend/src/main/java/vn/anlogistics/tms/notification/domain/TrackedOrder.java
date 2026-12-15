package vn.anlogistics.tms.notification.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Bản chiếu một đơn cho trang theo dõi {@code /t/{code}}, dựng từ sự kiện (TRK-04, Đ-47, ADR-22). Chỉ giữ dữ liệu được
 * phép hiện công khai: không có điểm hay hàng của đơn khác, tài xế, chữ ký.
 *
 * @param status trạng thái đơn (chép từ {@code OrderStatusChanged})
 * @param nextStopIsOwn điểm kế tiếp của chuyến thuộc đơn này và chuyến đang chạy: điều kiện duy nhất để hiện vị trí xe
 * @param finishedAt lúc đơn kết thúc; {@code null} khi chưa kết thúc. Gốc tính hạn đường dẫn (Đ-47).
 * @param planAt lúc của {@code TripStopPlanChanged} đã áp gần nhất; sự kiện cũ hơn đến muộn bị bỏ qua
 */
public record TrackedOrder(
        UUID orderId,
        UUID companyId,
        UUID customerId,
        String orderCode,
        String orderType,
        String status,
        List<Point> points,
        @Nullable UUID tripId,
        @Nullable UUID vehicleId,
        boolean nextStopIsOwn,
        @Nullable Instant finishedAt,
        @Nullable Instant planAt) {

    private static final Set<String> TERMINAL = Set.of("DONE", "DONE_WITH_ISSUES", "FAILED", "CANCELLED");

    public TrackedOrder {
        points = List.copyOf(points);
    }

    /** Ảnh giao hàng (chỉ {@code kind = PHOTO}); khoá S3 không bao giờ ra ngoài, chỉ ký URL ngắn hạn khi cần. */
    public record Photo(UUID proofId, String s3Key) {}

    /** @param result {@code null} khi chưa kết thúc, sau đó {@code DONE, DONE_WITH_ISSUES, FAILED} */
    public record Point(
            UUID orderPointId,
            String type,
            int seq,
            @Nullable String locationName,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo,
            @Nullable Instant arrivedAt,
            @Nullable Instant completedAt,
            @Nullable String result,
            List<Photo> photos) {

        public Point {
            photos = List.copyOf(photos);
        }

        public static Point planned(
                UUID orderPointId,
                String type,
                int seq,
                @Nullable String locationName,
                @Nullable Instant windowFrom,
                @Nullable Instant windowTo) {
            return new Point(orderPointId, type, seq, locationName, windowFrom, windowTo, null, null, null, List.of());
        }

        Point completed(String result, @Nullable Instant arrived, Instant completed, List<Photo> proofPhotos) {
            return new Point(
                    orderPointId,
                    type,
                    seq,
                    locationName,
                    windowFrom,
                    windowTo,
                    arrived,
                    completed,
                    result,
                    proofPhotos);
        }

        Point replacedBy(Point fresh) {
            return new Point(
                    fresh.orderPointId,
                    fresh.type,
                    fresh.seq,
                    fresh.locationName,
                    fresh.windowFrom,
                    fresh.windowTo,
                    arrivedAt,
                    completedAt,
                    result,
                    photos);
        }
    }

    /** Một điểm dừng trong {@code TripStopPlanChanged}. */
    public record PlanStop(UUID stopId, int seq, List<UUID> orderIds, boolean finished) {}

    /** Kế hoạch điểm dừng của một chuyến tại lúc {@code at}. */
    public record Plan(
            UUID tripId, String tripStatus, @Nullable UUID vehicleId, List<PlanStop> stops, Instant at) {}

    public static TrackedOrder create(
            UUID orderId, UUID companyId, UUID customerId, String orderCode, String orderType, List<Point> points) {
        return new TrackedOrder(
                orderId,
                companyId,
                customerId,
                orderCode,
                orderType,
                "UNASSIGNED",
                sorted(points),
                null,
                null,
                false,
                null,
                null);
    }

    /** Ảnh giao hàng của mọi điểm theo thứ tự điểm; chỉ số trong đường dẫn {@code /t/{code}/photos/{n}} là vị trí (từ 1) ở đây. */
    public List<Photo> allPhotos() {
        return points.stream().flatMap(p -> p.photos().stream()).toList();
    }

    /** Chỉ hiện vị trí xe khi chuyến đang chạy và điểm kế tiếp của chuyến là của đơn này (Đ-47). */
    public boolean showsVehiclePosition() {
        return nextStopIsOwn && vehicleId != null && !TERMINAL.contains(status);
    }

    public Optional<Point> point(UUID orderPointId) {
        return points.stream()
                .filter(p -> p.orderPointId().equals(orderPointId))
                .findFirst();
    }

    /** Thay các điểm bằng lượt mới nhất; điểm còn nguyên (cùng ID) giữ tiến độ đã có. */
    public TrackedOrder withPoints(List<Point> fresh) {
        var merged = new ArrayList<Point>();
        for (var next : fresh) {
            merged.add(
                    point(next.orderPointId()).map(old -> old.replacedBy(next)).orElse(next));
        }
        return copy(status, sorted(merged), tripId, vehicleId, nextStopIsOwn, finishedAt, planAt);
    }

    /** Mốc kết thúc là lần đầu đơn vào trạng thái cuối; đổi giữa hai trạng thái cuối không dời mốc, mở lại thì xoá. */
    public TrackedOrder withStatus(String newStatus, Instant at) {
        Instant finished = TERMINAL.contains(newStatus) ? (finishedAt != null ? finishedAt : at) : null;
        return copy(newStatus, points, tripId, vehicleId, nextStopIsOwn, finished, planAt);
    }

    public TrackedOrder withPointCompleted(
            UUID orderPointId, String result, @Nullable Instant arrivedAt, Instant completedAt, List<Photo> photos) {
        if (point(orderPointId).isEmpty()) {
            return this;
        }
        var updated = points.stream()
                .map(p ->
                        p.orderPointId().equals(orderPointId) ? p.completed(result, arrivedAt, completedAt, photos) : p)
                .toList();
        return copy(status, updated, tripId, vehicleId, nextStopIsOwn, finishedAt, planAt);
    }

    /**
     * Áp kế hoạch điểm dừng của một chuyến (Đ-47): "điểm kế tiếp" là điểm chưa xong có thứ tự nhỏ nhất; vị trí xe chỉ hiện
     * khi chuyến {@code IN_PROGRESS} và điểm đó có việc của đơn này. Kế hoạch cũ hơn kế hoạch đã áp thì bỏ qua.
     */
    public TrackedOrder withPlan(Plan plan) {
        if (planAt != null && plan.at().isBefore(planAt) && plan.tripId().equals(tripId)) {
            return this;
        }
        boolean inPlan = plan.stops().stream().anyMatch(s -> s.orderIds().contains(orderId));
        if (!inPlan) {
            if (!plan.tripId().equals(tripId)) {
                return this;
            }
            return copy(status, points, null, null, false, finishedAt, plan.at());
        }
        boolean own = plan.tripStatus().equals("IN_PROGRESS")
                && plan.stops().stream()
                        .filter(s -> !s.finished())
                        .min(Comparator.comparingInt(PlanStop::seq))
                        .map(s -> s.orderIds().contains(orderId))
                        .orElse(false);
        return copy(status, points, plan.tripId(), plan.vehicleId(), own, finishedAt, plan.at());
    }

    private TrackedOrder copy(
            String newStatus,
            List<Point> newPoints,
            @Nullable UUID newTripId,
            @Nullable UUID newVehicleId,
            boolean newNextStopIsOwn,
            @Nullable Instant newFinishedAt,
            @Nullable Instant newPlanAt) {
        return new TrackedOrder(
                orderId,
                companyId,
                customerId,
                orderCode,
                orderType,
                newStatus,
                newPoints,
                newTripId,
                newVehicleId,
                newNextStopIsOwn,
                newFinishedAt,
                newPlanAt);
    }

    private static List<Point> sorted(List<Point> points) {
        return points.stream().sorted(Comparator.comparingInt(Point::seq)).toList();
    }
}
