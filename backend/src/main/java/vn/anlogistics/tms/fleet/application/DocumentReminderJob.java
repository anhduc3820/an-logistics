package vn.anlogistics.tms.fleet.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.ReminderPolicy;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.fleet.DocumentExpired;
import vn.anlogistics.tms.shared.events.fleet.DocumentExpiring;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nhắc hạn giấy tờ xe và GPLX lúc 06:00 giờ Việt Nam (BR-21, FLM-01). */
@Component
class DocumentReminderJob {

    /** Mốc lớn nhất mà {@code fleet.reminder_days} cho đặt. */
    private static final int MAX_MILESTONE_DAYS = 365;

    private final ComplianceDocumentStore documents;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DocumentReminderJob(
            ComplianceDocumentStore documents,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.documents = documents;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @Transactional
    @Scheduled(cron = "0 0 6 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "fleet.documentReminder", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    void remind() {
        Instant now = Instant.now(clock);
        LocalDate today = LocalDate.ofInstant(now, BusinessTime.BUSINESS_ZONE);
        Map<UUID, List<Integer>> daysByCompany = new HashMap<>();
        for (var document : documents.findExpiring(null, today.plusDays(MAX_MILESTONE_DAYS))) {
            var days = daysByCompany.computeIfAbsent(
                    document.companyId(), id -> settings.get(id, SettingKey.FLEET_REMINDER_DAYS));
            var milestone = ReminderPolicy.due(today, document.expiresOn(), days, document.lastReminderDays());
            if (milestone.isEmpty()) {
                continue;
            }
            documents.markReminded(document.id(), milestone.getAsInt());
            int left = (int) ChronoUnit.DAYS.between(today, document.expiresOn());
            // chỉ GPLX mới nhắc thêm chính tài xế (Đ-38)
            var licenseHolder = "DRIVER_LICENSE".equals(document.docType()) ? document.driverUserId() : null;
            events.publishEvent(
                    milestone.getAsInt() == ReminderPolicy.EXPIRED
                            ? new DocumentExpired(
                                    ids.newId(),
                                    now,
                                    document.companyId(),
                                    document.id(),
                                    document.ownerType(),
                                    document.ownerId(),
                                    document.plate(),
                                    document.docTypeName(),
                                    document.expiresOn(),
                                    left,
                                    licenseHolder)
                            : new DocumentExpiring(
                                    ids.newId(),
                                    now,
                                    document.companyId(),
                                    document.id(),
                                    document.ownerType(),
                                    document.ownerId(),
                                    document.plate(),
                                    document.docTypeName(),
                                    document.expiresOn(),
                                    left,
                                    licenseHolder));
        }
    }
}
