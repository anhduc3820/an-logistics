package vn.anlogistics.tms.notification.application;

import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionRequested;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** BR-22: báo Kế toán ({@code edit.approve}) khi có lần sửa số liệu sau hoàn thành vượt ngưỡng. */
@Component
class CorrectionNotificationListener {

    static final String LISTENER_NAME = "notification.correction-requested";

    private final ProcessedEventRegistry processedEvents;
    private final Notifier notifier;
    private final IdentityApi identity;

    CorrectionNotificationListener(ProcessedEventRegistry processedEvents, Notifier notifier, IdentityApi identity) {
        this.processedEvents = processedEvents;
        this.notifier = notifier;
        this.identity = identity;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(CorrectionRequested event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        String title = "Chuyến " + event.tripCode() + " có đề nghị sửa số liệu chờ duyệt";
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.EDIT_APPROVE)) {
            if (!userId.equals(event.requestedBy())) {
                notifier.notify(Notifier.Message.aboutTrip(
                        event.companyId(),
                        userId,
                        "CORRECTION_REQUESTED",
                        Notifier.Priority.NORMAL,
                        title,
                        event.tripId()));
            }
        }
    }
}
