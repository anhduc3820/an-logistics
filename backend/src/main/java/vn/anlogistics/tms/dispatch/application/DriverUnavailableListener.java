package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.fleet.DriverAvailabilityChanged;
import vn.anlogistics.tms.shared.events.identity.UserDisabled;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * BR-08: tài xế bị tạm ngưng, lưu trữ hoặc khoá tài khoản khi còn chuyến mở thì mỗi chuyến có một việc cần xử lý. Cho
 * làm lại không đóng việc: điều phối tự quyết chuyến đi tiếp hay chuyển (Đ-74).
 */
@Component
class DriverUnavailableListener {

    private static final String LISTENER_NAME = "dispatch.driver-unavailable";

    private final ProcessedEventRegistry processedEvents;
    private final TripStore trips;
    private final WorkItemStore workItems;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DriverUnavailableListener(
            ProcessedEventRegistry processedEvents,
            TripStore trips,
            WorkItemStore workItems,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.trips = trips;
        this.workItems = workItems;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(DriverAvailabilityChanged event) {
        if (!event.available() && processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            openFor(event.companyId(), event.driverUserId());
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(UserDisabled event) {
        if (processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            openFor(event.companyId(), event.userId());
        }
    }

    private void openFor(UUID companyId, UUID driverUserId) {
        Instant now = Instant.now(clock);
        for (var trip : trips.findOpenOfDriver(companyId, driverUserId)) {
            String title = "Tài xế đã bị ngưng, chuyến " + trip.code()
                    + " còn mở. Thao tác chưa gửi vẫn nằm trên điện thoại của tài xế";
            var alert = new WorkItemStore.NewAlert(
                    ids.newId(),
                    companyId,
                    "DRIVER_UNAVAILABLE",
                    "HIGH",
                    title,
                    trip.id(),
                    null,
                    null,
                    "Trip",
                    trip.id(),
                    driverUserId);
            if (workItems.openOnce(alert, now)) {
                events.publishEvent(new AuditRecord(
                        companyId, "WORK_ITEM_OPENED", "WorkItem", alert.id(), null, title, null, null));
            }
        }
    }
}
