package vn.anlogistics.tms.order.application;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.RearrangedPickupPolicy;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.order.RearrangedPickupStranded;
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
    private final OrderContentStore contentStore;
    private final OrderStatusRecalculator recalculator;
    private final java.time.Clock clock;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    StopTaskChangedListener(
            ProcessedEventRegistry processedEvents,
            OrderStore store,
            OrderContentStore contentStore,
            OrderStatusRecalculator recalculator,
            java.time.Clock clock,
            IdGenerator ids,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.store = store;
        this.contentStore = contentStore;
        this.recalculator = recalculator;
        this.clock = clock;
        this.ids = ids;
        this.events = events;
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
            contentStore.updatePointFromStopTask(
                    companyId,
                    event.orderPointId(),
                    status,
                    tripId,
                    failureParty,
                    event.occurredAt(),
                    java.time.Instant.now(clock));
            if (status.isFinished()) {
                giveUpRearrangedPickups(event);
            }
            recalculator.recalculate(companyId, event.orderId());
        });
    }

    /**
     * BR-05, Đ-63: việc giao cuối vừa kết thúc thì điểm lấy hẹn lại không còn nơi giao. Huỷ điểm trước khi tính trạng
     * thái, để đơn kết thúc một lần với đúng các điểm.
     */
    private void giveUpRearrangedPickups(StopTaskChanged event) {
        var latest = OrderSupport.latestAttempts(contentStore.findPoints(event.companyId(), event.orderId()));
        boolean deliveryEnded = latest.stream()
                .anyMatch(p -> p.id().equals(event.orderPointId()) && p.type() == OrderPointType.DELIVERY);
        if (!deliveryEnded) {
            return;
        }
        var points = latest.stream()
                .map(p ->
                        new RearrangedPickupPolicy.LatestPoint(p.id(), p.type(), p.attemptNo(), p.status(), p.tripId()))
                .toList();
        boolean deliveryFailed = latest.stream()
                .anyMatch(p -> p.type() == OrderPointType.DELIVERY && p.status() == OrderPointStatus.FAILED);
        var now = java.time.Instant.now(clock);
        for (var stranded : RearrangedPickupPolicy.afterDelivery(points, event.tripId())) {
            if (stranded.cancel()) {
                contentStore.cancelPoint(event.companyId(), stranded.pointId(), now, null);
            }
            events.publishEvent(new RearrangedPickupStranded(
                    ids.newId(),
                    now,
                    event.companyId(),
                    event.orderId(),
                    stranded.pointId(),
                    event.tripId(),
                    stranded.cancel(),
                    deliveryFailed));
        }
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
