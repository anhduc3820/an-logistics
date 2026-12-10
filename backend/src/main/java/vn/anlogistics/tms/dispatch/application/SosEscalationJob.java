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
import vn.anlogistics.tms.shared.events.dispatch.SosEscalated;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Đ-19: SOS còn {@code OPEN} và chưa có người nhận quá {@code sos.escalate_after_min} phút thì leo thang một lần. */
@Component
class SosEscalationJob {

    private final WorkItemStore store;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    SosEscalationJob(
            WorkItemStore store, SettingsApi settings, IdGenerator ids, Clock clock, ApplicationEventPublisher events) {
        this.store = store;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @Transactional
    @Scheduled(cron = "30 * * * * *")
    @SchedulerLock(name = "dispatch.sosEscalation", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    void escalate() {
        Instant now = Instant.now(clock);
        Map<UUID, Integer> minutesByCompany = new HashMap<>();
        for (var sos : store.findWaitingSos()) {
            int minutes = minutesByCompany.computeIfAbsent(
                    sos.companyId(), id -> settings.get(id, SettingKey.SOS_ESCALATE_AFTER_MIN));
            if (sos.openedAt().isAfter(now.minus(Duration.ofMinutes(minutes)))
                    || !store.markEscalated(sos.companyId(), sos.id(), now)) {
                continue;
            }
            events.publishEvent(new SosEscalated(ids.newId(), now, sos.companyId(), sos.id(), sos.tripId()));
            events.publishEvent(
                    new AuditRecord(sos.companyId(), "SOS_ESCALATED", "WorkItem", sos.id(), null, null, null, null));
        }
    }
}
