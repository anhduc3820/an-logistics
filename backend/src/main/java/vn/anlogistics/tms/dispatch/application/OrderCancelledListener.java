package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderCancelled;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Đơn bị huỷ: huỷ việc tại điểm còn chờ và báo tài xế (tab 4 § Sự kiện nghiệp vụ). */
@Component
class OrderCancelledListener {

    static final String LISTENER_NAME = "dispatch.order-cancelled";
    private static final String TITLE = "Đơn huỷ khi hàng đã lên xe, cần xử lý";

    private final ProcessedEventRegistry processedEvents;
    private final TripOrderChanges changes;
    private final TripStore trips;
    private final TripStopStore stopStore;
    private final WorkItemStore workItems;
    private final ReturnCargo cargo;
    private final SettingsApi settings;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    OrderCancelledListener(
            ProcessedEventRegistry processedEvents,
            TripOrderChanges changes,
            TripStore trips,
            TripStopStore stopStore,
            WorkItemStore workItems,
            ReturnCargo cargo,
            SettingsApi settings,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.processedEvents = processedEvents;
        this.changes = changes;
        this.trips = trips;
        this.stopStore = stopStore;
        this.workItems = workItems;
        this.cargo = cargo;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(OrderCancelled event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        UUID companyId = event.companyId();
        UUID orderId = event.orderId();
        // xác định chuyến còn chở hàng trước khi huỷ các việc còn chờ
        var places = event.lateCancel() ? cargo.lateCancel(companyId, orderId) : List.<ReturnCargo.LateCancel>of();
        var codes = new HashMap<UUID, String>();
        // gắn đơn trả sẽ ghi cả hai chuyến: khoá trước mọi chuyến liên quan theo thứ tự mã
        if (!places.isEmpty()) {
            Stream.concat(
                            stopStore.openTripsOfOrder(companyId, orderId).stream(),
                            places.stream().flatMap(p -> Stream.of(p.tripId(), p.loadedTripId())))
                    .distinct()
                    .sorted()
                    .forEach(id -> trips.findByIdForUpdate(companyId, id).ifPresent(t -> codes.put(id, t.code())));
        }
        changes.apply(companyId, orderId, task -> true);
        places.forEach(p -> openReturnWorkItem(
                companyId, p.tripId(), orderId, places.size() == 1 ? TITLE : severalTrucks(codes.get(p.tripId()))));
    }

    /** Danh sách việc không có cột chuyến, nên tiêu đề phải nói rõ phần hàng này ở chuyến nào (Đ-63). */
    private static String severalTrucks(@Nullable String tripCode) {
        return TITLE + ": hàng của đơn ở nhiều xe, phần này thuộc chuyến " + tripCode + ", tạo đơn trả thủ công";
    }

    /** BR-04, Đ-41: huỷ muộn sau khi đã lấy hàng tạo việc {@code STOP_ISSUE}. */
    private void openReturnWorkItem(UUID companyId, UUID tripId, UUID orderId, String title) {
        UUID itemId = ids.newId();
        Instant now = Instant.now(clock);
        workItems.openForOrder(itemId, companyId, tripId, orderId, title, now);
        events.publishEvent(
                new AuditRecord(companyId, "WORK_ITEM_OPENED", "WorkItem", itemId, null, title, null, null));
        if (settings.get(companyId, SettingKey.DISPATCH_RETURN_AUTO_ATTACH) && cargo.canAttach(companyId, tripId)) {
            var item = ReturnCargo.lateCancelItem(itemId, tripId, orderId);
            cargo.cargoOf(companyId, item)
                    .filter(ReturnCargo.Cargo::hasQuantities)
                    .ifPresent(onBoard -> workItems.setReturnOrder(
                            companyId, itemId, cargo.attach(companyId, item, onBoard, null, null), now));
        }
    }
}
