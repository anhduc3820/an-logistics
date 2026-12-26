package vn.anlogistics.tms.dispatch.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;

/** Dữ liệu chuyến trả về cho {@code web/} (tên record duy nhất để không đụng schema OpenAPI). */
public final class TripViews {

    private TripViews() {}

    public record TripTaskView(UUID id, UUID orderId, UUID orderPointId, StopTaskStatus status) {}

    public record TripStopView(
            UUID id,
            int seq,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            StopStatus status,
            List<TripTaskView> tasks,
            @Nullable HandledBy handledBy) {}

    public record TripDetailView(
            UUID id,
            String code,
            TripKind kind,
            TripStatus status,
            @Nullable UUID vehicleId,
            @Nullable UUID trailerId,
            @Nullable UUID driverId,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            int waybillVersion,
            long version,
            List<TripStopView> stops,
            @Nullable Outsource outsource) {}

    /** Nhà xe, biển số và tài xế (dạng chữ) của chuyến thuê ngoài (DSP-05). */
    public record Outsource(
            UUID carrierId,
            String carrierPlate,
            String driverName,
            @Nullable String driverPhone) {}

    /** Một dòng của {@code GET /trips}. */
    /** @param referenceAt giờ dùng để xếp chuyến vào ngày: giờ dự kiến, thiếu thì giờ chạy, thiếu nữa thì giờ lập */
    public record TripSummaryView(
            UUID id,
            String code,
            TripKind kind,
            TripStatus status,
            @Nullable UUID vehicleId,
            @Nullable UUID trailerId,
            @Nullable UUID driverId,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable Instant firstSeenAt,
            Instant referenceAt,
            long version) {}

    static TripSummaryView summary(TripStore.TripRow trip, Instant referenceAt) {
        return new TripSummaryView(
                trip.id(),
                trip.code(),
                trip.kind(),
                trip.status(),
                trip.vehicleId(),
                trip.trailerId(),
                trip.driverId(),
                trip.plannedStartAt(),
                trip.plannedEndAt(),
                trip.firstSeenAt(),
                referenceAt,
                trip.version());
    }

    private static @Nullable Outsource outsource(TripStore store, TripStore.TripRow trip) {
        if (trip.kind() != TripKind.OUTSOURCED) {
            return null;
        }
        var carrier = store.findCarrier(trip.companyId(), trip.id());
        UUID carrierId = carrier.carrierId();
        String plate = carrier.plate();
        String driverName = carrier.driverName();
        if (carrierId == null || plate == null || driverName == null) {
            return null;
        }
        return new Outsource(carrierId, plate, driverName, carrier.driverPhone());
    }

    static TripDetailView detail(TripStore store, TripStopStore stopStore, TripStore.TripRow trip) {
        var tasks = stopStore.findTasks(trip.companyId(), trip.id());
        var stops = stopStore.findStops(trip.companyId(), trip.id()).stream()
                .map(s -> new TripStopView(
                        s.id(),
                        s.seq(),
                        s.locationId(),
                        s.addressText(),
                        s.lat(),
                        s.lng(),
                        s.status(),
                        tasks.stream()
                                .filter(t -> t.stopId().equals(s.id()))
                                .map(t -> new TripTaskView(t.id(), t.orderId(), t.orderPointId(), t.status()))
                                .toList(),
                        s.handledBy()))
                .toList();
        return new TripDetailView(
                trip.id(),
                trip.code(),
                trip.kind(),
                trip.status(),
                trip.vehicleId(),
                trip.trailerId(),
                trip.driverId(),
                trip.plannedStartAt(),
                trip.plannedEndAt(),
                trip.waybillVersion(),
                trip.version(),
                stops,
                outsource(store, trip));
    }
}
