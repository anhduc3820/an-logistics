package vn.anlogistics.tms.dispatch.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.TripAlertPolicy;
import vn.anlogistics.tms.dispatch.infrastructure.TripAlertStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;

/**
 * BR-29: chuyến chưa được nhận, chưa chạy, hoặc sắp trễ khung giờ của một điểm. Mỗi lần gửi báo một lần; việc tự đóng
 * khi hết lý do, chậm nhất một phút sau (Đ-74).
 */
@Component
class TripAlerts {

    private final TripAlertStore alerts;
    private final WorkItemStore workItems;
    private final OrderApi orders;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    TripAlerts(
            TripAlertStore alerts,
            WorkItemStore workItems,
            OrderApi orders,
            SettingsApi settings,
            IdGenerator ids,
            ApplicationEventPublisher events) {
        this.alerts = alerts;
        this.workItems = workItems;
        this.orders = orders;
        this.settings = settings;
        this.ids = ids;
        this.events = events;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void refresh(Instant now) {
        alerts.closeOutdated("Tự đóng: chuyến đã sang bước khác", now)
                .forEach(closed -> workItems.announce(closed.companyId(), closed.workItemId()));
        for (var trip : alerts.findNotAccepted()) {
            if (TripAlertPolicy.notAccepted(
                    trip.plannedStart(),
                    trip.dispatchedAt(),
                    settings.get(trip.companyId(), SettingKey.DISPATCH_NOT_ACCEPTED_ALERT_MIN),
                    settings.get(trip.companyId(), SettingKey.DISPATCH_UNSEEN_ALERT_MIN),
                    now)) {
                open(trip, "TRIP_NOT_ACCEPTED", "Tài xế chưa nhận chuyến " + trip.tripCode(), now);
            }
        }
        for (var trip : alerts.findNotStarted()) {
            if (TripAlertPolicy.notStarted(
                    trip.plannedStart(),
                    trip.dispatchedAt(),
                    settings.get(trip.companyId(), SettingKey.DISPATCH_NOT_STARTED_ALERT_MIN),
                    settings.get(trip.companyId(), SettingKey.DISPATCH_UNSEEN_ALERT_MIN),
                    now)) {
                open(trip, "TRIP_NOT_STARTED", "Đã quá giờ đi mà chưa chạy chuyến " + trip.tripCode(), now);
            }
        }
        alerts.findTasksBeforeArrival().stream()
                .collect(Collectors.groupingBy(
                        TripAlertStore.WaitingTask::companyId, LinkedHashMap::new, Collectors.toList()))
                .forEach((companyId, tasks) -> openLateStops(companyId, tasks, now));
    }

    private void openLateStops(UUID companyId, List<TripAlertStore.WaitingTask> tasks, Instant now) {
        int minutes = settings.get(companyId, SettingKey.DISPATCH_LATE_ALERT_MIN);
        if (minutes == 0) {
            return;
        }
        Map<UUID, @Nullable Instant> windowEnds = new HashMap<>();
        var orderIds = tasks.stream()
                .map(TripAlertStore.WaitingTask::orderId)
                .distinct()
                .toList();
        for (var order : orders.dispatchViews(companyId, orderIds)) {
            order.points().forEach(point -> windowEnds.put(point.id(), point.windowTo()));
        }
        tasks.stream()
                .collect(Collectors.groupingBy(
                        TripAlertStore.WaitingTask::stopId, LinkedHashMap::new, Collectors.toList()))
                .forEach((stopId, atStop) -> {
                    var ends = new ArrayList<@Nullable Instant>();
                    atStop.forEach(task -> ends.add(windowEnds.get(task.orderPointId())));
                    if (TripAlertPolicy.stopLate(ends, minutes, now)) {
                        var stop = atStop.getFirst();
                        String title = "Sắp hết khung giờ mà chưa ghi nhận xe đến: điểm " + stop.seq() + ", chuyến "
                                + stop.tripCode();
                        opened(
                                companyId,
                                new WorkItemStore.NewAlert(
                                        ids.newId(),
                                        companyId,
                                        "STOP_LATE",
                                        "HIGH",
                                        title,
                                        stop.tripId(),
                                        stopId,
                                        null,
                                        "Stop",
                                        stopId,
                                        null),
                                now);
                    }
                });
    }

    private void open(TripAlertStore.WaitingTrip trip, String type, String title, Instant now) {
        opened(
                trip.companyId(),
                new WorkItemStore.NewAlert(
                        ids.newId(),
                        trip.companyId(),
                        type,
                        "HIGH",
                        title,
                        trip.tripId(),
                        null,
                        null,
                        "Trip",
                        trip.tripId(),
                        null),
                now);
    }

    private void opened(UUID companyId, WorkItemStore.NewAlert alert, Instant now) {
        if (workItems.openOnce(alert, now)) {
            events.publishEvent(new AuditRecord(
                    companyId, "WORK_ITEM_OPENED", "WorkItem", alert.id(), null, alert.title(), null, null));
        }
    }
}
