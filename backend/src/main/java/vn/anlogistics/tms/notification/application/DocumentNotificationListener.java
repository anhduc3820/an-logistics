package vn.anlogistics.tms.notification.application;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.DomainEvent;
import vn.anlogistics.tms.shared.events.fleet.DocumentExpired;
import vn.anlogistics.tms.shared.events.fleet.DocumentExpiring;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Nhắc hạn giấy tờ tới người điều phối; GPLX thì thêm chính tài xế (BR-21, Đ-38). Tiêu đề không có họ tên. */
@Component
class DocumentNotificationListener {

    static final String LISTENER_NAME = "notification.document-events";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ProcessedEventRegistry processedEvents;
    private final Notifier notifier;
    private final IdentityApi identity;

    DocumentNotificationListener(ProcessedEventRegistry processedEvents, Notifier notifier, IdentityApi identity) {
        this.processedEvents = processedEvents;
        this.notifier = notifier;
        this.identity = identity;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(DocumentExpiring event) {
        send(
                event,
                "DOCUMENT_EXPIRING",
                subject(event.docTypeName(), event.ownerLabel()) + " hết hạn ngày " + day(event.expiresOn()),
                event.ownerType(),
                event.ownerId(),
                event.driverUserId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(DocumentExpired event) {
        send(
                event,
                "DOCUMENT_EXPIRED",
                subject(event.docTypeName(), event.ownerLabel()) + " đã hết hạn từ ngày " + day(event.expiresOn()),
                event.ownerType(),
                event.ownerId(),
                event.driverUserId());
    }

    private void send(
            DomainEvent event, String type, String title, String ownerType, UUID ownerId, @Nullable UUID driverUserId) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var recipients =
                new LinkedHashSet<>(identity.userIdsWithPermission(event.companyId(), Permission.TRIP_DISPATCH));
        if (driverUserId != null) {
            recipients.add(driverUserId);
        }
        String refType = ownerType.equals("DRIVER") ? "Driver" : "Vehicle";
        for (UUID userId : recipients) {
            notifier.notify(new Notifier.Message(
                    event.companyId(), userId, type, Notifier.Priority.NORMAL, title, refType, ownerId));
        }
    }

    private static String subject(String docTypeName, @Nullable String plate) {
        return plate == null ? docTypeName + " của tài xế" : docTypeName + " của xe " + plate;
    }

    private static String day(LocalDate date) {
        return DAY.format(date);
    }
}
