package vn.anlogistics.tms.dispatch.domain;

import java.util.Collection;

/** Lấy hàng thất bại thì việc giao nào còn ý nghĩa (Đ-63, DEC-08). Hàm thuần. */
public final class FailedPickupPolicy {

    private FailedPickupPolicy() {}

    /**
     * Đơn không còn gì để giao trên chuyến: có việc lấy thất bại, không việc lấy nào còn chờ trên chuyến này và chưa
     * việc lấy nào của đơn (ở bất kỳ chuyến nào) có hàng.
     *
     * @param onThisTrip trạng thái các việc lấy của đơn trên chuyến đang xét
     * @param onOtherTrips trạng thái các việc lấy của đơn trên những chuyến khác
     */
    public static boolean nothingToDeliver(
            Collection<StopTaskStatus> onThisTrip, Collection<StopTaskStatus> onOtherTrips) {
        return onThisTrip.contains(StopTaskStatus.FAILED)
                && !onThisTrip.contains(StopTaskStatus.PENDING)
                && !hasGoods(onThisTrip)
                && !hasGoods(onOtherTrips);
    }

    private static boolean hasGoods(Collection<StopTaskStatus> pickups) {
        return pickups.contains(StopTaskStatus.DONE) || pickups.contains(StopTaskStatus.DONE_WITH_ISSUES);
    }
}
