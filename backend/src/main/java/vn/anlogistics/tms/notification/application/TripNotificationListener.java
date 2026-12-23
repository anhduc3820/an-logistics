package vn.anlogistics.tms.notification.application;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.DomainEvent;
import vn.anlogistics.tms.shared.events.dispatch.SosEscalated;
import vn.anlogistics.tms.shared.events.dispatch.TripCancelled;
import vn.anlogistics.tms.shared.events.dispatch.TripChanged;
import vn.anlogistics.tms.shared.events.dispatch.TripDispatched;
import vn.anlogistics.tms.shared.events.dispatch.TripRecalled;
import vn.anlogistics.tms.shared.events.dispatch.TripRejected;
import vn.anlogistics.tms.shared.events.execution.IncidentReported;
import vn.anlogistics.tms.shared.events.execution.SosRaised;
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventReceived;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Thông báo về chuyến: tới tài xế khi gửi, đổi, thu hồi, huỷ; tới điều phối khi tài xế từ chối (PLT-03). */
@Component
class TripNotificationListener {

    static final String LISTENER_NAME = "notification.trip-events";

    private final ProcessedEventRegistry processedEvents;
    private final Notifier notifier;
    private final IdentityApi identity;

    private final SettingsApi settings;

    TripNotificationListener(
            ProcessedEventRegistry processedEvents, Notifier notifier, IdentityApi identity, SettingsApi settings) {
        this.settings = settings;
        this.processedEvents = processedEvents;
        this.notifier = notifier;
        this.identity = identity;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripDispatched event) {
        toDriver(
                event,
                event.driverUserId(),
                "TRIP_DISPATCHED",
                Notifier.Priority.NORMAL,
                "Bạn có chuyến mới " + event.tripCode(),
                event.tripId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripChanged event) {
        toDriver(
                event,
                event.driverUserId(),
                "TRIP_CHANGED",
                Notifier.Priority.NORMAL,
                "Chuyến " + event.tripCode() + " có thay đổi",
                event.tripId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripRecalled event) {
        toDriver(
                event,
                event.driverUserId(),
                "TRIP_RECALLED",
                Notifier.Priority.NORMAL,
                "Chuyến " + event.tripCode() + " đã bị thu hồi",
                event.tripId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripCancelled event) {
        toDriver(
                event,
                event.driverUserId(),
                "TRIP_CANCELLED",
                Notifier.Priority.HIGH,
                "Chuyến " + event.tripCode() + " đã bị huỷ",
                event.tripId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripRejected event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.TRIP_DISPATCH)) {
            notifier.notify(Notifier.Message.aboutTrip(
                    event.companyId(),
                    userId,
                    "TRIP_REJECTED",
                    Notifier.Priority.NORMAL,
                    "Tài xế từ chối chuyến " + event.tripCode(),
                    event.tripId()));
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(StopIssueReported event) {
        toHandlers(
                event,
                "STOP_ISSUE",
                event.issueType() == null ? "Tài xế báo giao thất bại" : "Tài xế báo ngoại lệ tại điểm",
                event.tripId());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(IncidentReported event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.WORKITEM_HANDLE)) {
            notifier.notify(aboutIncident(
                    event.companyId(),
                    userId,
                    "INCIDENT",
                    "Tài xế báo sự cố",
                    event.tripId(),
                    "Incident",
                    event.incidentId()));
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(SosRaised event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        for (UUID userId : sosRecipients(event.companyId())) {
            notifier.notify(aboutIncident(
                    event.companyId(),
                    userId,
                    "SOS",
                    "Tài xế bấm SOS",
                    event.tripId(),
                    "Incident",
                    event.incidentId()));
        }
    }

    /** Đ-62: SOS bị từ chối và được bàn giao vẫn báo như SOS thường; loại khác chỉ có việc cần xử lý. */
    @SystemOnly
    @ApplicationModuleListener
    void on(UndeliveredEventReceived event) {
        if (!"SOS_RAISED".equals(event.type()) || !processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        for (UUID userId : sosRecipients(event.companyId())) {
            notifier.notify(aboutIncident(
                    event.companyId(),
                    userId,
                    "SOS",
                    "Tài xế bấm SOS",
                    event.tripId(),
                    "UndeliveredEvent",
                    event.undeliveredEventId()));
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(SosEscalated event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        var users = sosRecipients(event.companyId());
        users.addAll(identity.userIdsWithPermission(event.companyId(), Permission.SOS_ESCALATION));
        for (UUID userId : users) {
            notifier.notify(aboutIncident(
                    event.companyId(),
                    userId,
                    "SOS_ESCALATED",
                    "SOS chưa có người nhận",
                    event.tripId(),
                    "WorkItem",
                    event.workItemId()));
        }
    }

    /** Đ-19: người có {@code workitem.handle} cộng danh sách trực. */
    private Set<UUID> sosRecipients(UUID companyId) {
        var users = new LinkedHashSet<>(identity.userIdsWithPermission(companyId, Permission.WORKITEM_HANDLE));
        settings.get(companyId, SettingKey.SOS_ONCALL_USER_IDS).forEach(id -> users.add(UUID.fromString(id)));
        return users;
    }

    private static Notifier.Message aboutIncident(
            UUID companyId,
            UUID userId,
            String type,
            String title,
            @Nullable UUID tripId,
            String refType,
            UUID otherRef) {
        var priority = type.startsWith("SOS") ? Notifier.Priority.CRITICAL : Notifier.Priority.HIGH;
        return new Notifier.Message(
                companyId,
                userId,
                type,
                priority,
                title,
                tripId == null ? refType : "Trip",
                tripId == null ? otherRef : tripId);
    }

    private void toHandlers(DomainEvent event, String type, String title, UUID tripId) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        for (UUID userId : identity.userIdsWithPermission(event.companyId(), Permission.WORKITEM_HANDLE)) {
            notifier.notify(Notifier.Message.aboutTrip(
                    event.companyId(), userId, type, Notifier.Priority.NORMAL, title, tripId));
        }
    }

    private void toDriver(
            DomainEvent event,
            @Nullable UUID driverUserId,
            String type,
            Notifier.Priority priority,
            String title,
            UUID tripId) {
        if (driverUserId == null || !processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        notifier.notify(Notifier.Message.aboutTrip(event.companyId(), driverUserId, type, priority, title, tripId));
    }
}
