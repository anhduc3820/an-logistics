package vn.anlogistics.tms.order.application;

import org.jspecify.annotations.Nullable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Nhận {@code StopTaskChanged} từ {@code dispatch} (Đ-29): chép vào {@code order_points.status}/{@code trip_id},
 * tính lại trạng thái đơn. Idempotent theo {@code eventId} (Đ-31). Sự kiện cũ hơn lần đã áp dụng cho điểm bị bỏ qua
 * (Đ-37), vì nơi nhận chạy bất đồng bộ và có phát lại.
 */
@Component
class StopTaskChangedListener {

    static final String LISTENER_NAME = "order.stop-task-changed";

    private final ProcessedEventRegistry processedEvents;
    private final OrderStore store;
    private final OrderStatusRecalculator recalculator;
    private final java.time.Clock clock;

    StopTaskChangedListener(
            ProcessedEventRegistry processedEvents,
            OrderStore store,
            OrderStatusRecalculator recalculator,
            java.time.Clock clock) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.recalculator = recalculator;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopTaskChanged event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var companyId = event.companyId();
        store.findByIdForUpdate(companyId, event.orderId()).ifPresent(order -> {
            var status = mapStatus(event.taskStatus(), event.tripStatus());
            var tripId = status == OrderPointStatus.UNPLANNED ? null : event.tripId();
            var failureParty = event.failureParty() == null ? null : FailureParty.valueOf(event.failureParty());
            store.updatePointFromStopTask(
                    companyId,
                    event.orderPointId(),
                    status,
                    tripId,
                    failureParty,
                    event.occurredAt(),
                    java.time.Instant.now(clock));
            recalculator.recalculate(companyId, event.orderId());
        });
    }

    /**
     * Đ-29: {@code PENDING} + chuyến chưa chạy → {@code PLANNED}; chuyến đã chạy → {@code IN_PROGRESS}; kết thúc →
     * kết quả; việc bỏ khỏi chuyến, huỷ, chuyển chuyến → {@code UNPLANNED} (việc mới trên chuyến mới sẽ phát tiếp).
     */
    static OrderPointStatus mapStatus(String taskStatus, @Nullable String tripStatus) {
        return switch (taskStatus) {
            case "DONE" -> OrderPointStatus.DONE;
            case "DONE_WITH_ISSUES" -> OrderPointStatus.DONE_WITH_ISSUES;
            case "FAILED" -> OrderPointStatus.FAILED;
            case "PENDING" -> {
                if (tripStatus == null || tripStatus.equals("CANCELLED")) {
                    yield OrderPointStatus.UNPLANNED;
                }
                boolean running = tripStatus.equals("IN_PROGRESS") || tripStatus.equals("TRANSFERRED");
                yield running ? OrderPointStatus.IN_PROGRESS : OrderPointStatus.PLANNED;
            }
            default -> OrderPointStatus.UNPLANNED; // CANCELLED, TRANSFERRED, không rõ
        };
    }
}
