package vn.anlogistics.tms.tracking.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.tracking.TrackingApi;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;

/** Cài đặt {@link TrackingApi}. Chạy trong giao dịch của người gọi. */
@Component
class TrackingFacade implements TrackingApi {

    private final TrackingLocationStore store;

    TrackingFacade(TrackingLocationStore store) {
        this.store = store;
    }

    @Override
    public Optional<VehiclePosition> latestPosition(UUID companyId, UUID vehicleId) {
        return store.lastPosition(companyId, vehicleId).map(p -> new VehiclePosition(p.lat(), p.lon(), p.recordedAt()));
    }
}
