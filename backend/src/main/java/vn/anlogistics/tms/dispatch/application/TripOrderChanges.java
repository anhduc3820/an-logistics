package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.domain.StopStatusCalculator;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;

/** Đưa thay đổi của một đơn vào các chuyến đang mở chứa đơn đó. Chạy trong giao dịch của nơi nhận sự kiện. */
@Component
class TripOrderChanges {

    private final TripStore store;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    TripOrderChanges(TripStore store, IdGenerator ids, Clock clock, ApplicationEventPublisher events) {
        this.store = store;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Huỷ các việc còn {@code PENDING} của đơn khớp {@code cancel}, tính lại trạng thái điểm, tăng phiên bản giấy
     * vận tải và báo tài xế nếu chuyến đang ở chỗ họ.
     */
    void apply(UUID companyId, UUID orderId, Predicate<TripStore.TaskRow> cancel) {
        Instant now = Instant.now(clock);
        for (UUID tripId : store.openTripsOfOrder(companyId, orderId)) {
            applyToTrip(companyId, tripId, orderId, cancel, now);
        }
    }

    /** Như {@link #apply} nhưng chỉ trên một chuyến. */
    void applyToTrip(UUID companyId, UUID tripId, UUID orderId, Predicate<TripStore.TaskRow> cancel, Instant now) {
        var trip = store.findByIdForUpdate(companyId, tripId).orElseThrow();
        var before = TripViews.detail(store, trip);
        var cancelled = store.findTasks(companyId, tripId).stream()
                .filter(t -> t.orderId().equals(orderId))
                .filter(t -> t.status() == StopTaskStatus.PENDING)
                .filter(cancel)
                .toList();
        for (var task : cancelled) {
            store.cancelTask(companyId, task.id(), now);
            events.publishEvent(new StopTaskChanged(
                    ids.newId(),
                    now,
                    companyId,
                    orderId,
                    task.orderPointId(),
                    task.id(),
                    tripId,
                    StopTaskStatus.CANCELLED.name(),
                    trip.status().name(),
                    null));
        }
        recomputeStops(companyId, tripId, cancelled, now);
        store.touch(companyId, tripId, now);
        UUID driverUserId = trip.driverUserId();
        if (trip.status().isWithDriver() && driverUserId != null) {
            events.publishEvent(new TripChanged(ids.newId(), now, companyId, tripId, trip.code(), driverUserId));
        }
        if (!cancelled.isEmpty()) {
            var after =
                    TripViews.detail(store, store.findById(companyId, tripId).orElseThrow());
            events.publishEvent(
                    new AuditRecord(companyId, "TRIP_TASK_CANCELLED", "Trip", tripId, before, after, null, null));
        }
    }

    void recomputeStops(UUID companyId, UUID tripId, List<TripStore.TaskRow> cancelled, Instant now) {
        if (cancelled.isEmpty()) {
            return;
        }
        var tasks = store.findTasks(companyId, tripId);
        for (var stop : store.findStops(companyId, tripId)) {
            var statuses = tasks.stream()
                    .filter(t -> t.stopId().equals(stop.id()))
                    .map(TripStore.TaskRow::status)
                    .toList();
            var status = StopStatusCalculator.compute(stop.status(), statuses);
            if (status != stop.status()) {
                store.updateStopStatus(companyId, stop.id(), status, now);
            }
        }
    }
}
