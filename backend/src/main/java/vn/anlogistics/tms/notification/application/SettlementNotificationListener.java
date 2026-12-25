package vn.anlogistics.tms.notification.application;

import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.settlement.PeriodDiscrepancyDetected;
import vn.anlogistics.tms.shared.events.settlement.PeriodReopenRequested;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-25: báo Ban giám đốc ({@code period.reopen.approve}) khi Kế toán đề nghị mở lại kỳ đối soát. BR-24, Đ-68: báo người
 * chốt kỳ ({@code period.close}) khi có thay đổi đến sau khi chốt.
 */
@Component
class SettlementNotificationListener {

    static final String LISTENER_NAME = "notification.period-reopen-requested";
    static final String DISCREPANCY = "notification.period-discrepancy";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ProcessedEventRegistry processedEvents;
    private final Notifier notifier;
    private final IdentityApi identity;
    private final SettingsApi settings;

    SettlementNotificationListener(
            ProcessedEventRegistry processedEvents, Notifier notifier, IdentityApi identity, SettingsApi settings) {
        this.processedEvents = processedEvents;
        this.notifier = notifier;
        this.identity = identity;
        this.settings = settings;
    }

    /** Một lần cho mỗi kỳ trong một ngày nghiệp vụ, dù có bao nhiêu sai lệch. */
    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodDiscrepancyDetected event) {
        var day = BusinessTime.businessDate(
                event.occurredAt(),
                LocalTime.parse(settings.get(event.companyId(), SettingKey.BUSINESS_DAY_CUTOFF_TIME)));
        var oncePerDay = UUID.nameUUIDFromBytes((event.periodId() + ":" + day).getBytes(StandardCharsets.UTF_8));
        if (!processedEvents.firstTime(DISCREPANCY, oncePerDay)) {
            return;
        }
        String title = "Có thay đổi sau khi chốt kỳ đối soát " + DAY.format(event.periodStart()) + " – "
                + DAY.format(event.periodEnd());
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.PERIOD_CLOSE)) {
            notifier.notify(new Notifier.Message(
                    event.companyId(),
                    userId,
                    "PERIOD_DISCREPANCY_DETECTED",
                    Notifier.Priority.NORMAL,
                    title,
                    "SettlementPeriod",
                    event.periodId()));
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(PeriodReopenRequested event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        String title =
                "Đề nghị mở lại kỳ đối soát " + DAY.format(event.periodStart()) + " – " + DAY.format(event.periodEnd());
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.PERIOD_REOPEN_APPROVE)) {
            if (!userId.equals(event.requestedBy())) {
                notifier.notify(new Notifier.Message(
                        event.companyId(),
                        userId,
                        "PERIOD_REOPEN_REQUESTED",
                        Notifier.Priority.HIGH,
                        title,
                        "SettlementPeriod",
                        event.periodId()));
            }
        }
    }
}
