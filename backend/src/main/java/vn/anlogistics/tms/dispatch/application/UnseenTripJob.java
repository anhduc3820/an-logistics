package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Mỗi phút: chuyến đã gửi quá {@code dispatch.unseen_alert_min} phút mà chưa mở xem thì tạo việc, rồi xét các cảnh báo còn lại (BR-29). */
@Component
class UnseenTripJob {

    private final WorkItemStore store;
    private final TripAlerts alerts;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    UnseenTripJob(
            WorkItemStore store,
            TripAlerts alerts,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.store = store;
        this.alerts = alerts;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @Transactional
    @Scheduled(cron = "0 * * * * *")
    @SchedulerLock(name = "dispatch.unseenTrips", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    void alert() {
        Instant now = Instant.now(clock);
        Map<UUID, Integer> minutesByCompany = new HashMap<>();
        for (var trip : store.findUnseenTrips()) {
            int minutes = minutesByCompany.computeIfAbsent(
                    trip.companyId(), id -> settings.get(id, SettingKey.DISPATCH_UNSEEN_ALERT_MIN));
            if (trip.dispatchedAt().isAfter(now.minus(Duration.ofMinutes(minutes)))) {
                continue;
            }
            UUID itemId = ids.newId();
            String title = "Tài xế chưa mở xem chuyến " + trip.tripCode();
            store.openTripUnseen(itemId, trip, title, now);
            events.publishEvent(
                    new AuditRecord(trip.companyId(), "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
        }
        // sau việc trên: chuyến vừa có TRIP_UNSEEN không báo thêm "chưa nhận"
        alerts.refresh(now);
    }
}
