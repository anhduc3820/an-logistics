package vn.anlogistics.tms.dispatch.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;

/**
 * Hàng đã lấy của một đơn đang ở những xe nào (Đ-63). Xét theo việc giao mà chuyến từng mang, không theo thứ tự tạo
 * chuyến. Hàng được chuyển tay giữa hai xe thì hệ thống không biết: có thể kể dư một nơi, không kể thiếu.
 */
final class GoodsPlaces {

    private GoodsPlaces() {}

    /**
     * Một nơi có hàng của đơn.
     *
     * @param tripId chuyến đang giữ hàng, có thể đã kết thúc
     * @param pickup việc lấy đầu tiên của phần hàng này, có thể ở chuyến trước khi chuyển xe hoặc xếp lại
     */
    record Place(UUID tripId, TripStopStore.OrderTask pickup) {}

    /** Nơi đi cùng việc giao đứng đầu, sau đó mỗi chuyến khác đã lấy hàng là một nơi. */
    static List<Place> of(List<TripStopStore.OrderTask> tasks, Set<UUID> pickupPoints, Set<UUID> deliveryPoints) {
        var pickups = tasks.stream()
                .filter(t -> hasGoods(t.task().status())
                        && pickupPoints.contains(t.task().orderPointId()))
                .toList();
        var places = new ArrayList<Place>();
        pickups.stream()
                .filter(p -> wentWithDelivery(p, tasks, deliveryPoints))
                .findFirst()
                .ifPresent(p -> places.add(new Place(tripWithDelivery(tasks, deliveryPoints, p.tripId()), p)));
        pickups.stream()
                .filter(p -> !wentWithDelivery(p, tasks, deliveryPoints))
                .filter(p -> places.stream().noneMatch(known -> known.tripId().equals(p.tripId())))
                .forEach(p -> places.add(new Place(p.tripId(), p)));
        return places;
    }

    /**
     * Chuyến đã lấy hàng còn mang việc giao của đơn sau lúc lấy: hàng đi cùng việc giao đó, kể cả khi chuyển
     * chuyến. Việc giao bị bỏ là giờ máy chủ, lúc lấy hàng là giờ điện thoại: chỉ coi là bỏ trước khi lấy khi giờ máy chủ
     * lúc ghi nhận việc lấy cũng nói vậy.
     */
    static boolean wentWithDelivery(
            TripStopStore.OrderTask pickup, List<TripStopStore.OrderTask> tasks, Set<UUID> deliveryPoints) {
        Instant loadedAt = pickup.task().completedAt();
        return tasks.stream()
                .filter(t -> t.tripId().equals(pickup.tripId())
                        && deliveryPoints.contains(t.task().orderPointId()))
                .anyMatch(t -> t.task().status() == StopTaskStatus.CANCELLED
                        ? !(before(t.changedAt(), loadedAt) && before(t.changedAt(), pickup.changedAt()))
                        : !before(t.task().completedAt(), loadedAt));
    }

    private static boolean before(@Nullable Instant a, @Nullable Instant b) {
        return a != null && b != null && a.isBefore(b);
    }

    /** Chuyến còn mở mang việc giao chưa làm; không có thì chuyến đã lấy hàng, kể cả khi đã kết thúc. */
    private static UUID tripWithDelivery(
            List<TripStopStore.OrderTask> tasks, Set<UUID> deliveryPoints, UUID loadedTripId) {
        return tasks.stream()
                .filter(t -> t.tripStatus() != TripStatus.COMPLETED
                        && t.tripStatus() != TripStatus.CANCELLED
                        && t.task().status() == StopTaskStatus.PENDING
                        && deliveryPoints.contains(t.task().orderPointId()))
                .map(TripStopStore.OrderTask::tripId)
                .findFirst()
                .orElse(loadedTripId);
    }

    static boolean hasGoods(StopTaskStatus status) {
        return status == StopTaskStatus.DONE || status == StopTaskStatus.DONE_WITH_ISSUES;
    }
}
