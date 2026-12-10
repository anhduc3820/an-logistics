package vn.anlogistics.tms.tracking.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.tracking.VehiclePositionStale;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.domain.StalePositionPolicy;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;

/** Mỗi phút: xe đang có chuyến mà mất tín hiệu thì phát {@code VehiclePositionStale} (tab 6, Đ-24). */
@Component
class StalePositionJob {

    private final DeviceStore store;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    StalePositionJob(
            DeviceStore store, SettingsApi settings, IdGenerator ids, Clock clock, ApplicationEventPublisher events) {
        this.store = store;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @Transactional
    @Scheduled(cron = "30 * * * * *")
    @SchedulerLock(name = "tracking_stale_positions", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    void check() {
        Instant now = Instant.now(clock);
        var minutesByCompany = new HashMap<UUID, Integer>();
        for (var trip : store.runningTripsWithDevice()) {
            int minutes = minutesByCompany.computeIfAbsent(
                    trip.companyId(), id -> settings.get(id, SettingKey.TRACKING_STALE_ALERT_MIN));
            var decision = StalePositionPolicy.decide(
                    trip.startedAt(), trip.lastRecordedAt(), trip.staleNotifiedAt(), Duration.ofMinutes(minutes), now);
            switch (decision) {
                case NOTIFY -> {
                    store.setStaleNotified(trip.tripId(), now);
                    events.publishEvent(new VehiclePositionStale(
                            ids.newId(),
                            now,
                            trip.companyId(),
                            trip.vehicleId(),
                            trip.tripId(),
                            trip.lastRecordedAt()));
                }
                case CLEAR -> store.setStaleNotified(trip.tripId(), null);
                case NONE -> {}
            }
        }
    }
}
