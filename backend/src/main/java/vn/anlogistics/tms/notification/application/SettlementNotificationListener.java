package vn.anlogistics.tms.notification.application;

import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.settlement.PeriodReopenRequested;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** BR-25: báo Ban giám đốc ({@code period.reopen.approve}) khi Kế toán đề nghị mở lại kỳ đối soát. */
@Component
class SettlementNotificationListener {

    static final String LISTENER_NAME = "notification.period-reopen-requested";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ProcessedEventRegistry processedEvents;
    private final Notifier notifier;
    private final IdentityApi identity;

    SettlementNotificationListener(ProcessedEventRegistry processedEvents, Notifier notifier, IdentityApi identity) {
        this.processedEvents = processedEvents;
        this.notifier = notifier;
        this.identity = identity;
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
