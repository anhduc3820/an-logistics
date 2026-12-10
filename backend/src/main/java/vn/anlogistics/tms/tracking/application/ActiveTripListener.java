package vn.anlogistics.tms.tracking.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.events.dispatch.TripCancelled;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripStarted;
import vn.anlogistics.tms.shared.events.dispatch.TripTransferred;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;

/** Giữ danh sách chuyến đang chạy từ sự kiện của {@code dispatch} (ADR-22, Đ-42). Ghi lặp lại không đổi kết quả. */
@Component
class ActiveTripListener {

    private final DeviceStore store;

    ActiveTripListener(DeviceStore store) {
        this.store = store;
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripStarted event) {
        var vehicleId = event.vehicleId();
        if (vehicleId != null) {
            store.tripStarted(event.companyId(), event.tripId(), vehicleId, event.startedAt());
        }
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripTransferred event) {
        store.tripEnded(event.companyId(), event.tripId(), event.occurredAt());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripCompleted event) {
        store.tripEnded(event.companyId(), event.tripId(), event.completedAt());
    }

    @SystemOnly
    @ApplicationModuleListener
    void on(TripCancelled event) {
        store.tripEnded(event.companyId(), event.tripId(), event.occurredAt());
    }
}
