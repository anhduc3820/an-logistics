package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Kế hoạch điểm dừng của chuyến đổi: chuyến đổi trạng thái, đổi điểm hoặc thứ tự điểm (kể cả do tài xế), hay một điểm
 * kết thúc hoặc bị bỏ qua (Đ-47). {@code notification} dùng để biết "điểm kế tiếp" của chuyến thuộc đơn nào, nên chỉ
 * hiện vị trí xe khi xe đang tới điểm của chính đơn đó. Mỗi sự kiện mang toàn bộ điểm của chuyến.
 *
 * @param tripStatus trạng thái chuyến ({@code DRAFT … CANCELLED})
 * @param vehicleId xe đang chạy chuyến; {@code null} khi chưa gán
 */
public record TripStopPlanChanged(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID tripId,
        String tripStatus,
        @Nullable UUID vehicleId,
        List<Stop> stops)
        implements DomainEvent {

    public TripStopPlanChanged {
        stops = List.copyOf(stops);
    }

    /**
     * @param seq thứ tự thực tế nếu tài xế đã đổi, ngược lại thứ tự kế hoạch
     * @param orderIds các đơn có việc còn hiệu lực tại điểm dừng này
     * @param finished điểm dừng đã kết thúc, bị bỏ qua, huỷ hoặc chuyển chuyến
     */
    public record Stop(UUID stopId, int seq, List<UUID> orderIds, boolean finished) {

        public Stop {
            orderIds = List.copyOf(orderIds);
        }
    }
}
